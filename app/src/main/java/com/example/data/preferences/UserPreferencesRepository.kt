package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.sim.SimCryptoEngine
import kotlinx.coroutines.flow.first
import java.security.KeyFactory
import java.security.KeyPair
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec

private val Context.simTalkDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "simtalk_preferences"
)

data class AppSettings(
    val isBangla: Boolean = false,
    val autoSpeakPtt: Boolean = true,
    val playRadioChirp: Boolean = true,
    val preferredSimSlot: Int = 0,
    val darkThemeOverride: Boolean? = true,
    val preferFreeP2p: Boolean = true
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val IS_BANGLA = booleanPreferencesKey("is_bangla")
        val AUTO_SPEAK_PTT = booleanPreferencesKey("auto_speak_ptt")
        val PLAY_RADIO_CHIRP = booleanPreferencesKey("play_radio_chirp")
        val PREFERRED_SIM_SLOT = intPreferencesKey("preferred_sim_slot")
        val THEME_MODE = intPreferencesKey("theme_mode") // 0 = Dark, 1 = Light, 2 = System
        val EC_PRIVATE_B64 = stringPreferencesKey("ec_private_b64")
        val EC_PUBLIC_B64 = stringPreferencesKey("ec_public_b64")
        val LOCAL_P2P_ID = stringPreferencesKey("local_p2p_id")
        val PREFER_FREE_P2P = booleanPreferencesKey("prefer_free_p2p")
    }

    val settingsFlow: Flow<AppSettings> = context.simTalkDataStore.data.map { prefs ->
        val themeMode = prefs[Keys.THEME_MODE] ?: 0
        AppSettings(
            isBangla = prefs[Keys.IS_BANGLA] ?: false,
            autoSpeakPtt = prefs[Keys.AUTO_SPEAK_PTT] ?: true,
            playRadioChirp = prefs[Keys.PLAY_RADIO_CHIRP] ?: true,
            preferredSimSlot = prefs[Keys.PREFERRED_SIM_SLOT] ?: 0,
            darkThemeOverride = when (themeMode) {
                1 -> false
                2 -> null
                else -> true
            },
            preferFreeP2p = prefs[Keys.PREFER_FREE_P2P] ?: true
        )
    }

    suspend fun getOrCreateLocalP2pId(): String {
        val prefs = context.simTalkDataStore.data.first()
        val existing = prefs[Keys.LOCAL_P2P_ID]
        if (!existing.isNullOrBlank()) return existing
        val randomSuffix = (1000..9999).random()
        val generated = "9900$randomSuffix"
        context.simTalkDataStore.edit { it[Keys.LOCAL_P2P_ID] = generated }
        return generated
    }

    suspend fun getOrCreateDeviceEcKeyPair(): KeyPair {
        val prefs = context.simTalkDataStore.data.first()
        val privB64 = prefs[Keys.EC_PRIVATE_B64]
        val pubB64 = prefs[Keys.EC_PUBLIC_B64]
        if (!privB64.isNullOrBlank() && !pubB64.isNullOrBlank()) {
            val loaded = runCatching {
                val kf = KeyFactory.getInstance("EC")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(SimCryptoEngine.decodeBase64(privB64)))
                val pub = kf.generatePublic(X509EncodedKeySpec(SimCryptoEngine.decodeBase64(pubB64)))
                KeyPair(pub, priv)
            }.getOrNull()
            if (loaded != null) return loaded
        }

        val generated = SimCryptoEngine.generateEcKeyPair()
        val newPriv = SimCryptoEngine.encodeBase64(generated.private.encoded)
        val newPub = SimCryptoEngine.encodeBase64(generated.public.encoded)
        context.simTalkDataStore.edit {
            it[Keys.EC_PRIVATE_B64] = newPriv
            it[Keys.EC_PUBLIC_B64] = newPub
        }
        return generated
    }

    suspend fun setBangla(enabled: Boolean) {
        context.simTalkDataStore.edit { it[Keys.IS_BANGLA] = enabled }
    }

    suspend fun setAutoSpeakPtt(enabled: Boolean) {
        context.simTalkDataStore.edit { it[Keys.AUTO_SPEAK_PTT] = enabled }
    }

    suspend fun setPlayRadioChirp(enabled: Boolean) {
        context.simTalkDataStore.edit { it[Keys.PLAY_RADIO_CHIRP] = enabled }
    }

    suspend fun setPreferredSimSlot(slotIndex: Int) {
        context.simTalkDataStore.edit { it[Keys.PREFERRED_SIM_SLOT] = slotIndex }
    }

    suspend fun setThemeMode(mode: Int) {
        context.simTalkDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setPreferFreeP2p(enabled: Boolean) {
        context.simTalkDataStore.edit { it[Keys.PREFER_FREE_P2P] = enabled }
    }
}
