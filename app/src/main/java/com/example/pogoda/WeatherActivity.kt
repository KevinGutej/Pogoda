package com.example.pogoda

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

class WeatherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val cityName = intent.getStringExtra(EXTRA_CITY_NAME).orEmpty()

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    WeatherScreen(
                        cityName = cityName,
                        onQueryFailed = { reason ->
                            val resultIntent = Intent().apply {
                                putExtra(EXTRA_ERROR_MESSAGE, reason)
                            }
                            setResult(Activity.RESULT_CANCELED, resultIntent)
                            finish()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun WeatherScreen(
    cityName: String,
    onQueryFailed: (String) -> Unit
) {
    val context = LocalContext.current
    var uiState by remember { mutableStateOf<WeatherUiState>(WeatherUiState.Loading) }

    LaunchedEffect(cityName) {
        if (cityName.isBlank()) {
            uiState = WeatherUiState.Error("Nie podano nazwy miasta.")
            return@LaunchedEffect
        }

        uiState = WeatherUiState.Loading
        val resultState = fetchWeatherFromApi(context, cityName)
        uiState = resultState
    }

    LaunchedEffect(uiState) {
        val current = uiState
        if (current is WeatherUiState.Error) {
            onQueryFailed(current.message)
        }
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            when (val state = uiState) {
                is WeatherUiState.Loading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Pobieranie pogody dla: $cityName...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is WeatherUiState.Success -> {
                    WeatherDetailsContent(weather = state.data)
                }

                is WeatherUiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun WeatherDetailsContent(weather: WeatherData) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = weather.cityName,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = weather.description.replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "${weather.temperature.roundToInt()}°C",
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(24.dp))

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WeatherMetricRow(
                label = "Odczuwalna",
                value = "${weather.feelsLike.roundToInt()}°C"
            )
            WeatherMetricRow(
                label = "Wilgotność",
                value = "${weather.humidity}%"
            )
            WeatherMetricRow(
                label = "Ciśnienie",
                value = "${weather.pressure} hPa"
            )
            WeatherMetricRow(
                label = "Wiatr",
                value = String.format(Locale.getDefault(), "%.1f m/s", weather.windSpeed)
            )
        }
    }
}

@Composable
private fun WeatherMetricRow(label: String, value: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private suspend fun fetchWeatherFromApi(
    context: Context,
    cityName: String
): WeatherUiState = withContext(Dispatchers.IO) {
    val apiKey = BuildConfig.OPENWEATHER_API_KEY.trim()
    if (apiKey.isEmpty()) {
        return@withContext WeatherUiState.Error(
            "Brak klucza API w pliku local.properties (OPENWEATHER_API_KEY)."
        )
    }

    var connection: HttpURLConnection? = null
    try {
        val encodedCity = URLEncoder.encode(cityName.trim(), "UTF-8")
        val lang = Locale.getDefault().language.ifBlank { "pl" }
        val urlString =
            "https://api.openweathermap.org/data/2.5/weather?q=$encodedCity&appid=$apiKey&units=metric&lang=$lang"

        val url = URL(urlString)
        connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
        }

        val responseCode = connection.responseCode
        Log.d("WeatherHttp", "Kod odpowiedzi HTTP: $responseCode dla miasta: $cityName")

        if (responseCode == HttpURLConnection.HTTP_OK) {
            val rawResponse = connection.inputStream.bufferedReader().use { it.readText() }
            Log.d("WeatherHttp", "Surowa odpowiedź JSON: $rawResponse")

            val json = JSONObject(rawResponse)
            val parsedCity = json.optString("name", cityName.trim())

            val weatherArray = json.getJSONArray("weather")
            val description = if (weatherArray.length() > 0) {
                weatherArray.getJSONObject(0).getString("description")
            } else {
                ""
            }

            val mainObj = json.getJSONObject("main")
            val temp = mainObj.getDouble("temp")
            val feelsLike = mainObj.getDouble("feels_like")
            val humidity = mainObj.getInt("humidity")
            val pressure = mainObj.getInt("pressure")

            val windObj = json.getJSONObject("wind")
            val windSpeed = windObj.getDouble("speed")

            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_CITY, cityName.trim())
                .apply()

            WeatherUiState.Success(
                WeatherData(
                    cityName = parsedCity,
                    description = description,
                    temperature = temp,
                    feelsLike = feelsLike,
                    humidity = humidity,
                    pressure = pressure,
                    windSpeed = windSpeed
                )
            )
        } else {
            val errorMsg = when (responseCode) {
                HttpURLConnection.HTTP_NOT_FOUND ->
                    "Nie znaleziono takiego miasta. Proszę sprawdzić pisownię."
                HttpURLConnection.HTTP_UNAUTHORIZED ->
                    "Odrzucony klucz API (401). Sprawdź klucz w local.properties."
                else ->
                    "Błąd serwera (kod HTTP $responseCode)."
            }
            WeatherUiState.Error(errorMsg)
        }
    } catch (e: IOException) {
        Log.e("WeatherHttp", "Błąd sieci lub limitu czasu", e)
        WeatherUiState.Error("Brak połączenia z internetem lub przekroczono czas oczekiwania.")
    } catch (e: JSONException) {
        Log.e("WeatherHttp", "Błąd parsowania JSON", e)
        WeatherUiState.Error("Otrzymano odpowiedź w nieoczekiwanym formacie.")
    } finally {
        connection?.disconnect()
    }
}