package online.primetriple4.work

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** What the login screen pre-fills. [mode] 0 = license key, 1 = username & password. */
class SavedLogin(val mode: Int, val key: String, val user: String, val pass: String)

/**
 * Remembers the last credentials that logged in successfully, so the login screen comes back filled in.
 * Stored encrypted (AES-GCM, key kept in the Android Keystore, never leaves the device). If the key is lost
 * (reinstall, restore from backup) the saved copy simply cannot be read and the fields start empty.
 */
object LoginStore {
    private const val ALIAS = "aurum_login_key"
    private const val PREFS = "aurum_login"
    private const val ENTRY = "saved"

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun load(ctx: Context): SavedLogin? = try {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(ENTRY, null) ?: return null
        val bytes = Base64.decode(raw, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        val j = JSONObject(String(c.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8))
        SavedLogin(j.optInt("mode", 0), j.optString("key"), j.optString("user"), j.optString("pass"))
    } catch (e: Exception) { null }

    /** Saves the credentials of the method that just worked; the other method's saved values are kept. */
    fun save(ctx: Context, mode: Int, key: String, user: String, pass: String) {
        try {
            val old = load(ctx)
            val j = JSONObject()
                .put("mode", mode)
                .put("key", if (mode == 0) key else old?.key ?: "")
                .put("user", if (mode == 1) user else old?.user ?: "")
                .put("pass", if (mode == 1) pass else old?.pass ?: "")
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, secretKey())
            val out = c.iv + c.doFinal(j.toString().toByteArray(Charsets.UTF_8))
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(ENTRY, Base64.encodeToString(out, Base64.NO_WRAP)).apply()
        } catch (e: Exception) { /* saving is a convenience; never block the login */ }
    }

    fun clear(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(ENTRY).apply() }
}
