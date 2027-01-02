package com.ridwanlampung1.onemultyads.spi

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

object AdNetworkRegistry {

    private const val TAG = "AdNetworkRegistry"

    private val KNOWN_PROVIDER_CLASSES = listOf(
        "com.ridwanlampung1.onemultyads.pangle.PangleAdNetworkProvider",
        "com.ridwanlampung1.onemultyads.inmobi.InMobiAdNetworkProvider",
        "com.ridwanlampung1.onemultyads.vungle.VungleAdNetworkProvider",
    )

    private val providers = ConcurrentHashMap<String, AdNetworkProvider>()
    private val discovered = AtomicBoolean(false)

    fun canonicalNetworkName(raw: String?): String {
        return when (val normalized = raw?.trim()?.uppercase().orEmpty()) {
            "LIFTOFF", "LIFTOFF_VUNGLE", "LIFTOFF_MONETIZE" -> "VUNGLE"
            else -> normalized
        }
    }

    fun ensureDiscovered() {
        if (!discovered.compareAndSet(false, true)) return
        for (className in KNOWN_PROVIDER_CLASSES) {
            try {
                val clazz = Class.forName(className)
                val instance = clazz.getDeclaredConstructor().newInstance()
                if (instance is AdNetworkProvider) {
                    register(instance)
                    Log.d(TAG, "Auto-registered ad network provider: ${instance.networkName}")
                }
            } catch (_: ClassNotFoundException) {
                // Optional adapter module is not included in host app classpath.
            } catch (e: Throwable) {
                Log.w(TAG, "Failed to auto-register provider $className: ${e.message}")
            }
        }
    }

    fun register(provider: AdNetworkProvider) {
        val key = canonicalNetworkName(provider.networkName)
        if (key.isNotEmpty()) {
            providers[key] = provider
        }
    }

    fun unregister(networkName: String) {
        providers.remove(canonicalNetworkName(networkName))
    }

    fun getProvider(networkName: String): AdNetworkProvider? {
        ensureDiscovered()
        return providers[canonicalNetworkName(networkName)]
    }

    fun getRegisteredProviders(): List<AdNetworkProvider> {
        ensureDiscovered()
        return providers.values.toList()
    }

    fun isAvailable(networkName: String?): Boolean {
        val normalized = canonicalNetworkName(networkName)
        if (normalized == "ADMOB") return true
        if (normalized.isEmpty() || normalized == "NONE" || normalized == "OFF") return false
        return getProvider(normalized) != null
    }
}
