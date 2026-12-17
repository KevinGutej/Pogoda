package com.example.pogoda

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Zad. 5.1 - strumien "czy jest internet", zbudowany z oddzwonienia o zmianie sieci domyslnej.
 * Pytamy o POTWIERDZONY dostep (NET_CAPABILITY_VALIDATED), a nie o samo polaczenie:
 * hotelowe Wi-Fi ze strona logowania jest polaczone, ale internetu nie ma.
 *
 * Przyjmuje kontekst aplikacji (nie aktywnosci) - zeby nie trzymac zniszczonej aktywnosci.
 */
class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    val isOnline: Flow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val online = capabilities.hasValidatedInternet()
                Log.d(TAG, "Zmiana sieci domyslnej: online=$online")
                trySend(online)
            }

            override fun onLost(network: Network) {
                Log.d(TAG, "Utrata sieci domyslnej: online=false")
                trySend(false)
            }
        }

        // Stan biezacy - oddzwonienie nie przyjdzie, jesli sieci nie ma wcale.
        val current = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
        trySend(current?.hasValidatedInternet() == true)

        connectivityManager.registerDefaultNetworkCallback(callback)
        Log.d(TAG, "Zarejestrowano oddzwonienie sieci")

        // Sprzatanie: wywolywane, gdy nikt juz nie obserwuje strumienia.
        awaitClose {
            connectivityManager.unregisterNetworkCallback(callback)
            Log.d(TAG, "Wyrejestrowano oddzwonienie sieci")
        }
    }.distinctUntilChanged()

    private fun NetworkCapabilities.hasValidatedInternet(): Boolean =
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    private companion object {
        const val TAG = "WeatherNetwork"
    }
}
