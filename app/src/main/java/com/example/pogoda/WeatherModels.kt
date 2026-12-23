package com.example.pogoda

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val EXTRA_CITY_NAME = "com.example.pogoda.EXTRA_CITY_NAME"
const val EXTRA_ERROR_MESSAGE = "com.example.pogoda.EXTRA_ERROR_MESSAGE"

const val EXTRA_LATITUDE = "com.example.pogoda.EXTRA_LATITUDE"
const val EXTRA_LONGITUDE = "com.example.pogoda.EXTRA_LONGITUDE"

const val PREFS_NAME = "weather_prefs"
const val KEY_LAST_CITY = "last_valid_city"

const val KEY_LAST_QUERY_IS_LOCATION = "last_query_is_location"
const val KEY_LAST_LATITUDE = "last_latitude"
const val KEY_LAST_LONGITUDE = "last_longitude"

const val KEY_LOCATION_PERMISSION_ASKED = "location_permission_asked"

const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
const val KEY_WORKER_LAST_TEMPERATURE = "worker_last_temperature"
const val KEY_WORKER_LAST_CONDITION = "worker_last_condition"

/**
 * Wspolna konfiguracja JSON - uzywa jej Retrofit i testy jednostkowe (zad. 6).
 * ignoreUnknownKeys: opisujemy tylko potrzebne pola, reszte biblioteka pomija.
 * Bez tego pierwsze nowe pole od serwisu wywrocilo by aplikacje.
 */
val weatherJson = Json { ignoreUnknownKeys = true }

// ---------- Odpowiedz serwisu (zad. 1.2) - tylko pola, ktorych aplikacja uzywa ----------

@Serializable
data class WeatherResponse(
    val name: String,
    val weather: List<WeatherCondition> = emptyList(),
    val main: MainInfo,
    val wind: WindInfo
)

@Serializable
data class WeatherCondition(
    val description: String,
    val icon: String // kod ikony, np. "10d" (zad. 4)
)

@Serializable
data class MainInfo(
    val temp: Double,
    @SerialName("feels_like") val feelsLike: Double, // w JSON-ie feels_like, w Kotlinie feelsLike
    val humidity: Int,
    val pressure: Int
)

@Serializable
data class WindInfo(
    val speed: Double
)

// ---------- Dane wyswietlane na ekranie ----------

data class WeatherData(
    val cityName: String,
    val description: String,
    val temperature: Double,
    val feelsLike: Double,
    val humidity: Int,
    val pressure: Int,
    val windSpeed: Double,
    val iconCode: String?
) {
    /** Adres obrazka wg dokumentacji OpenWeather: https://openweathermap.org/weather-conditions */
    val iconUrl: String?
        get() = iconCode?.let { "https://openweathermap.org/img/wn/$it@2x.png" }
}

fun WeatherResponse.toWeatherData() = WeatherData(
    cityName = name,
    description = weather.firstOrNull()?.description.orEmpty(),
    temperature = main.temp,
    feelsLike = main.feelsLike,
    humidity = main.humidity,
    pressure = main.pressure,
    windSpeed = wind.speed,
    iconCode = weather.firstOrNull()?.icon
)

// ---------- Caly stan ekranu pogody w jednym obiekcie (zad. 2.2) ----------

data class WeatherScreenState(
    val weather: WeatherData? = null,        // ostatnie poprawnie pobrane dane
    val isLoading: Boolean = false,          // pierwsze pobieranie (pusty ekran)
    val isRefreshing: Boolean = false,       // odswiezanie, gdy dane juz sa na ekranie
    val errorMessage: String? = null,        // komunikat bledu ostatniej proby
    val isOnline: Boolean = true,            // czy jest potwierdzony dostep do internetu
    val lastUpdatedMillis: Long? = null      // kiedy dane byly ostatnio pobrane
)
