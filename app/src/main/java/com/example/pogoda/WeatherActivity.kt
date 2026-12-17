package com.example.pogoda

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class WeatherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    WeatherScreen(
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

/**
 * Ekran tylko rysuje stan i zglasza gesty - nie pobiera danych (zad. 2).
 * ViewModel dostaje nazwe miasta z Intentu przez SavedStateHandle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    onQueryFailed: (String) -> Unit,
    viewModel: WeatherViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Pierwsze pobieranie nie wyszlo i nie ma czego pokazac - wracamy do wyszukiwania z komunikatem
    // (zachowanie z konspektu 7). Gdy dane juz sa, blad tylko dokladamy pod nimi.
    val fatalError = state.errorMessage.takeIf { state.weather == null && !state.isLoading }
    LaunchedEffect(fatalError) {
        if (fatalError != null) onQueryFailed(fatalError)
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!state.isOnline) {
                OfflineBanner(text = "Brak połączenia z internetem - odświeżanie niedostępne")
            }

            // Zad. 3.1 - gest pociagniecia w dol
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::onPullToRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                val weather = state.weather
                if (weather == null) {
                    if (state.isLoading) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Pobieranie pogody...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    WeatherDetailsContent(
                        weather = weather,
                        lastUpdatedMillis = state.lastUpdatedMillis,
                        errorMessage = state.errorMessage,
                        isOnline = state.isOnline
                    )
                }
            }
        }
    }
}

@Composable
fun OfflineBanner(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun WeatherDetailsContent(
    weather: WeatherData,
    lastUpdatedMillis: Long?,
    errorMessage: String?,
    isOnline: Boolean
) {
    // verticalScroll jest potrzebny, zeby gest pociagniecia w dol dzialal na tej zawartosci
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherIcon(weather = weather)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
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
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "${weather.temperature.roundToInt()}°C",
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(24.dp))

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WeatherMetricRow(label = "Odczuwalna", value = "${weather.feelsLike.roundToInt()}°C")
            WeatherMetricRow(label = "Wilgotność", value = "${weather.humidity}%")
            WeatherMetricRow(label = "Ciśnienie", value = "${weather.pressure} hPa")
            WeatherMetricRow(
                label = "Wiatr",
                value = String.format(Locale.getDefault(), "%.1f m/s", weather.windSpeed)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Nieudane odswiezenie: dane zostaja, a pod nimi komunikat (zad. 3.1)
        if (errorMessage != null) {
            Text(
                text = "Nie udało się odświeżyć: $errorMessage",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Wiek danych - bez tego nie odrozni sie pogody sprzed minuty od sprzed godziny (zad. 5.2)
        if (lastUpdatedMillis != null) {
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastUpdatedMillis))
            Text(
                text = if (isOnline) "Zaktualizowano o $time" else "Dane z godziny $time (brak sieci)",
                style = MaterialTheme.typography.bodySmall,
                color = if (isOnline) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

/**
 * Zad. 4 - ikona z sieci (Coil). Staly rozmiar 64 dp: ekran nie podskakuje, gdy obrazek sie pojawi,
 * a obrazek serwisu (100 px) nie jest rozciagany. Opis dla czytnika ekranu = opis warunkow.
 */
@Composable
private fun WeatherIcon(weather: WeatherData) {
    val placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceVariant)
    AsyncImage(
        model = weather.iconUrl,
        contentDescription = weather.description.ifBlank { "Ikona pogody" },
        placeholder = placeholder, // w trakcie pobierania
        error = placeholder,       // po niepowodzeniu
        fallback = placeholder,    // gdy brak kodu ikony w odpowiedzi
        modifier = Modifier.size(64.dp)
    )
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
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
