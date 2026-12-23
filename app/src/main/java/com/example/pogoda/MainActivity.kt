package com.example.pogoda

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

private const val TAG = "WeatherPermissions"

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
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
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

    var isLocating by remember { mutableStateOf(false) }
    var locationMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var showLocationSettingsButton by rememberSaveable { mutableStateOf(false) }
    var showLocationRationale by rememberSaveable { mutableStateOf(false) }

    var notificationsEnabled by rememberSaveable {
        mutableStateOf(prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, false))
    }
    var notificationMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var canPostNotifications by remember { mutableStateOf(WeatherNotifications.canPost(context)) }
    LifecycleResumeEffect(Unit) {
        canPostNotifications = WeatherNotifications.canPost(context)
        onPauseOrDispose { }
    }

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

    fun showWeatherForCurrentLocation() {
        isLocating = true
        locationMessage = null
        showLocationSettingsButton = false
        scope.launch {
            val result = LocationHelper.getCurrentLocation(context)
            isLocating = false
            when (result) {
                is LocationResult.Success -> {
                    isLaunching = true
                    errorMessage = null
                    val intent = Intent(context, WeatherActivity::class.java).apply {
                        putExtra(EXTRA_LATITUDE, result.latitude)
                        putExtra(EXTRA_LONGITUDE, result.longitude)
                    }
                    weatherLauncher.launch(intent)
                }

                LocationResult.ServicesDisabled -> {
                    locationMessage = "Usługi lokalizacji w telefonie są wyłączone. Włącz lokalizację albo wpisz miasto ręcznie."
                    showLocationSettingsButton = true
                }

                LocationResult.Unavailable -> {
                    locationMessage = "Nie udało się ustalić położenia. Spróbuj ponownie za chwilę albo wpisz miasto ręcznie."
                }
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val fine = results[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        Log.d(TAG, "Wynik prosby o polozenie: dokladne=$fine, przyblizone=$coarse")
        if (fine || coarse) {
            showWeatherForCurrentLocation()
        } else {
            locationMessage = "Bez dostępu do położenia możesz dalej wpisać miasto ręcznie."
        }
    }

    fun onMyLocationClick() {
        locationMessage = null
        showLocationSettingsButton = false

        val shouldShowRationale = activity != null && LocationHelper.PERMISSIONS.any {
            ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
        }
        val askedBefore = prefs.getBoolean(KEY_LOCATION_PERMISSION_ASKED, false)

        when {
            LocationHelper.hasAnyLocationPermission(context) -> {
                Log.d(TAG, "Stan: przyznane")
                showWeatherForCurrentLocation()
            }

            shouldShowRationale -> {
                Log.d(TAG, "Stan: odmowione - pokazuje wyjasnienie")
                showLocationRationale = true
            }

            askedBefore -> {
                Log.d(TAG, "Stan: odmowione trwale - otwieram ustawienia")
                locationMessage = "Dostęp do położenia jest wyłączony. Włącz go w ustawieniach: Permissions → Location."
                openAppSettings(context)
            }

            else -> {
                Log.d(TAG, "Stan: nie pytano - prosze o uprawnienie")
                prefs.edit { putBoolean(KEY_LOCATION_PERMISSION_ASKED, true) }
                locationPermissionLauncher.launch(LocationHelper.PERMISSIONS)
            }
        }
    }

    fun enableNotifications() {
        prefs.edit { putBoolean(KEY_NOTIFICATIONS_ENABLED, true) }
        notificationsEnabled = true
        notificationMessage = null
        canPostNotifications = WeatherNotifications.canPost(context)
        WeatherWorkScheduler.schedulePeriodic(context)
    }

    fun disableNotifications() {
        prefs.edit { putBoolean(KEY_NOTIFICATIONS_ENABLED, false) }
        notificationsEnabled = false
        notificationMessage = null
        WeatherWorkScheduler.cancelPeriodic(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        Log.d(TAG, "Wynik prosby o powiadomienia: $granted")
        if (granted) {
            enableNotifications()
        } else {
            notificationMessage = "Bez zgody nie wyślemy powiadomień. Reszta aplikacji działa normalnie."
        }
    }

    fun onNotificationsSwitch(turnOn: Boolean) {
        if (!turnOn) {
            disableNotifications()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WeatherNotifications.hasPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            enableNotifications()
        }
    }

    if (showLocationRationale) {
        AlertDialog(
            onDismissRequest = { showLocationRationale = false },
            title = { Text("Dostęp do położenia") },
            text = {
                Text(
                    "Położenie jest potrzebne tylko po to, żeby pokazać pogodę tam, gdzie teraz jesteś. " +
                            "Wystarczy położenie przybliżone. Bez tej zgody możesz dalej wpisywać miasto ręcznie."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLocationRationale = false
                    locationPermissionLauncher.launch(LocationHelper.PERMISSIONS)
                }) { Text("Zapytaj ponownie") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showLocationRationale = false
                    locationMessage = "Bez dostępu do położenia możesz dalej wpisać miasto ręcznie."
                }) { Text("Nie teraz") }
            }
        )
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

            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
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

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { onMyLocationClick() },
                    enabled = !isLocating && !isLaunching && isOnline,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (isLocating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Ustalanie położenia...")
                    } else {
                        Text(
                            text = "Pogoda w moim miejscu",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                if (locationMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = locationMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (showLocationSettingsButton) {
                    TextButton(onClick = { openLocationSettings(context) }) {
                        Text("Otwórz ustawienia lokalizacji")
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Powiadomienia o zmianie pogody",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Sprawdzanie co ok. 15 minut, także po zamknięciu aplikacji",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { onNotificationsSwitch(it) }
                    )
                }

                if (notificationMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = notificationMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (notificationsEnabled && !canPostNotifications) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Powiadomienia są wyłączone w ustawieniach systemu - nic nie zostanie wyświetlone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = { openNotificationSettings(context) }) {
                        Text("Otwórz ustawienia powiadomień")
                    }
                }

                if (notificationsEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = {
                        val sent = WeatherNotifications.show(
                            context = context,
                            title = "Próbne powiadomienie",
                            text = "Tak będzie wyglądać informacja o zmianie pogody."
                        )
                        canPostNotifications = WeatherNotifications.canPost(context)
                        if (!sent) {
                            notificationMessage = "Nie można wysłać powiadomienia - są wyłączone w ustawieniach."
                        }
                    }) { Text("Wyślij próbne powiadomienie") }

                    TextButton(onClick = { WeatherWorkScheduler.runOnceNow(context) }) {
                        Text("Sprawdź pogodę w tle teraz (test)")
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun openLocationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

private fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", context.packageName, null))
    }
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}