package com.example.pogoda

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Zad. 2 - caly stan ekranu i logika pobierania. ViewModel przezywa obrot telefonu,
 * wiec dane nie sa pobierane drugi raz.
 *
 * ZASADA: zadnej aktywnosci ani elementu interfejsu w polach. Do sieci i SharedPreferences
 * wystarcza kontekst aplikacji (dostepny przez AndroidViewModel).
 *
 * Miasto przychodzi z Intentu - SavedStateHandle dostaje extras aktywnosci automatycznie.
 */
class WeatherViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val cityName: String = savedStateHandle.get<String>(EXTRA_CITY_NAME).orEmpty().trim()

    private val latitude: Double? = savedStateHandle.get<Double>(EXTRA_LATITUDE)
    private val longitude: Double? = savedStateHandle.get<Double>(EXTRA_LONGITUDE)
    private val hasCoordinates: Boolean = latitude != null && longitude != null
    private val hasQuery: Boolean = hasCoordinates || cityName.isNotBlank()

    private val networkMonitor = NetworkMonitor(application)

    private val _state = MutableStateFlow(WeatherScreenState(isLoading = true))

    private var fetchJob: Job? = null
    private var lastAttemptMillis = 0L // moment ostatniej proby (udanej lub nie) - od niego liczymy 5 minut

    /**
     * Stan udostepniany ekranowi. Dopoki ktos go obserwuje (ekran na wierzchu), dzialaja:
     *  - nasluch zmian sieci (zad. 5),
     *  - odliczanie do automatycznego odswiezenia (zad. 3.2).
     * collectAsStateWithLifecycle przestaje obserwowac, gdy aplikacja idzie w tlo, a po 5 s
     * (WhileSubscribed) te petle sie zatrzymuja. 5 s zapasu wystarcza, by obrot ich nie zrestartowal.
     */
    val uiState: StateFlow<WeatherScreenState> = channelFlow {
        launch {
            networkMonitor.isOnline.collect { online ->
                _state.update { it.copy(isOnline = online) }
            }
        }
        launch { autoRefreshLoop() }
        _state.collect { send(it) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = _state.value
    )

    init {
        // Wejscie na ekran - jedyne miejsce startu pierwszego zapytania. Po obrocie init sie nie powtarza.
        if (!hasQuery) {
            _state.update { it.copy(isLoading = false, errorMessage = "Nie podano nazwy miasta.") }
        } else {
            refresh()
        }
    }

    /** Gest pociagniecia w dol (zad. 3.1). Bez sieci - bez skutku (zad. 5.2). */
    fun onPullToRefresh() {
        if (!_state.value.isOnline) {
            Log.d(TAG, "Pociagniecie w dol zignorowane - brak sieci")
            return
        }
        refresh()
    }

    private fun refresh(): Job? {
        if (fetchJob?.isActive == true) return fetchJob // nie dublujemy zapytan

        fetchJob = viewModelScope.launch {
            lastAttemptMillis = System.currentTimeMillis()
            _state.update {
                it.copy(
                    isLoading = it.weather == null,
                    isRefreshing = it.weather != null
                )
            }
            val target = if (hasCoordinates) "wspolrzednych $latitude, $longitude" else "'$cityName'"
            Log.d(TAG, "Zapytanie o pogode dla $target o ${timeFormat.format(Date())}")

            try {
                val apiKey = BuildConfig.OPENWEATHER_API_KEY.trim()
                if (apiKey.isEmpty()) {
                    _state.update {
                        it.copy(errorMessage = "Brak klucza API w pliku local.properties (OPENWEATHER_API_KEY).")
                    }
                    return@launch
                }

                val response = if (hasCoordinates) {
                    WeatherService.api.getWeatherByCoordinates(
                        latitude = latitude!!,
                        longitude = longitude!!,
                        apiKey = apiKey
                    )
                } else {
                    WeatherService.api.getCurrentWeather(city = cityName, apiKey = apiKey)
                }
                val data = response.toWeatherData()

                getApplication<Application>()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit {
                        if (hasCoordinates) {
                            putBoolean(KEY_LAST_QUERY_IS_LOCATION, true)
                            putString(KEY_LAST_LATITUDE, latitude.toString())
                            putString(KEY_LAST_LONGITUDE, longitude.toString())
                        } else {
                            putBoolean(KEY_LAST_QUERY_IS_LOCATION, false)
                            putString(KEY_LAST_CITY, cityName)
                        }
                    }

                // Nowe dane zastepuja stare dopiero teraz, gdy przyszly (zad. 3.1).
                _state.update {
                    it.copy(weather = data, errorMessage = null, lastUpdatedMillis = System.currentTimeMillis())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Nieudane pobranie pogody", e)
                // Stare dane ZOSTAJA na ekranie, dokladamy tylko komunikat.
                _state.update { it.copy(errorMessage = e.toUserMessage()) }
            } finally {
                // Wskaznik zdejmujemy na OBU sciezkach - inaczej przy bledzie kreci sie w nieskonczonosc.
                _state.update { it.copy(isLoading = false, isRefreshing = false) }
            }
        }
        return fetchJob
    }

    /**
     * Zad. 3.2 - odswiezanie co 5 minut w korutynie (nie WorkManager - ten ma minimum 15 min).
     * Liczymy od ostatniej proby, wiec obrot ani powrot z tla nie zeruja licznika.
     */
    private suspend fun autoRefreshLoop() {
        if (!hasQuery) return
        while (true) {
            val waitMillis = (lastAttemptMillis + REFRESH_INTERVAL_MILLIS - System.currentTimeMillis())
                .coerceAtLeast(0)
            delay(waitMillis)

            if (!_state.value.isOnline) {
                Log.d(TAG, "Automatyczne odswiezenie wstrzymane - czekam na siec")
                _state.first { it.isOnline } // po odzyskaniu sieci aplikacja reaguje sama
            }
            Log.d(TAG, "Automatyczne odswiezenie (co 5 minut)")
            refresh()?.join()
        }
    }

    private fun Throwable.toUserMessage(): String = when (this) {
        // Zad. 1.3 - blad po kodzie odpowiedzi niesiony przez wyjatek biblioteki
        is HttpException -> when (code()) {
            404 -> "Nie znaleziono takiego miasta. Proszę sprawdzić pisownię."
            401 -> "Odrzucony klucz API (401). Sprawdź klucz w local.properties."
            else -> "Błąd serwera (kod HTTP ${code()})."
        }
        // Brak sieci / limit czasu - wyjatek wejscia-wyjscia
        is IOException -> "Brak połączenia z internetem lub przekroczono czas oczekiwania."
        is SerializationException -> "Otrzymano odpowiedź w nieoczekiwanym formacie."
        else -> "Nieoczekiwany błąd: ${message.orEmpty()}"
    }

    private companion object {
        const val TAG = "WeatherViewModel"
        const val REFRESH_INTERVAL_MILLIS = 5 * 60 * 1000L
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    }
}