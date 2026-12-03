@file:Suppress("DEPRECATION")

package com.theveloper.pixelplay.data.stream

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

/**
 * Creates EncryptedSharedPreferences without ever silently falling back to plaintext disk storage.
 * On Keystore corruption, wipes the corrupted prefs file (and any legacy `_plain` file) and retries once.
 * If hardware/Keystore encryption still cannot be initialized, falls back to an in-memory ephemeral
 * SharedPreferences so credentials are never written to disk in plaintext.
 */
object EncryptedPrefsFactory {

    fun create(context: Context, fileName: String): SharedPreferences {
        // Opportunistically purge any legacy plaintext fallback file from older versions.
        runCatching { context.deleteSharedPreferences("${fileName}_plain") }

        return runCatching {
            openEncrypted(context, fileName)
        }.recoverCatching { firstError ->
            Timber.e(firstError, "EncryptedPrefsFactory: failed to open %s, resetting encrypted store", fileName)
            runCatching { context.deleteSharedPreferences(fileName) }
            openEncrypted(context, fileName)
        }.getOrElse { secondError ->
            Timber.e(secondError, "EncryptedPrefsFactory: retry failed for %s, using ephemeral in-memory store", fileName)
            InMemorySharedPreferences()
        }
    }

    private fun openEncrypted(context: Context, fileName: String): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            fileName,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = ConcurrentHashMap<String, Any>()
        private val listeners = ConcurrentHashMap.newKeySet<SharedPreferences.OnSharedPreferenceChangeListener>()

        override fun getAll(): MutableMap<String, *> = HashMap(data)
        override fun getString(key: String?, defValue: String?): String? =
            key?.let { data[it] as? String } ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            key?.let { (data[it] as? Set<String>)?.toMutableSet() } ?: defValues
        override fun getInt(key: String?, defValue: Int): Int =
            key?.let { data[it] as? Int } ?: defValue
        override fun getLong(key: String?, defValue: Long): Long =
            key?.let { data[it] as? Long } ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float =
            key?.let { data[it] as? Float } ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            key?.let { data[it] as? Boolean } ?: defValue
        override fun contains(key: String?): Boolean = key != null && data.containsKey(key)

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {
            if (listener != null) listeners.add(listener)
        }

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {
            if (listener != null) listeners.remove(listener)
        }

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val updates = LinkedHashMap<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?) = apply { if (key != null) updates[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
                if (key != null) updates[key] = values?.toSet()
            }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) updates[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) updates[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) updates[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) updates[key] = value }
            override fun remove(key: String?) = apply { if (key != null) updates[key] = null }
            override fun clear() = apply { clearAll = true }

            override fun commit(): Boolean {
                val changedKeys = LinkedHashSet<String>()
                if (clearAll) {
                    changedKeys.addAll(data.keys)
                    data.clear()
                }
                updates.forEach { (k, v) ->
                    if (v == null) data.remove(k) else data[k] = v
                    changedKeys.add(k)
                }
                changedKeys.forEach { key ->
                    listeners.forEach { it.onSharedPreferenceChanged(this@InMemorySharedPreferences, key) }
                }
                return true
            }

            override fun apply() {
                commit()
            }
        }
    }
}
