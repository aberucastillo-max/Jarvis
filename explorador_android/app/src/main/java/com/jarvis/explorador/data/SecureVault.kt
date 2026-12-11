package com.jarvis.explorador.data

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Bóveda de secretos con cifrado de sobre (envelope encryption), el mismo modelo que AWS KMS:
 *
 *  - Clave maestra AES-256 generada DENTRO del Android Keystore (StrongBox si el equipo lo tiene,
 *    si no el entorno seguro TEE). No se puede exportar: ni la app ni un atacante con los archivos
 *    de la app pueden leerla. Solo se puede usar con el dispositivo desbloqueado.
 *  - Cada secreto se cifra con su propia clave de datos aleatoria AES-256-GCM (como un data key de KMS).
 *  - La clave de datos se guarda "envuelta" (cifrada) con la clave maestra; en claro solo vive
 *    un instante en memoria y se borra.
 *  - GCM autentica: cualquier manipulación del dato o del nombre (AAD) hace fallar el descifrado.
 *  - Rotación: [rotate] crea una clave maestra nueva y vuelve a envolver todos los secretos.
 */
object SecureVault {
    private const val ALIAS = "explorador_vault_master"
    private const val PREFS = "boveda"
    private const val VERSION = "v1"
    private val random = SecureRandom()

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun generate(strongBox: Boolean, unlocked: Boolean): SecretKey {
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val b = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
        if (Build.VERSION.SDK_INT >= 28) {
            if (strongBox) b.setIsStrongBoxBacked(true)
            if (unlocked) b.setUnlockedDeviceRequired(true)
        }
        kg.init(b.build())
        return kg.generateKey()
    }

    @Synchronized
    private fun masterKey(): SecretKey {
        (keyStore().getKey(ALIAS, null) as? SecretKey)?.let { return it }
        // Del más fuerte al más compatible: StrongBox + solo desbloqueado → TEE + desbloqueado → TEE.
        val attempts = listOf(true to true, false to true, false to false)
        var last: Exception? = null
        for ((sb, ul) in attempts) {
            try { return generate(sb, ul) } catch (e: Exception) { last = e; runCatching { keyStore().deleteEntry(ALIAS) } }
        }
        throw IllegalStateException("No se pudo crear la clave segura", last)
    }

    /** Dónde vive la clave maestra: "StrongBox (chip de seguridad)", "Hardware seguro (TEE)" o "Software". */
    fun securityLevel(): String = runCatching {
        val key = masterKey()
        val info = SecretKeyFactory.getInstance(key.algorithm, "AndroidKeyStore").getKeySpec(key, KeyInfo::class.java) as KeyInfo
        if (Build.VERSION.SDK_INT >= 31) when (info.securityLevel) {
            KeyProperties.SECURITY_LEVEL_STRONGBOX -> "StrongBox (chip de seguridad)"
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "hardware seguro (TEE)"
            else -> "software"
        } else {
            @Suppress("DEPRECATION")
            if (info.isInsideSecureHardware) "hardware seguro (TEE)" else "software"
        }
    }.getOrDefault("no disponible")

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)

    /** Cifra [plain] con una clave de datos nueva y la envuelve con la clave maestra. */
    fun seal(plain: ByteArray, name: String): String {
        val dataKey = ByteArray(32).also { random.nextBytes(it) }
        try {
            val iv = ByteArray(12).also { random.nextBytes(it) }
            val c1 = Cipher.getInstance("AES/GCM/NoPadding")
            c1.init(Cipher.ENCRYPT_MODE, SecretKeySpec(dataKey, "AES"), GCMParameterSpec(128, iv))
            c1.updateAAD("dato:$name".toByteArray())
            val ct = c1.doFinal(plain)

            val c2 = Cipher.getInstance("AES/GCM/NoPadding")
            c2.init(Cipher.ENCRYPT_MODE, masterKey()) // IV aleatorio generado por el Keystore
            c2.updateAAD("clave:$name".toByteArray())
            val wrapped = c2.doFinal(dataKey)
            return listOf(VERSION, b64(c2.iv), b64(wrapped), b64(iv), b64(ct)).joinToString(".")
        } finally {
            dataKey.fill(0)
        }
    }

    /** Descifra un sobre; devuelve null si fue manipulado o la clave ya no existe. */
    fun open(blob: String, name: String): ByteArray? = runCatching {
        val p = blob.split('.')
        require(p.size == 5 && p[0] == VERSION)
        val c2 = Cipher.getInstance("AES/GCM/NoPadding")
        c2.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(128, unb64(p[1])))
        c2.updateAAD("clave:$name".toByteArray())
        val dataKey = c2.doFinal(unb64(p[2]))
        try {
            val c1 = Cipher.getInstance("AES/GCM/NoPadding")
            c1.init(Cipher.DECRYPT_MODE, SecretKeySpec(dataKey, "AES"), GCMParameterSpec(128, unb64(p[3])))
            c1.updateAAD("dato:$name".toByteArray())
            c1.doFinal(unb64(p[4]))
        } finally {
            dataKey.fill(0)
        }
    }.getOrNull()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun put(ctx: Context, name: String, value: String?) {
        val e = prefs(ctx).edit()
        if (value == null) e.remove(name) else e.putString(name, seal(value.toByteArray(Charsets.UTF_8), name))
        e.apply()
    }

    fun get(ctx: Context, name: String): String? =
        prefs(ctx).getString(name, null)?.let { open(it, name) }?.toString(Charsets.UTF_8)

    /** Rotación de la clave maestra: descifra todo, crea una clave nueva y vuelve a cifrar. */
    @Synchronized
    fun rotate(ctx: Context): Int {
        val p = prefs(ctx)
        val plain = p.all.keys.associateWith { k -> p.getString(k, null)?.let { open(it, k) } }
        keyStore().deleteEntry(ALIAS)
        val e = p.edit()
        var n = 0
        plain.forEach { (k, v) -> if (v != null) { e.putString(k, seal(v, k)); n++ } else e.remove(k) }
        e.apply()
        plain.values.forEach { it?.fill(0) }
        return n
    }
}
