package com.example.pogoda

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import kotlin.math.abs
import kotlin.math.roundToInt

class WeatherRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        Log.d(TAG, "Start pracy w tle (proba nr ${runAttemptCount + 1})")

        val apiKey = BuildConfig.OPENWEATHER_API_KEY.trim()
        if (apiKey.isEmpty()) {
            Log.e(TAG, "Brak klucza API - zadanie konczy sie porazka")
            return Result.failure()
        }

        val data = try {
            val response = if (prefs.getBoolean(KEY_LAST_QUERY_IS_LOCATION, false)) {
                val lat = prefs.getString(KEY_LAST_LATITUDE, null)?.toDoubleOrNull()
                val lon = prefs.getString(KEY_LAST_LONGITUDE, null)?.toDoubleOrNull()
                if (lat == null || lon == null) {
                    Log.d(TAG, "Brak zapisanych wspolrzednych - nie ma czego sprawdzac")
                    return Result.success()
                }
                WeatherService.api.getWeatherByCoordinates(latitude = lat, longitude = lon, apiKey = apiKey)
            } else {
                val city = prefs.getString(KEY_LAST_CITY, null)
                if (city.isNullOrBlank()) {
                    Log.d(TAG, "Brak zapisanego miasta - nie ma czego sprawdzac")
                    return Result.success()
                }
                WeatherService.api.getCurrentWeather(city = city, apiKey = apiKey)
            }
            response.toWeatherData()
        } catch (e: IOException) {
            Log.w(TAG, "Brak sieci / limit czasu - Result.retry()", e)
            return Result.retry()
        } catch (e: HttpException) {
            return if (e.code() >= 500 || e.code() == 429) {
                Log.w(TAG, "Blad serwera ${e.code()} - Result.retry()")
                Result.retry()
            } else {
                Log.e(TAG, "Blad zapytania ${e.code()} - Result.failure()")
                Result.failure()
            }
        } catch (e: SerializationException) {
            Log.e(TAG, "Nieoczekiwany format odpowiedzi - Result.failure()", e)
            return Result.failure()
        }

        Log.d(TAG, "Pobrano: ${data.cityName}, ${data.temperature}°C, ${data.description}")

        val previousTemperature =
            if (prefs.contains(KEY_WORKER_LAST_TEMPERATURE)) prefs.getFloat(KEY_WORKER_LAST_TEMPERATURE, 0f).toDouble() else null
        val previousCondition = prefs.getString(KEY_WORKER_LAST_CONDITION, null)
        val currentCondition = data.conditionGroup()

        prefs.edit {
            putFloat(KEY_WORKER_LAST_TEMPERATURE, data.temperature.toFloat())
            putString(KEY_WORKER_LAST_CONDITION, currentCondition)
        }

        if (previousTemperature == null) {
            Log.d(TAG, "Pierwszy odczyt - zapamietany, bez powiadomienia")
            return Result.success()
        }

        val temperatureChanged = abs(data.temperature - previousTemperature) >= TEMPERATURE_THRESHOLD
        val conditionChanged = currentCondition != null && previousCondition != null && currentCondition != previousCondition

        if (temperatureChanged || conditionChanged) {
            val from = previousTemperature.roundToInt()
            val to = data.temperature.roundToInt()
            WeatherNotifications.show(
                context = applicationContext,
                title = "Pogoda w ${data.cityName} się zmieniła",
                text = "Z ${from}°C na ${to}°C, ${data.description}"
            )
        } else {
            Log.d(TAG, "Brak zauwazalnej zmiany - bez powiadomienia")
        }
        return Result.success()
    }

    private fun WeatherData.conditionGroup(): String? = iconCode?.take(2)

    companion object {
        private const val TAG = "WeatherWorker"
        private const val TEMPERATURE_THRESHOLD = 2.0
    }
}