package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Logo personnel du magasin ou de l'entreprise (remplace le logo prédéfini partout : application, factures, rapports, fiches de paie).
 * L'image est réduite (512 px max) et conservée dans le stockage privé de l'application.
 */
object BrandLogo {
    private const val FILE_NAME = "store_logo.png"
    private const val MAX_SIDE = 512

    /** Change à chaque modification : les écrans qui le lisent se redessinent. */
    var version by mutableIntStateOf(0)
        private set

    @Volatile
    private var cached: Bitmap? = null
    @Volatile
    private var cachedDataUri: String? = null

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE_NAME)

    /** À appeler au démarrage de l'application. */
    fun init(context: Context) {
        BrandText.init(context)
        val f = file(context)
        cached = if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() else null
        cachedDataUri = null
        version++
    }

    fun bitmap(): Bitmap? = cached

    /** Lit `version` pour que les écrans qui l'affichent se mettent à jour après un import ou un retrait. */
    val hasCustomLogo: Boolean get() = version >= 0 && cached != null

    /** Logo prêt à être inséré dans une page HTML (data URI PNG), ou null. */
    fun dataUri(): String? {
        val bmp = cached ?: return null
        cachedDataUri?.let { return it }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        val uri = "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        cachedDataUri = uri
        return uri
    }

    /** Enregistre l'image choisie. Retourne false si le fichier n'est pas une image lisible. */
    fun save(context: Context, uri: Uri): Boolean = runCatching {
        val resolver = context.applicationContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_SIDE && bounds.outHeight / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return@runCatching false
        val scale = MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)
        val finalBmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true)
        } else decoded
        file(context).outputStream().use { finalBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        cached = finalBmp
        cachedDataUri = null
        version++
        true
    }.getOrDefault(false)

    /** Revient au logo prédéfini choisi dans les paramètres. */
    fun clear(context: Context) {
        runCatching { file(context).delete() }
        cached = null
        cachedDataUri = null
        version++
    }
}

/**
 * Textes modifiables des documents : pays (cadre « Structure ») et bandeau doré sous l'en-tête.
 * Enregistrés sur ce téléphone ; une valeur vide revient au texte par défaut.
 */
object BrandText {
    const val DEFAULT_COUNTRY = "Cameroun"
    const val DEFAULT_BANNER = "Ventes  •  Stock  •  Services"
    private const val PREFS = "brand_text"

    @Volatile
    private var country: String = DEFAULT_COUNTRY
    @Volatile
    private var banner: String = DEFAULT_BANNER

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        country = p.getString("country", "").orEmpty().trim().ifBlank { DEFAULT_COUNTRY }
        banner = p.getString("banner", "").orEmpty().trim().ifBlank { DEFAULT_BANNER }
    }

    fun country(): String = country
    fun banner(): String = banner

    fun save(context: Context, newCountry: String, newBanner: String) {
        val c = newCountry.trim().take(40)
        val b = newBanner.trim().take(60)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("country", c).putString("banner", b).apply()
        init(context)
    }
}
