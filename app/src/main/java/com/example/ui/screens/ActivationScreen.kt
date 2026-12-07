package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.security.LicenseManager
import com.example.security.LicenseState
import com.example.ui.components.PremiumSurfaceCard
import com.example.ui.theme.LocalSmartStoreColors
import com.example.ui.theme.SmartStoreProTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Accès à l'état de la licence et à l'écran de renouvellement depuis n'importe quel écran. */
class LicenseController(val state: LicenseState, val openRenewal: () -> Unit)

val LocalLicense = staticCompositionLocalOf<LicenseController?> { null }

/**
 * Enveloppe l'application : vérifie la licence (cache local + synchronisation Firestore), verrouille l'accès
 * à l'expiration, rappelle l'échéance 3 jours avant et permet de renouveler à tout moment.
 */
@Composable
fun LicenseGate(uid: String, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember(uid) { mutableStateOf(LicenseManager.check(context, uid)) }
    var showRenewal by remember { mutableStateOf(false) }
    var reminded by remember(uid) { mutableStateOf(false) }

    LaunchedEffect(uid) {
        LicenseManager.sync(context, uid)
        state = LicenseManager.check(context, uid)
        while (true) {
            delay(60_000L)
            state = LicenseManager.check(context, uid)
        }
    }

    val submit: suspend (String) -> Result<String> = { code ->
        val r = LicenseManager.activate(context, uid, code)
        state = LicenseManager.check(context, uid)
        r
    }
    val refresh: suspend () -> Unit = {
        LicenseManager.sync(context, uid)
        state = LicenseManager.check(context, uid)
    }

    if (!state.unlocked) {
        SmartStoreProTheme(darkTheme = false) {
            ActivationScreen(state = state, onSubmit = submit, onRefresh = refresh)
        }
        return
    }

    CompositionLocalProvider(
        LocalLicense provides LicenseController(state) { showRenewal = true }
    ) {
        content()
    }

    if (showRenewal) {
        SmartStoreProTheme(darkTheme = false) {
            AlertDialog(
                onDismissRequest = { showRenewal = false },
                title = { Text("Licence · ${state.plan}") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("Il vous reste ${state.daysLeft} jour(s). Un nouveau code s'ajoute à la fin de votre licence actuelle.")
                        Spacer(Modifier.height(12.dp))
                        ActivationForm(onSubmit = submit, onDone = { showRenewal = false })
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { showRenewal = false }) { Text("Fermer") } }
            )
        }
    } else if (!reminded && state.daysLeft <= 3) {
        SmartStoreProTheme(darkTheme = false) {
            AlertDialog(
                onDismissRequest = { reminded = true },
                title = { Text("Licence bientôt expirée") },
                text = { Text("Il vous reste ${state.daysLeft} jour(s) (${state.plan}). Renouvelez maintenant pour ne pas être bloqué.") },
                confirmButton = {
                    Button(onClick = { reminded = true; showRenewal = true }, shape = RoundedCornerShape(14.dp)) { Text("Renouveler") }
                },
                dismissButton = { TextButton(onClick = { reminded = true }) { Text("Plus tard") } }
            )
        }
    }
}

@Composable
fun ActivationScreen(
    state: LicenseState,
    onSubmit: suspend (String) -> Result<String>,
    onRefresh: suspend () -> Unit
) {
    val ext = LocalSmartStoreColors.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(24.dp))
            Text("🏪", style = MaterialTheme.typography.displayMedium)
            Text("SMART STORE", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold), color = ext.violetPrimary)
            Text(
                if (state.clockTampered) "L'heure de l'appareil a été modifiée. Remettez l'heure correcte puis actualisez."
                else "Votre licence a expiré. Activez un code pour continuer.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium
            )
            PremiumSurfaceCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("🟢 BOUTIQUE · 5 000 FCFA / mois", fontWeight = FontWeight.Bold)
                    Text("Produits illimités, caisse, stock, factures", style = MaterialTheme.typography.bodySmall)
                    Text("🔵 ENTREPRISE · 25 000 FCFA / mois", fontWeight = FontWeight.Bold)
                    Text("Impression, code-barres, plusieurs caissiers", style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                "1. Payez par MTN MoMo ou Orange Money\n2. Envoyez le reçu sur WhatsApp\n3. Recevez votre code et tapez-le ici :",
                style = MaterialTheme.typography.bodySmall
            )
            ActivationForm(onSubmit = onSubmit, onDone = {})
            OutlinedButton(
                onClick = { scope.launch { refreshing = true; onRefresh(); refreshing = false } },
                enabled = !refreshing,
                shape = RoundedCornerShape(14.dp)
            ) { Text(if (refreshing) "Vérification…" else "J'ai déjà un code actif · Actualiser") }
            WhatsAppButtons()
        }
    }
}

@Composable
private fun WhatsAppButtons() {
    val context = LocalContext.current
    Text("Numéros de paiement & WhatsApp", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
    LicenseManager.SUPPORT_CONTACTS.forEach { c ->
        TextButton(onClick = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${c.number}")))
            }
        }) { Text("${c.label} · +${c.number} · WhatsApp") }
    }
}

@Composable
private fun ActivationForm(onSubmit: suspend (String) -> Result<String>, onDone: () -> Unit) {
    val ext = LocalSmartStoreColors.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var success by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedTextField(
            value = code,
            onValueChange = { code = it.uppercase(); message = null },
            placeholder = { Text("SMART-BOUTIQUE-XXXX") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    onSubmit(code)
                        .onSuccess {
                            success = true
                            message = "✅ Licence $it activée. Merci !"
                            code = ""
                            delay(1200)
                            onDone()
                        }
                        .onFailure {
                            success = false
                            message = "❌ ${it.message}"
                        }
                    busy = false
                }
            },
            enabled = code.isNotBlank() && !busy,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text(if (busy) "Vérification…" else "ACTIVER MA BOUTIQUE", fontWeight = FontWeight.Bold) }
        message?.let {
            Text(it, color = if (success) ext.successGreen else MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
    }
}
