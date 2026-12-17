package com.example.pogoda

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Zad. 6 - testy rozbioru odpowiedzi serwisu. Lokalne testy jednostkowe:
 * dzialaja bez sieci i bez emulatora (katalog app/src/test).
 * Plik z odpowiedzia lezy w app/src/test/resources.
 */
class WeatherParsingTest {

    private fun readResource(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource(name)) { "Brak pliku $name w test/resources" }
            .readText()

    @Test
    fun parsesSavedResponse() {
        val json = readResource("weather_tarnow.json")

        val data = weatherJson.decodeFromString<WeatherResponse>(json).toWeatherData()

        assertEquals("Tarnów", data.cityName)
        assertEquals("zachmurzenie małe", data.description)
        assertEquals(17.21, data.temperature, 0.001)
        assertEquals(16.83, data.feelsLike, 0.001) // feels_like -> feelsLike (@SerialName)
        assertEquals(62, data.humidity)
        assertEquals(1016, data.pressure)
        assertEquals(3.6, data.windSpeed, 0.001)
        assertEquals("04d", data.iconCode)
        assertEquals("https://openweathermap.org/img/wn/04d@2x.png", data.iconUrl)
    }

    /**
     * Serwis dokłada nowe pole bez uprzedzenia - aplikacja ma dzialac dalej bez zmian w kodzie.
     * Po wylaczeniu ignoreUnknownKeys w weatherJson ten test robi sie czerwony.
     */
    @Test
    fun ignoresUnknownField() {
        val json = readResource("weather_tarnow.json")
            .replaceFirst("{", """{"nowe_pole_od_serwisu":{"cokolwiek":123},""")

        val data = weatherJson.decodeFromString<WeatherResponse>(json).toWeatherData()

        assertEquals("Tarnów", data.cityName)
        assertEquals(17.21, data.temperature, 0.001)
    }
}
