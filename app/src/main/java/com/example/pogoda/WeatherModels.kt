package com.example.pogoda

const val EXTRA_CITY_NAME = "com.example.pogoda.EXTRA_CITY_NAME"
const val EXTRA_ERROR_MESSAGE = "com.example.pogoda.EXTRA_ERROR_MESSAGE"

const val PREFS_NAME = "weather_prefs"
const val KEY_LAST_CITY = "last_valid_city"

data class WeatherData(
    val cityName: String,
    val description: String,
    val temperature: Double,
    val feelsLike: Double,
    val humidity: Int,
    val pressure: Int,
    val windSpeed: Double
)

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Success(val data: WeatherData) : WeatherUiState
    data class Error(val message: String) : WeatherUiState
}