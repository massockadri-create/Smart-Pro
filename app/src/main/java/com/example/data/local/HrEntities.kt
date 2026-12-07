package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Pointage journalier d'un employé (un enregistrement par employé et par jour). */
@Entity(tableName = "hr_attendance")
data class AttendanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val userName: String,
    /** Jour au format yyyy-MM-dd */
    val dayKey: String,
    val status: String = "PRESENT", // PRESENT, RETARD, ABSENT, ABSENT_JUSTIFIE, CONGE, MISSION
    val checkInAt: Long = 0L,
    val checkOutAt: Long = 0L,
    val lateMinutes: Int = 0,
    val note: String = "",
    val recordedByName: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/** Demande de congé / permission / absence prévue. */
@Entity(tableName = "hr_leaves")
data class LeaveRequestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val userName: String,
    val leaveType: String = "ANNUEL", // ANNUEL, MALADIE, PERMISSION, MATERNITE, SANS_SOLDE
    val startDate: Long,
    val endDate: Long,
    val daysCount: Int = 1,
    val reason: String = "",
    val status: String = "EN_ATTENTE", // EN_ATTENTE, APPROUVE, REFUSE
    val decidedByName: String = "",
    val decidedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

/** Avance sur salaire, prime, retenue ou sanction financière appliquée à la paie d'un mois. */
@Entity(tableName = "hr_adjustments")
data class PayAdjustmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val userName: String,
    val type: String, // AVANCE, PRIME, RETENUE
    val amount: Double,
    val reason: String = "",
    /** Mois concerné au format yyyy-MM */
    val periodKey: String,
    val settled: Boolean = false,
    val createdByName: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/** Fiche de paie mensuelle (instantané des calculs au moment de la génération). */
@Entity(tableName = "hr_payslips")
data class PayslipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val payslipNumber: String,
    val userId: Long,
    val userName: String,
    val positionTitle: String = "",
    val periodKey: String, // yyyy-MM
    val baseSalary: Double,
    val bonuses: Double = 0.0,
    val advances: Double = 0.0,
    val deductions: Double = 0.0,
    val absentDays: Int = 0,
    val absenceDeduction: Double = 0.0,
    val netPay: Double,
    val status: String = "PAYE", // PAYE
    val paidByName: String = "",
    val paymentMethod: String = "Espèces",
    val paidAt: Long = System.currentTimeMillis()
)

/** Note interne RH (évaluation, avertissement, félicitations) sur un employé. */
@Entity(tableName = "hr_notes")
data class HrNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val userName: String,
    val category: String = "EVALUATION", // EVALUATION, AVERTISSEMENT, FELICITATION, INFO
    val content: String,
    val rating: Int = 0, // 0 = sans note, 1..5
    val authorName: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface HrDao {
    // --- Pointage ---
    @Query("SELECT * FROM hr_attendance ORDER BY dayKey DESC, id DESC")
    fun observeAttendance(): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM hr_attendance WHERE userId = :userId AND dayKey = :dayKey LIMIT 1")
    suspend fun getAttendance(userId: Long, dayKey: String): AttendanceEntity?

    @Query("SELECT * FROM hr_attendance WHERE userId = :userId AND dayKey LIKE :likePattern")
    suspend fun getAttendanceForMonth(userId: Long, likePattern: String): List<AttendanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttendance(row: AttendanceEntity): Long

    @Query("DELETE FROM hr_attendance WHERE id = :id")
    suspend fun deleteAttendance(id: Long)

    // --- Congés ---
    @Query("SELECT * FROM hr_leaves ORDER BY createdAt DESC")
    fun observeLeaves(): Flow<List<LeaveRequestEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLeave(row: LeaveRequestEntity): Long

    @Update
    suspend fun updateLeave(row: LeaveRequestEntity)

    @Query("DELETE FROM hr_leaves WHERE id = :id")
    suspend fun deleteLeave(id: Long)

    // --- Avances / primes / retenues ---
    @Query("SELECT * FROM hr_adjustments ORDER BY createdAt DESC")
    fun observeAdjustments(): Flow<List<PayAdjustmentEntity>>

    @Query("SELECT * FROM hr_adjustments WHERE userId = :userId AND periodKey = :periodKey")
    suspend fun getAdjustmentsFor(userId: Long, periodKey: String): List<PayAdjustmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdjustment(row: PayAdjustmentEntity): Long

    @Query("UPDATE hr_adjustments SET settled = 1 WHERE userId = :userId AND periodKey = :periodKey")
    suspend fun settleAdjustments(userId: Long, periodKey: String)

    @Query("DELETE FROM hr_adjustments WHERE id = :id AND settled = 0")
    suspend fun deleteAdjustment(id: Long)

    // --- Paie ---
    @Query("SELECT * FROM hr_payslips ORDER BY paidAt DESC")
    fun observePayslips(): Flow<List<PayslipEntity>>

    @Query("SELECT * FROM hr_payslips WHERE userId = :userId AND periodKey = :periodKey LIMIT 1")
    suspend fun getPayslip(userId: Long, periodKey: String): PayslipEntity?

    @Query("SELECT COUNT(*) FROM hr_payslips")
    suspend fun countPayslips(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayslip(row: PayslipEntity): Long

    // --- Notes RH ---
    @Query("SELECT * FROM hr_notes ORDER BY createdAt DESC")
    fun observeNotes(): Flow<List<HrNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(row: HrNoteEntity): Long

    @Query("DELETE FROM hr_notes WHERE id = :id")
    suspend fun deleteNote(id: Long)

    // --- Réinitialisations ---
    @Query("DELETE FROM hr_attendance")
    suspend fun deleteAllAttendance()

    @Query("DELETE FROM hr_leaves")
    suspend fun deleteAllLeaves()

    @Query("DELETE FROM hr_adjustments")
    suspend fun deleteAllAdjustments()

    @Query("DELETE FROM hr_payslips")
    suspend fun deleteAllPayslips()

    @Query("DELETE FROM hr_notes")
    suspend fun deleteAllNotes()
}
