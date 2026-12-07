package com.example.util

import com.example.data.local.AttendanceEntity
import com.example.data.local.PayAdjustmentEntity
import com.example.data.local.UserEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Résultat du calcul de paie d'un employé pour un mois donné. */
data class PayrollBreakdown(
    val baseSalary: Double,
    val bonuses: Double,
    val advances: Double,
    val deductions: Double,
    val absentDays: Int,
    val lateDays: Int,
    val presentDays: Int,
    val leaveDays: Int,
    val absenceDeduction: Double,
    val netPay: Double
)

object HrCalculator {
    /** Nombre de jours ouvrables retenus pour calculer le tarif journalier (salaire / 26). */
    const val WORKING_DAYS_PER_MONTH = 26

    /** Heure officielle d'arrivée et tolérance (minutes) pour le pointage automatique. */
    const val WORK_START_HOUR = 8
    const val LATE_TOLERANCE_MIN = 10

    val ATTENDANCE_STATUSES = listOf("PRESENT", "RETARD", "ABSENT", "ABSENT_JUSTIFIE", "CONGE", "MISSION")
    val LEAVE_TYPES = listOf("ANNUEL", "MALADIE", "PERMISSION", "MATERNITE", "SANS_SOLDE")

    fun attendanceLabel(status: String): String = when (status) {
        "PRESENT" -> "Présent"
        "RETARD" -> "En retard"
        "ABSENT" -> "Absent"
        "ABSENT_JUSTIFIE" -> "Absence justifiée"
        "CONGE" -> "En congé"
        "MISSION" -> "En mission"
        else -> status
    }

    fun leaveLabel(type: String): String = when (type) {
        "ANNUEL" -> "Congé annuel"
        "MALADIE" -> "Congé maladie"
        "PERMISSION" -> "Permission"
        "MATERNITE" -> "Congé maternité/paternité"
        "SANS_SOLDE" -> "Congé sans solde"
        else -> type
    }

    fun adjustmentLabel(type: String): String = when (type) {
        "AVANCE" -> "Avance sur salaire"
        "PRIME" -> "Prime"
        "RETENUE" -> "Retenue / sanction"
        else -> type
    }

    fun dayKey(epochMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.FRANCE).format(Date(epochMs))

    fun periodKey(epochMs: Long): String =
        SimpleDateFormat("yyyy-MM", Locale.FRANCE).format(Date(epochMs))

    fun periodLabel(periodKey: String): String {
        val parts = periodKey.split("-")
        if (parts.size != 2) return periodKey
        val months = listOf(
            "Janvier", "Février", "Mars", "Avril", "Mai", "Juin",
            "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"
        )
        val m = (parts[1].toIntOrNull() ?: return periodKey) - 1
        return "${months.getOrElse(m) { parts[1] }} ${parts[0]}"
    }

    /** Liste des N derniers mois (le plus récent d'abord), au format yyyy-MM. */
    fun recentPeriods(count: Int = 12, now: Long = System.currentTimeMillis()): List<String> {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return (0 until count).map {
            val k = periodKey(cal.timeInMillis)
            cal.add(Calendar.MONTH, -1)
            k
        }
    }

    /** Minutes de retard par rapport à 08:00 (après tolérance), 0 si à l'heure. */
    fun lateMinutesFor(checkInAt: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = checkInAt
        val minutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val limit = WORK_START_HOUR * 60 + LATE_TOLERANCE_MIN
        return if (minutes > limit) minutes - WORK_START_HOUR * 60 else 0
    }

    /** Jours calendaires (hors dimanches) entre deux dates incluses, au format yyyy-MM-dd. */
    fun workingDayKeys(startMs: Long, endMs: Long): List<String> {
        if (endMs < startMs) return emptyList()
        val cal = Calendar.getInstance()
        cal.timeInMillis = startMs
        val out = mutableListOf<String>()
        var guard = 0
        while (cal.timeInMillis <= endMs + 86_399_000L && guard < 400) {
            if (cal.get(Calendar.DAY_OF_WEEK) != Calendar.SUNDAY) out += dayKey(cal.timeInMillis)
            cal.add(Calendar.DAY_OF_MONTH, 1)
            guard++
        }
        return out
    }

    fun compute(
        user: UserEntity,
        periodKey: String,
        attendance: List<AttendanceEntity>,
        adjustments: List<PayAdjustmentEntity>
    ): PayrollBreakdown {
        val monthAtt = attendance.filter { it.userId == user.id && it.dayKey.startsWith(periodKey) }
        val monthAdj = adjustments.filter { it.userId == user.id && it.periodKey == periodKey }
        val absent = monthAtt.count { it.status == "ABSENT" }
        val late = monthAtt.count { it.status == "RETARD" }
        val present = monthAtt.count { it.status == "PRESENT" || it.status == "RETARD" || it.status == "MISSION" }
        val leave = monthAtt.count { it.status == "CONGE" || it.status == "ABSENT_JUSTIFIE" }
        val base = user.salaryFcfa.coerceAtLeast(0.0)
        val daily = base / WORKING_DAYS_PER_MONTH
        val absenceDeduction = Math.round(daily * absent).toDouble().coerceAtMost(base)
        val bonuses = monthAdj.filter { it.type == "PRIME" }.sumOf { it.amount }
        val advances = monthAdj.filter { it.type == "AVANCE" }.sumOf { it.amount }
        val deductions = monthAdj.filter { it.type == "RETENUE" }.sumOf { it.amount }
        val net = (base + bonuses - advances - deductions - absenceDeduction).coerceAtLeast(0.0)
        return PayrollBreakdown(
            baseSalary = base,
            bonuses = bonuses,
            advances = advances,
            deductions = deductions,
            absentDays = absent,
            lateDays = late,
            presentDays = present,
            leaveDays = leave,
            absenceDeduction = absenceDeduction,
            netPay = net
        )
    }
}
