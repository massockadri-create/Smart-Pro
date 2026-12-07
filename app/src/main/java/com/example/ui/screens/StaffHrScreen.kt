package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.components.*
import com.example.ui.theme.LocalSmartStoreColors
import com.example.util.DocumentExporter
import com.example.util.Formatters
import com.example.util.HrCalculator
import java.text.SimpleDateFormat
import java.util.Locale

private val HR_TABS = listOf("Équipe", "Présences", "Congés", "Paie", "Notes RH")
private val PAY_METHODS = listOf("Espèces", "Mobile Money", "Orange Money", "MTN MoMo", "Virement")

private fun parseFrDate(raw: String): Long? = runCatching {
    SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).apply { isLenient = false }.parse(raw.trim())?.time
}.getOrNull()

private fun todayFr(): String = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(System.currentTimeMillis())

@Composable
private fun attendanceColor(status: String): Color {
    val ext = LocalSmartStoreColors.current
    return when (status) {
        "PRESENT" -> ext.successGreen
        "RETARD" -> ext.orangeAccent
        "ABSENT" -> MaterialTheme.colorScheme.error
        "ABSENT_JUSTIFIE" -> ext.goldOnSoft
        "CONGE" -> ext.violetPrimary
        "MISSION" -> ext.midnightSecondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
private fun UserPicker(users: List<UserEntity>, selectedId: Long?, onSelect: (UserEntity) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        users.forEach { u ->
            FilterChip(
                selected = selectedId == u.id,
                onClick = { onSelect(u) },
                shape = RoundedCornerShape(14.dp),
                label = { Text(u.fullName, fontWeight = FontWeight.SemiBold) }
            )
        }
    }
}

@Composable
fun StaffHrScreen(
    users: List<UserEntity>,
    attendance: List<AttendanceEntity>,
    leaves: List<LeaveRequestEntity>,
    adjustments: List<PayAdjustmentEntity>,
    payslips: List<PayslipEntity>,
    notes: List<HrNoteEntity>,
    sales: List<SaleEntity>,
    settings: StoreSettingsEntity,
    onClockIn: (UserEntity) -> Unit,
    onClockOut: (UserEntity) -> Unit,
    onRecordAttendance: (UserEntity, String, String, Int, String) -> Unit,
    onDeleteAttendance: (AttendanceEntity) -> Unit,
    onAddLeave: (UserEntity, String, Long, Long, String, Boolean) -> Unit,
    onDecideLeave: (LeaveRequestEntity, Boolean) -> Unit,
    onDeleteLeave: (LeaveRequestEntity) -> Unit,
    onAddAdjustment: (UserEntity, String, Double, String, String) -> Unit,
    onDeleteAdjustment: (PayAdjustmentEntity) -> Unit,
    onPaySalary: (UserEntity, String, String, (PayslipEntity) -> Unit) -> Unit,
    onAddNote: (UserEntity, String, String, Int) -> Unit,
    onDeleteNote: (HrNoteEntity) -> Unit
) {
    val ext = LocalSmartStoreColors.current
    val context = LocalContext.current
    val staff = remember(users) { users.filter { it.isActive } }
    var tab by remember { mutableStateOf(0) }
    var period by remember { mutableStateOf(HrCalculator.periodKey(System.currentTimeMillis())) }

    var attendanceDialogFor by remember { mutableStateOf<UserEntity?>(null) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var adjustmentDialogFor by remember { mutableStateOf<UserEntity?>(null) }
    var payDialogFor by remember { mutableStateOf<UserEntity?>(null) }
    var noteDialogFor by remember { mutableStateOf<UserEntity?>(null) }
    var pendingSlip by remember { mutableStateOf<PayslipEntity?>(null) }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val slip = pendingSlip
        if (uri != null && slip != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    DocumentExporter.writePayslipPdf(out, settings, slip, users.find { it.id == slip.userId })
                }
            }
        }
    }

    val todayKey = HrCalculator.dayKey(System.currentTimeMillis())
    val todayRows = remember(attendance, todayKey) { attendance.filter { it.dayKey == todayKey } }
    val presentToday = todayRows.count { it.status == "PRESENT" || it.status == "RETARD" || it.status == "MISSION" }
    val absentToday = todayRows.count { it.status == "ABSENT" || it.status == "ABSENT_JUSTIFIE" }
    val onLeaveToday = todayRows.count { it.status == "CONGE" }
    val pendingLeaves = leaves.count { it.status == "EN_ATTENTE" }
    val payroll = remember(staff) { staff.sumOf { it.salaryFcfa } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Gestion du personnel",
                subtitle = "Présences, congés, avances & primes, paie et suivi RH · espace administrateur"
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    KpiMetricCard(
                        title = "Présents aujourd'hui",
                        value = "$presentToday / ${staff.size}",
                        subtitle = "$absentToday absent(s) · $onLeaveToday en congé",
                        icon = Icons.Rounded.HowToReg,
                        accentColor = ext.successGreen,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Masse salariale",
                        value = Formatters.fcfaCompact(payroll),
                        subtitle = "${staff.size} employé(s) actif(s)",
                        icon = Icons.Rounded.Payments,
                        accentColor = ext.violetPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    KpiMetricCard(
                        title = "Congés à valider",
                        value = "$pendingLeaves",
                        subtitle = if (pendingLeaves > 0) "Action requise" else "Rien en attente",
                        icon = Icons.Rounded.BeachAccess,
                        accentColor = ext.orangeAccent,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Fiches de paie",
                        value = "${payslips.size}",
                        subtitle = "Émises au total",
                        icon = Icons.Rounded.Receipt,
                        accentColor = ext.midnightSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HR_TABS.forEachIndexed { i, label ->
                    FilterChip(
                        selected = tab == i,
                        onClick = { tab = i },
                        shape = RoundedCornerShape(14.dp),
                        label = { Text(label, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
        }

        when (tab) {
            // ---------------------------------------------------------------- ÉQUIPE
            0 -> {
                if (staff.isEmpty()) {
                    item { EmptyStateCard("Aucun employé actif", "Créez vos employés dans « Utilisateurs & Permissions ».") }
                }
                items(staff, key = { "hr_team_${it.id}" }) { u ->
                    val today = todayRows.find { it.userId == u.id }
                    val b = HrCalculator.compute(u, HrCalculator.periodKey(System.currentTimeMillis()), attendance, adjustments)
                    val monthKey = HrCalculator.periodKey(System.currentTimeMillis())
                    val mySales = sales.filter {
                        it.userId == u.id && it.status == "VALIDEE" && HrCalculator.periodKey(it.createdAt) == monthKey
                    }
                    PremiumSurfaceCard(modifier = Modifier.animateItem()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(u.fullName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Text(
                                        "${u.positionTitle.ifBlank { u.roleCode }} · depuis ${Formatters.date(u.hiredAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.violetPrimary
                                    )
                                }
                                val st = today?.status
                                StatusBadge(
                                    if (st == null) "NON POINTÉ" else HrCalculator.attendanceLabel(st).uppercase(),
                                    if (st == null) MaterialTheme.colorScheme.onSurfaceVariant else attendanceColor(st)
                                )
                            }
                            if (today != null && today.checkInAt > 0L) {
                                Text(
                                    "Arrivée ${Formatters.time(today.checkInAt)}" +
                                        (if (today.lateMinutes > 0) " (+${today.lateMinutes} min)" else "") +
                                        (if (today.checkOutAt > 0L) " · Départ ${Formatters.time(today.checkOutAt)}" else ""),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            HorizontalDivider(color = ext.cardBorder)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Ce mois : ${b.presentDays} présent · ${b.lateDays} retard · ${b.absentDays} absent", style = MaterialTheme.typography.labelMedium)
                                Text("${mySales.size} vente(s)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = ext.successGreen)
                            }
                            if (mySales.isNotEmpty()) {
                                Text(
                                    "Chiffre d'affaires du mois : ${Formatters.fcfa(mySales.sumOf { it.totalAmount })}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(onClick = { onClockIn(u) }, shape = RoundedCornerShape(14.dp)) {
                                    Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Arrivée", fontWeight = FontWeight.SemiBold)
                                }
                                FilledTonalButton(onClick = { onClockOut(u) }, shape = RoundedCornerShape(14.dp)) {
                                    Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Départ", fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(onClick = { attendanceDialogFor = u }, shape = RoundedCornerShape(14.dp)) {
                                    Text("Pointage manuel", fontWeight = FontWeight.SemiBold)
                                }
                                OutlinedButton(onClick = { noteDialogFor = u }, shape = RoundedCornerShape(14.dp)) {
                                    Text("Note RH", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // ------------------------------------------------------------- PRÉSENCES
            1 -> {
                item {
                    Text(
                        "Arrivée à ${HrCalculator.WORK_START_HOUR}h00 (tolérance ${HrCalculator.LATE_TOLERANCE_MIN} min). Les absences non justifiées sont déduites de la paie.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (attendance.isEmpty()) {
                    item { EmptyStateCard("Aucun pointage", "Utilisez « Arrivée » ou « Pointage manuel » dans l'onglet Équipe.") }
                }
                items(attendance.take(120), key = { "hr_att_${it.id}" }) { row ->
                    PremiumSurfaceCard(modifier = Modifier.animateItem()) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(row.userName, fontWeight = FontWeight.Bold)
                                Text(
                                    row.dayKey +
                                        (if (row.checkInAt > 0L) " · ${Formatters.time(row.checkInAt)}" else "") +
                                        (if (row.checkOutAt > 0L) " → ${Formatters.time(row.checkOutAt)}" else "") +
                                        (if (row.lateMinutes > 0) " · +${row.lateMinutes} min" else ""),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (row.note.isNotBlank()) {
                                    Text(row.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    "Pointé par ${row.recordedByName.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                StatusBadge(HrCalculator.attendanceLabel(row.status).uppercase(), attendanceColor(row.status))
                                TextButton(onClick = { onDeleteAttendance(row) }) {
                                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            // ----------------------------------------------------------------- CONGÉS
            2 -> {
                item {
                    Button(onClick = { showLeaveDialog = true }, shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Rounded.EventAvailable, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Nouveau congé / permission", fontWeight = FontWeight.SemiBold)
                    }
                }
                if (leaves.isEmpty()) {
                    item { EmptyStateCard("Aucun congé enregistré", "Les demandes et congés accordés apparaîtront ici.") }
                }
                items(leaves, key = { "hr_leave_${it.id}" }) { l ->
                    PremiumSurfaceCard(modifier = Modifier.animateItem()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(l.userName, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${HrCalculator.leaveLabel(l.leaveType)} · ${l.daysCount} jour(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.violetPrimary
                                    )
                                }
                                StatusBadge(
                                    l.status.replace("_", " "),
                                    when (l.status) {
                                        "APPROUVE" -> ext.successGreen
                                        "REFUSE" -> MaterialTheme.colorScheme.error
                                        else -> ext.orangeAccent
                                    }
                                )
                            }
                            Text("${Formatters.date(l.startDate)} → ${Formatters.date(l.endDate)}", style = MaterialTheme.typography.bodySmall)
                            if (l.reason.isNotBlank()) Text("Motif : ${l.reason}", style = MaterialTheme.typography.bodySmall)
                            if (l.decidedByName.isNotBlank()) {
                                Text(
                                    "Décision de ${l.decidedByName} le ${Formatters.dateTime(l.decidedAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (l.status == "EN_ATTENTE") {
                                    Button(onClick = { onDecideLeave(l, true) }, shape = RoundedCornerShape(14.dp)) { Text("Approuver") }
                                    OutlinedButton(onClick = { onDecideLeave(l, false) }, shape = RoundedCornerShape(14.dp)) { Text("Refuser") }
                                }
                                TextButton(onClick = { onDeleteLeave(l) }) {
                                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            // -------------------------------------------------------------------- PAIE
            3 -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Période de paie", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HrCalculator.recentPeriods(12).forEach { p ->
                                FilterChip(
                                    selected = period == p,
                                    onClick = { period = p },
                                    shape = RoundedCornerShape(14.dp),
                                    label = { Text(HrCalculator.periodLabel(p), fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                    }
                }
                val periodSlips = payslips.filter { it.periodKey == period }
                val toPay = staff.filter { u -> periodSlips.none { it.userId == u.id } }
                    .sumOf { HrCalculator.compute(it, period, attendance, adjustments).netPay }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        KpiMetricCard(
                            title = "Reste à payer",
                            value = Formatters.fcfaCompact(toPay),
                            subtitle = HrCalculator.periodLabel(period),
                            icon = Icons.Rounded.AccountBalanceWallet,
                            accentColor = ext.orangeAccent,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            title = "Déjà versé",
                            value = Formatters.fcfaCompact(periodSlips.sumOf { it.netPay }),
                            subtitle = "${periodSlips.size} fiche(s)",
                            icon = Icons.Rounded.CheckCircle,
                            accentColor = ext.successGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                items(staff, key = { "hr_pay_${it.id}_$period" }) { u ->
                    val slip = periodSlips.find { it.userId == u.id }
                    val b = HrCalculator.compute(u, period, attendance, adjustments)
                    PremiumSurfaceCard(modifier = Modifier.animateItem()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(u.fullName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Text(u.positionTitle.ifBlank { u.roleCode }, style = MaterialTheme.typography.bodySmall, color = ext.violetPrimary)
                                }
                                if (slip != null) StatusBadge("PAYÉ", ext.successGreen) else StatusBadge("À PAYER", ext.orangeAccent)
                            }
                            HorizontalDivider(color = ext.cardBorder)
                            if (slip != null) {
                                PayLine("Salaire de base", slip.baseSalary, null)
                                if (slip.bonuses > 0.0) PayLine("+ Primes", slip.bonuses, ext.successGreen)
                                if (slip.absenceDeduction > 0.0) PayLine("− Absences (${slip.absentDays} j)", slip.absenceDeduction, MaterialTheme.colorScheme.error)
                                if (slip.advances > 0.0) PayLine("− Avances", slip.advances, MaterialTheme.colorScheme.error)
                                if (slip.deductions > 0.0) PayLine("− Retenues", slip.deductions, MaterialTheme.colorScheme.error)
                                PayLine("NET PAYÉ", slip.netPay, ext.violetPrimary, bold = true)
                                Text(
                                    "Payé par ${slip.paidByName} le ${Formatters.dateTime(slip.paidAt)} · ${slip.paymentMethod} · ${slip.payslipNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = {
                                        pendingSlip = slip
                                        pdfLauncher.launch("${slip.payslipNumber}.pdf")
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Fiche de paie PDF", fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                PayLine("Salaire de base", b.baseSalary, null)
                                if (b.bonuses > 0.0) PayLine("+ Primes", b.bonuses, ext.successGreen)
                                if (b.absenceDeduction > 0.0) PayLine("− Absences (${b.absentDays} j)", b.absenceDeduction, MaterialTheme.colorScheme.error)
                                if (b.advances > 0.0) PayLine("− Avances", b.advances, MaterialTheme.colorScheme.error)
                                if (b.deductions > 0.0) PayLine("− Retenues", b.deductions, MaterialTheme.colorScheme.error)
                                PayLine("NET À PAYER", b.netPay, ext.violetPrimary, bold = true)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(onClick = { adjustmentDialogFor = u }, shape = RoundedCornerShape(14.dp)) {
                                        Text("Avance / Prime / Retenue", fontWeight = FontWeight.SemiBold)
                                    }
                                    Button(onClick = { payDialogFor = u }, shape = RoundedCornerShape(14.dp)) {
                                        Text("Payer", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
                val periodAdj = adjustments.filter { it.periodKey == period }
                if (periodAdj.isNotEmpty()) {
                    item { SectionHeader(title = "Avances, primes & retenues", subtitle = HrCalculator.periodLabel(period)) }
                    items(periodAdj, key = { "hr_adj_${it.id}" }) { a ->
                        PremiumSurfaceCard(modifier = Modifier.animateItem()) {
                            Row(
                                Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${a.userName} · ${HrCalculator.adjustmentLabel(a.type)}", fontWeight = FontWeight.Bold)
                                    Text(
                                        "${a.reason.ifBlank { "Sans motif" }} · par ${a.createdByName.ifBlank { "—" }} · ${Formatters.date(a.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        (if (a.type == "PRIME") "+ " else "− ") + Formatters.fcfa(a.amount),
                                        fontWeight = FontWeight.Bold,
                                        color = if (a.type == "PRIME") ext.successGreen else MaterialTheme.colorScheme.error
                                    )
                                    if (a.settled) {
                                        StatusBadge("RÉGLÉ", ext.successGreen)
                                    } else {
                                        TextButton(onClick = { onDeleteAdjustment(a) }) {
                                            Text("Annuler", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ---------------------------------------------------------------- NOTES RH
            else -> {
                if (notes.isEmpty()) {
                    item { EmptyStateCard("Aucune note RH", "Ajoutez évaluations, avertissements ou félicitations depuis l'onglet Équipe.") }
                }
                items(notes, key = { "hr_note_${it.id}" }) { n ->
                    PremiumSurfaceCard(modifier = Modifier.animateItem()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(n.userName, fontWeight = FontWeight.Bold)
                                StatusBadge(
                                    n.category,
                                    when (n.category) {
                                        "AVERTISSEMENT" -> MaterialTheme.colorScheme.error
                                        "FELICITATION" -> ext.successGreen
                                        "EVALUATION" -> ext.violetPrimary
                                        else -> ext.midnightSecondary
                                    }
                                )
                            }
                            if (n.rating > 0) Text("Note : ${"★".repeat(n.rating)}${"☆".repeat(5 - n.rating)}", color = ext.goldOnSoft)
                            Text(n.content, style = MaterialTheme.typography.bodyMedium)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Par ${n.authorName.ifBlank { "—" }} · ${Formatters.dateTime(n.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { onDeleteNote(n) }) {
                                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ DIALOGUES
    attendanceDialogFor?.let { target ->
        AttendanceDialog(
            users = staff,
            initial = target,
            onDismiss = { attendanceDialogFor = null },
            onConfirm = { u, day, status, late, note ->
                onRecordAttendance(u, day, status, late, note)
                attendanceDialogFor = null
            }
        )
    }
    if (showLeaveDialog) {
        LeaveDialog(
            users = staff,
            onDismiss = { showLeaveDialog = false },
            onConfirm = { u, type, start, end, reason, approve ->
                onAddLeave(u, type, start, end, reason, approve)
                showLeaveDialog = false
            }
        )
    }
    adjustmentDialogFor?.let { target ->
        AdjustmentDialog(
            users = staff,
            initial = target,
            period = period,
            onDismiss = { adjustmentDialogFor = null },
            onConfirm = { u, type, amount, reason ->
                onAddAdjustment(u, type, amount, reason, period)
                adjustmentDialogFor = null
            }
        )
    }
    payDialogFor?.let { target ->
        val b = HrCalculator.compute(target, period, attendance, adjustments)
        var method by remember(target.id) { mutableStateOf(PAY_METHODS.first()) }
        AlertDialog(
            onDismissRequest = { payDialogFor = null },
            title = { Text("Payer ${target.fullName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Période : ${HrCalculator.periodLabel(period)}")
                    Text(
                        "Net à payer : ${Formatters.fcfa(b.netPay)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ext.violetPrimary
                    )
                    Text("Une dépense « Salaires » sera enregistrée et la fiche de paie générée.", style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PAY_METHODS.forEach { m ->
                            FilterChip(
                                selected = method == m,
                                onClick = { method = m },
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(m) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPaySalary(target, period, method) { slip ->
                            pendingSlip = slip
                        }
                        payDialogFor = null
                    },
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Confirmer le paiement", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { payDialogFor = null }) { Text("Annuler") } }
        )
    }
    noteDialogFor?.let { target ->
        HrNoteDialog(
            users = staff,
            initial = target,
            onDismiss = { noteDialogFor = null },
            onConfirm = { u, category, content, rating ->
                onAddNote(u, category, content, rating)
                noteDialogFor = null
            }
        )
    }
}

@Composable
private fun PayLine(label: String, amount: Double, color: Color?, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal)
        )
        Text(
            Formatters.fcfa(amount),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold),
            color = color ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun AttendanceDialog(
    users: List<UserEntity>,
    initial: UserEntity,
    onDismiss: () -> Unit,
    onConfirm: (UserEntity, String, String, Int, String) -> Unit
) {
    var selected by remember { mutableStateOf(initial) }
    var dayText by remember { mutableStateOf(todayFr()) }
    var status by remember { mutableStateOf("PRESENT") }
    var lateText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val parsed = parseFrDate(dayText)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pointage manuel") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                UserPicker(users, selected.id) { selected = it }
                OutlinedTextField(
                    value = dayText,
                    onValueChange = { dayText = it },
                    label = { Text("Date (jj/mm/aaaa)") },
                    isError = parsed == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HrCalculator.ATTENDANCE_STATUSES.forEach { s ->
                        FilterChip(
                            selected = status == s,
                            onClick = { status = s },
                            shape = RoundedCornerShape(14.dp),
                            label = { Text(HrCalculator.attendanceLabel(s)) }
                        )
                    }
                }
                if (status == "RETARD") {
                    OutlinedTextField(
                        value = lateText,
                        onValueChange = { lateText = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("Minutes de retard") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (facultatif)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = parsed != null,
                onClick = {
                    onConfirm(selected, HrCalculator.dayKey(parsed ?: System.currentTimeMillis()), status, lateText.toIntOrNull() ?: 0, note)
                },
                shape = RoundedCornerShape(14.dp)
            ) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun LeaveDialog(
    users: List<UserEntity>,
    onDismiss: () -> Unit,
    onConfirm: (UserEntity, String, Long, Long, String, Boolean) -> Unit
) {
    var selected by remember { mutableStateOf(users.firstOrNull()) }
    var type by remember { mutableStateOf("ANNUEL") }
    var startText by remember { mutableStateOf(todayFr()) }
    var endText by remember { mutableStateOf(todayFr()) }
    var reason by remember { mutableStateOf("") }
    var approveNow by remember { mutableStateOf(true) }
    val start = parseFrDate(startText)
    val end = parseFrDate(endText)
    val valid = selected != null && start != null && end != null && end >= start
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouveau congé / permission") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                UserPicker(users, selected?.id) { selected = it }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HrCalculator.LEAVE_TYPES.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            shape = RoundedCornerShape(14.dp),
                            label = { Text(HrCalculator.leaveLabel(t)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = startText, onValueChange = { startText = it },
                    label = { Text("Début (jj/mm/aaaa)") }, isError = start == null,
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = endText, onValueChange = { endText = it },
                    label = { Text("Fin (jj/mm/aaaa)") }, isError = end == null || (start != null && end < start),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason, onValueChange = { reason = it },
                    label = { Text("Motif") }, modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = approveNow, onCheckedChange = { approveNow = it })
                    Text("Approuver immédiatement")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = {
                    val u = selected
                    if (u != null && start != null && end != null) onConfirm(u, type, start, end, reason, approveNow)
                },
                shape = RoundedCornerShape(14.dp)
            ) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun AdjustmentDialog(
    users: List<UserEntity>,
    initial: UserEntity,
    period: String,
    onDismiss: () -> Unit,
    onConfirm: (UserEntity, String, Double, String) -> Unit
) {
    var selected by remember { mutableStateOf(initial) }
    var type by remember { mutableStateOf("AVANCE") }
    var amountText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    val amount = amountText.toDoubleOrNull() ?: 0.0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paie · ${HrCalculator.periodLabel(period)}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                UserPicker(users, selected.id) { selected = it }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("AVANCE", "PRIME", "RETENUE").forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            shape = RoundedCornerShape(14.dp),
                            label = { Text(HrCalculator.adjustmentLabel(t).substringBefore(" ")) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' }.take(10) },
                    label = { Text("Montant (FCFA)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason, onValueChange = { reason = it },
                    label = { Text("Motif") }, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = amount > 0.0,
                onClick = { onConfirm(selected, type, amount, reason) },
                shape = RoundedCornerShape(14.dp)
            ) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun HrNoteDialog(
    users: List<UserEntity>,
    initial: UserEntity,
    onDismiss: () -> Unit,
    onConfirm: (UserEntity, String, String, Int) -> Unit
) {
    var selected by remember { mutableStateOf(initial) }
    var category by remember { mutableStateOf("EVALUATION") }
    var content by remember { mutableStateOf("") }
    var rating by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Note RH") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                UserPicker(users, selected.id) { selected = it }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("EVALUATION", "AVERTISSEMENT", "FELICITATION", "INFO").forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, shape = RoundedCornerShape(14.dp), label = { Text(c) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Note : ")
                    (1..5).forEach { i ->
                        IconButton(onClick = { rating = if (rating == i) 0 else i }) {
                            Icon(
                                if (i <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "$i étoile(s)",
                                tint = LocalSmartStoreColors.current.goldPremium
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = content, onValueChange = { content = it },
                    label = { Text("Commentaire") }, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = content.isNotBlank(),
                onClick = { onConfirm(selected, category, content, rating) },
                shape = RoundedCornerShape(14.dp)
            ) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}
