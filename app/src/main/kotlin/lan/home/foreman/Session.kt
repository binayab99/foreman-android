package lan.home.foreman

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** With an API key, [access] is the key and [refresh] is empty. */
class Session(val server: String, @Volatile var access: String, @Volatile var refresh: String, val user: String) {
    override fun toString() = "Session($server)" // Keeps tokens out of logs.
}

/** The list of servers. Each sign-in is encrypted with a key that never leaves the phone's key store. */
class ServerStore(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    /** The id of the server in use, or used last. */
    var current: String
        get() = prefs.getString("current", "").orEmpty()
        set(v) { prefs.edit().putString("current", v).commit() }

    /** The id of the server to open the app with. Empty for the one used last. */
    var first: String
        get() = prefs.getString("first", "").orEmpty()
        set(v) { prefs.edit().putString("first", v).commit() }

    fun load(): List<Saved> {
        if (!prefs.contains("order")) migrate()
        return prefs.getString("order", "").orEmpty().split(' ').filter { it.isNotEmpty() }.mapNotNull { id ->
            Saved.parse(id, prefs.getString("server.$id", "").orEmpty(), prefs.getString("data.$id", null)?.let(::open))
        }
    }

    @Synchronized fun save(s: Saved, order: List<Saved>) {
        prefs.edit().put(s).putString("order", order.joinToString(" ") { it.id }).commit()
    }

    @Synchronized fun remove(id: String, order: List<Saved>) {
        prefs.edit().remove("server.$id").remove("data.$id").putString("order", order.joinToString(" ") { it.id }).commit()
    }

    private fun SharedPreferences.Editor.put(s: Saved): SharedPreferences.Editor {
        putString("server.${s.id}", s.toJson().toString())
        return if (s.session == null) remove("data.${s.id}") else putString("data.${s.id}", seal(s.session))
    }

    /** Up to 1.1 there was one server. It becomes the first on the list, still signed in. */
    private fun migrate() {
        val session = prefs.getString("data", null)?.let(::open)
        val server = session?.server ?: prefs.getString("server", "").orEmpty()
        val e = prefs.edit()
        if (server.isNotEmpty()) {
            val addresses = prefs.getString("addresses", null)?.let(Addresses::parse)?.takeIf { it.has(server) } ?: Addresses.of(server, "")
            e.put(Saved("1", "", session?.user.orEmpty(), addresses, session)).putString("current", "1").putString("order", "1")
        } else e.putString("order", "")
        e.remove("data").remove("server").remove("addresses").commit()
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(NAME, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    private fun open(sealed: String): Session? = runCatching {
        val raw = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance(MODE).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12)) }
        val j = JSONObject(c.doFinal(raw, 12, raw.size - 12).decodeToString())
        Session(j.s("server"), j.s("access"), j.s("refresh"), j.s("user"))
    }.getOrNull()

    private fun seal(s: Session): String {
        val j = JSONObject().put("server", s.server).put("access", s.access).put("refresh", s.refresh).put("user", s.user)
        val c = Cipher.getInstance(MODE).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(j.toString().toByteArray()), Base64.NO_WRAP)
    }

    private companion object { const val NAME = "session"; const val MODE = "AES/GCM/NoPadding" }
}
