package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserEntity::class,
        RoleEntity::class,
        PermissionEntity::class,
        UserPermissionEntity::class,
        CategoryEntity::class,
        SupplierEntity::class,
        ProductEntity::class,
        CustomerEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        PaymentEntity::class,
        OnlinePaymentEntity::class,
        OnlinePaymentConfigEntity::class,
        CashRegisterEntity::class,
        CashMovementEntity::class,
        PurchaseEntity::class,
        PurchaseItemEntity::class,
        StockMovementEntity::class,
        InventoryEntity::class,
        InventoryItemEntity::class,
        ExpenseEntity::class,
        ReportRecordEntity::class,
        AuditLogEntity::class,
        StoreSettingsEntity::class,
        AlertNotificationEntity::class,
        BackupRecordEntity::class,
        InvoiceEntity::class,
        DocumentFileEntity::class,
        AttendanceEntity::class,
        LeaveRequestEntity::class,
        PayAdjustmentEntity::class,
        PayslipEntity::class,
        HrNoteEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun catalogDao(): CatalogDao
    abstract fun salesDao(): SalesDao
    abstract fun onlinePaymentDao(): OnlinePaymentDao
    abstract fun cashDao(): CashDao
    abstract fun operationsDao(): OperationsDao
    abstract fun adminDao(): AdminDao
    abstract fun hrDao(): HrDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE online_payments ADD COLUMN configId INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `online_payment_configs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `category` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `apiKey` TEXT NOT NULL,
                        `secretOrToken` TEXT NOT NULL,
                        `siteOrMerchantId` TEXT NOT NULL,
                        `receiverPhone` TEXT NOT NULL,
                        `accountHolderName` TEXT NOT NULL,
                        `ussdPattern` TEXT NOT NULL,
                        `paymentBaseUrl` TEXT NOT NULL,
                        `callbackUrl` TEXT NOT NULL,
                        `verifyEndpointUrl` TEXT NOT NULL,
                        `instructions` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_attendance` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `userId` INTEGER NOT NULL,
                        `userName` TEXT NOT NULL,
                        `dayKey` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `checkInAt` INTEGER NOT NULL,
                        `checkOutAt` INTEGER NOT NULL,
                        `lateMinutes` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `recordedByName` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_leaves` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `userId` INTEGER NOT NULL,
                        `userName` TEXT NOT NULL,
                        `leaveType` TEXT NOT NULL,
                        `startDate` INTEGER NOT NULL,
                        `endDate` INTEGER NOT NULL,
                        `daysCount` INTEGER NOT NULL,
                        `reason` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `decidedByName` TEXT NOT NULL,
                        `decidedAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_adjustments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `userId` INTEGER NOT NULL,
                        `userName` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `reason` TEXT NOT NULL,
                        `periodKey` TEXT NOT NULL,
                        `settled` INTEGER NOT NULL,
                        `createdByName` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_payslips` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `payslipNumber` TEXT NOT NULL,
                        `userId` INTEGER NOT NULL,
                        `userName` TEXT NOT NULL,
                        `positionTitle` TEXT NOT NULL,
                        `periodKey` TEXT NOT NULL,
                        `baseSalary` REAL NOT NULL,
                        `bonuses` REAL NOT NULL,
                        `advances` REAL NOT NULL,
                        `deductions` REAL NOT NULL,
                        `absentDays` INTEGER NOT NULL,
                        `absenceDeduction` REAL NOT NULL,
                        `netPay` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `paidByName` TEXT NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `paidAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `userId` INTEGER NOT NULL,
                        `userName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `rating` INTEGER NOT NULL,
                        `authorName` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "smart_store_pro.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
