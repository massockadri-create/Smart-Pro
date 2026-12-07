package com.example.security

import android.content.Context
import com.example.R
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.security.MessageDigest

/** État de la licence affiché à l'utilisateur et utilisé pour verrouiller l'application. */
data class LicenseState(
    val unlocked: Boolean,
    val daysLeft: Int,
    val plan: String,
    val clockTampered: Boolean = false
)

/**
 * Licence SMART STORE : 7 jours d'essai, puis codes d'activation de 30 jours (BOUTIQUE / ENTREPRISE).
 *
 * Les codes sont vérifiés par Firestore (règles de sécurité), pas par l'application :
 *  - collection `license_claims/{SHA-256 du code}` : un code ne peut être « réclamé » qu'une seule fois, par un seul
 *    compte Google, et seulement s'il figure dans la liste des règles ;
 *  - collection `license_trials/{uid}` : date de début de l'essai, horodatée par le serveur (réinstaller l'app ou
 *    effacer ses données ne relance plus l'essai pour un même compte) ;
 *  - plusieurs codes s'enchaînent (chaque code ajoute 30 jours à la fin de la licence en cours).
 * Le résultat est mis en cache sur l'appareil : l'application reste utilisable hors connexion.
 */
object LicenseManager {
    /** Contact de vente / paiement : libellé, numéro international sans « + ». Liste vide = rien d'affiché. */
    data class SupportContact(val label: String, val number: String)

    val SUPPORT_CONTACTS: List<SupportContact> = listOf(
        SupportContact("Orange Money", "237693827462"),
        SupportContact("Orange Money", "237699703171"),
        SupportContact("MTN MoMo", "237683554844")
    )

    private const val PREFS = "smart_license"
    private const val K_INSTALL = "smart_install_date"
    private const val K_LAST_SEEN = "smart_last_seen"
    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val TRIAL_DAYS = 7
    private const val LICENSE_DAYS = 30
    private const val NET_TIMEOUT_MS = 15_000L
    private val CODE_FORMAT = Regex("^SMART-(BOUTIQUE|ENTREPRISE)-[A-Z0-9]{4}$")

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun ceilDays(ms: Long): Int = ((ms + DAY_MS - 1) / DAY_MS).toInt().coerceAtLeast(0)

    private fun firestore(context: Context): FirebaseFirestore =
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))

    /** Calcul local (instantané, sans réseau) à partir du cache. */
    fun check(context: Context, uid: String, now: Long = System.currentTimeMillis()): LicenseState {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var install = p.getLong(K_INSTALL, 0L)
        if (install == 0L) {
            install = now
            p.edit().putLong(K_INSTALL, now).putLong(K_LAST_SEEN, now).apply()
        }
        val cachedPlan = p.getString("cp_$uid", "") ?: ""
        val lastSeen = p.getLong(K_LAST_SEEN, now)
        // Horloge reculée de plus d'un jour : contournement probable de l'essai ou de la licence.
        if (now + DAY_MS < lastSeen) {
            return LicenseState(false, 0, cachedPlan.ifBlank { "ESSAI GRATUIT" }, clockTampered = true)
        }
        if (now > lastSeen) p.edit().putLong(K_LAST_SEEN, now).apply()

        val end = p.getLong("ce_$uid", 0L)
        if (end > now) return LicenseState(true, ceilDays(end - now), cachedPlan.ifBlank { "LICENCE" })

        val cloudTrial = p.getLong("ct_$uid", 0L)
        val trialStart = if (cloudTrial > 0L) minOf(install, cloudTrial) else install
        val trialEnd = trialStart + TRIAL_DAYS * DAY_MS
        return if (trialEnd > now) LicenseState(true, ceilDays(trialEnd - now), "ESSAI GRATUIT")
        else LicenseState(false, 0, "ESSAI GRATUIT")
    }

    private data class Claim(val hash: String, val plan: String, val activatedAt: Long)

    /** Synchronise l'essai et les codes du compte avec Firestore, puis met à jour le cache local. */
    suspend fun sync(context: Context, uid: String): Result<Unit> {
        return try {
            withTimeout(NET_TIMEOUT_MS) {
                val db = firestore(context)
                val trialRef = db.collection("license_trials").document(uid)
                var snap = trialRef.get(Source.SERVER).await()
                if (!snap.exists()) {
                    trialRef.set(mapOf("uid" to uid, "startedAt" to FieldValue.serverTimestamp())).await()
                    snap = trialRef.get(Source.SERVER).await()
                }
                val trialStart = snap.getTimestamp("startedAt")?.toDate()?.time ?: 0L

                val claims = db.collection("license_claims")
                    .whereEqualTo("uid", uid)
                    .get(Source.SERVER)
                    .await()
                    .documents
                    .mapNotNull { d ->
                        val at = d.getTimestamp("activatedAt")?.toDate()?.time ?: return@mapNotNull null
                        Claim(d.id, d.getString("plan") ?: "BOUTIQUE", at)
                    }
                    .sortedBy { it.activatedAt }
                var end = 0L
                claims.forEach { end = maxOf(end, it.activatedAt) + LICENSE_DAYS * DAY_MS }

                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putLong("ct_$uid", trialStart)
                    .putLong("ce_$uid", end)
                    .putString("cp_$uid", claims.lastOrNull()?.plan ?: "")
                    .putString("ch_$uid", claims.joinToString(",") { it.hash })
                    .apply()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Connexion trop lente. Réessaie avec une meilleure connexion."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            val msg = when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "Accès refusé par Firebase (règles Firestore non publiées sur la bonne base). [PERMISSION_DENIED]"
                FirebaseFirestoreException.Code.NOT_FOUND ->
                    "Base Firestore introuvable : vérifiez l'identifiant de la base dans l'application. [NOT_FOUND]"
                FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "Connexion à Firebase impossible. [${e.code}] ${e.message.orEmpty().take(200)}"
                else -> "Erreur Firebase : ${e.code}. ${e.message.orEmpty().take(120)}"
            }
            Result.failure(IllegalStateException(msg))
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Erreur de vérification : ${e.javaClass.simpleName}. ${e.message.orEmpty().take(120)}"))
        }
    }

    /** Active un code (connexion internet requise). Retourne le plan activé ou une erreur lisible. */
    suspend fun activate(context: Context, uid: String, rawCode: String): Result<String> {
        val code = rawCode.trim().uppercase()
        val match = CODE_FORMAT.matchEntire(code)
            ?: return Result.failure(IllegalArgumentException("Format invalide. Exemple : SMART-BOUTIQUE-A7K9"))
        val plan = match.groupValues[1]
        val hash = sha256(code)

        sync(context, uid).onFailure { return Result.failure(it) }
        val already = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("ch_$uid", "").orEmpty().split(",")
        if (hash in already) {
            return Result.failure(IllegalStateException("Ce code est déjà activé sur votre compte."))
        }
        return try {
            withTimeout(NET_TIMEOUT_MS) {
                firestore(context).collection("license_claims").document(hash)
                    .set(mapOf("uid" to uid, "plan" to plan, "activatedAt" to FieldValue.serverTimestamp()))
                    .await()
            }
            sync(context, uid).map { plan }.recover { plan }
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Connexion trop lente. Réessaie avec une meilleure connexion."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Result.failure(IllegalStateException("Code invalide ou déjà utilisé sur un autre compte."))
            } else {
                Result.failure(IllegalStateException("Activation impossible pour le moment. Réessaie plus tard."))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Activation impossible pour le moment. Réessaie plus tard."))
        }
    }
}
