package com.example.pogoda

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    CityInputScreen()
                }
            }
        }
    }
}

@Composable
fun CityInputScreen() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    var cityInput by rememberSaveable {
        mutableStateOf(prefs.getString(KEY_LAST_CITY, "") ?: "")
    }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var isLaunching by remember { mutableStateOf(false) }

    // Zad. 5 - stan sieci; obserwowany tylko, gdy ekran jest na wierzchu (potem oddzwonienie jest wyrejestrowane)
    val networkMonitor = remember { NetworkMonitor(context.applicationContext) }
    val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle(initialValue = true)

    val weatherLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isLaunching = false
        if (result.resultCode == Activity.RESULT_CANCELED) {
            val returnedError = result.data?.getStringExtra(EXTRA_ERROR_MESSAGE)
            if (!returnedError.isNullOrBlank()) {
                errorMessage = returnedError
            }
        } else {
            errorMessage = null
        }
    }

    fun launchWeatherScreen() {
        val trimmedCity = cityInput.trim()
        if (trimmedCity.isEmpty() || isLaunching || !isOnline) return

        isLaunching = true
        errorMessage = null
        val intent = Intent(context, WeatherActivity::class.java).apply {
            putExtra(EXTRA_CITY_NAME, trimmedCity)
        }
        weatherLauncher.launch(intent)
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!isOnline) {
                OfflineBanner(text = "Brak połączenia z internetem - wyszukiwanie niedostępne")
            }

            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Aktualna pogoda",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(24.dp))

                OutlinedTextField(
                    value = cityInput,
                    onValueChange = { newValue ->
                        cityInput = newValue
                        if (errorMessage != null) {
                            errorMessage = null
                        }
                    },
                    label = { Text("Miasto") },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = {
                        if (errorMessage != null) {
                            Text(
                                text = errorMessage!!,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { launchWeatherScreen() }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { launchWeatherScreen() },
                    enabled = cityInput.trim().isNotEmpty() && !isLaunching && isOnline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = "Sprawdź pogodę",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}