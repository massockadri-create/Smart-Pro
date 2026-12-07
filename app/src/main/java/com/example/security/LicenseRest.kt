package com.example.security

import android.content.Context
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Accès Firestore par l'API REST (HTTPS simple) pour la licence.
 * Même sécurité que le SDK : le jeton Firebase de l'utilisateur est envoyé et les règles Firestore s'appliquent.
 * Avantage : fonctionne même quand le flux gRPC/WebChannel du SDK ne se connecte pas, et renvoie des erreurs précises.
 */
internal object LicenseRest {
    class HttpFail(val status: Int, val body: String) : Exception("HTTP $status $body")

    private fun projectId(): String = FirebaseApp.getInstance().options.projectId.orEmpty()
    private fun apiKey(): String = FirebaseApp.getInstance().options.apiKey

    private fun dbPath(context: Context): String =
        "projects/${projectId()}/databases/${context.applicationContext.getString(R.string.firestore_database_id)}/documents"

    private suspend fun token(): String {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw IllegalStateException("Connectez-vous avec Google avant d'activer une licence.")
        return user.getIdToken(false).await().token
            ?: throw IllegalStateException("Jeton de connexion indisponible. Reconnectez-vous.")
    }

    private suspend fun call(context: Context, method: String, suffix: String, body: JSONObject?): String {
        val idToken = token()
        return withContext(Dispatchers.IO) {
            val url = URL("https://firestore.googleapis.com/v1/${dbPath(context)}$suffix?key=${apiKey()}")
            val c = url.openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.setRequestProperty("Authorization", "Bearer $idToken")
                c.setRequestProperty("Content-Type", "application/json")
                if (body != null) {
                    c.doOutput = true
                    c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val status = c.responseCode
                val text = (if (status in 200..299) c.inputStream else c.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) throw HttpFail(status, text)
                text
            } finally {
                c.disconnect()
            }
        }
    }

    private fun parseTs(s: String): Long {
        val main = s.substringBefore('.').removeSuffix("Z")
        val frac = if (s.contains('.')) s.substringAfter('.').removeSuffix("Z") else ""
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val base = fmt.parse(main)?.time ?: 0L
        val ms = if (frac.isNotEmpty()) (frac + "000").take(3).toLong() else 0L
        return base + ms
    }

    /** Début de l'essai (ms) ou null si le document n'existe pas encore. */
    suspend fun getTrialStart(context: Context, uid: String): Long? {
        return try {
            val j = JSONObject(call(context, "GET", "/license_trials/$uid", null))
            j.optJSONObject("fields")?.optJSONObject("startedAt")?.optString("timestampValue")
                ?.takeIf { it.isNotBlank() }?.let { parseTs(it) }
        } catch (e: HttpFail) {
            if (e.status == 404) null else throw e
        }
    }

    suspend fun createTrial(context: Context, uid: String) {
        val name = "${dbPath(context)}/license_trials/$uid"
        val write = JSONObject()
            .put("update", JSONObject().put("name", name)
                .put("fields", JSONObject().put("uid", JSONObject().put("stringValue", uid))))
            .put("updateTransforms", JSONArray().put(
                JSONObject().put("fieldPath", "startedAt").put("setToServerValue", "REQUEST_TIME")))
            .put("currentDocument", JSONObject().put("exists", false))
        try {
            call(context, "POST", ":commit", JSONObject().put("writes", JSONArray().put(write)))
        } catch (e: HttpFail) {
            // 409 / 400 : l'essai existe déjà (créé par un autre appareil) → on le relira.
            if (e.status != 409 && e.status != 400) throw e
        }
    }

    data class RestClaim(val hash: String, val plan: String, val activatedAt: Long)

    suspend fun listClaims(context: Context, uid: String): List<RestClaim> {
        val q = JSONObject().put("structuredQuery", JSONObject()
            .put("from", JSONArray().put(JSONObject().put("collectionId", "license_claims")))
            .put("where", JSONObject().put("fieldFilter", JSONObject()
                .put("field", JSONObject().put("fieldPath", "uid"))
                .put("op", "EQUAL")
                .put("value", JSONObject().put("stringValue", uid)))))
        val arr = JSONArray(call(context, "POST", ":runQuery", q))
        val out = mutableListOf<RestClaim>()
        for (i in 0 until arr.length()) {
            val doc = arr.getJSONObject(i).optJSONObject("document") ?: continue
            val f = doc.optJSONObject("fields") ?: continue
            val ts = f.optJSONObject("activatedAt")?.optString("timestampValue").orEmpty()
            if (ts.isBlank()) continue
            out += RestClaim(
                doc.getString("name").substringAfterLast('/'),
                f.optJSONObject("plan")?.optString("stringValue").orEmpty().ifBlank { "BOUTIQUE" },
                parseTs(ts)
            )
        }
        return out
    }

    suspend fun createClaim(context: Context, hash: String, uid: String, plan: String) {
        val name = "${dbPath(context)}/license_claims/$hash"
        val write = JSONObject()
            .put("update", JSONObject().put("name", name).put("fields", JSONObject()
                .put("uid", JSONObject().put("stringValue", uid))
                .put("plan", JSONObject().put("stringValue", plan))))
            .put("updateTransforms", JSONArray().put(
                JSONObject().put("fieldPath", "activatedAt").put("setToServerValue", "REQUEST_TIME")))
            .put("currentDocument", JSONObject().put("exists", false))
        call(context, "POST", ":commit", JSONObject().put("writes", JSONArray().put(write)))
    }

    /** Message lisible pour une erreur réseau ou serveur. */
    fun explain(e: Throwable): String = when {
        e is HttpFail && e.status == 403 -> "Accès refusé par Firebase (règles Firestore à publier sur la bonne base). [403]"
        e is HttpFail && e.status == 404 -> "Base Firestore introuvable. [404] ${e.body.take(150)}"
        e is HttpFail && e.status == 401 -> "Connexion expirée : déconnectez-vous puis reconnectez-vous. [401]"
        e is HttpFail -> "Erreur Firebase [${e.status}] ${e.body.take(150)}"
        e is java.net.UnknownHostException || e is java.net.SocketTimeoutException || e is java.net.ConnectException ->
            "Impossible de joindre Firebase : vérifiez la connexion. [${e.javaClass.simpleName}]"
        else -> e.message ?: e.javaClass.simpleName
    }
}
