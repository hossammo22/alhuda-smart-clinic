package com.alhuda.smartclinic.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.alhuda.smartclinic.security.Crypto
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Entity(tableName = "cases")
data class CaseEntity(
    @PrimaryKey val fileNo: String,
    val fileNum: Long,
    val name: String,
    val phone: String?,
    val classification: String?,
    val lastAttendanceFile: String?,
    val lastDoctorFile: String?,
    val visitsCountFile: Int?,
    val paymentsCountFile: Int?,
    val previous: Double,
    val paid: Double,
    val remaining: Double,
    val excludedFromTotals: Boolean,
    val firstDoctor: String?,
    val responsibleDoctor: String?,
    val openDate: String?,
    val followStatus: String?,
)

@Entity(tableName = "visits")
data class VisitEntity(
    @PrimaryKey val key: String,
    val fileNo: String,
    val bookingNo: String?,
    val date: String?,
    val status: String?,
    val doctor: String?,
    val specialty: String?,
    val service: String?,
    val time: String?,
    val caseName: String?,
)

@Entity(tableName = "payments")
data class PaymentEntity(
    @PrimaryKey val key: String,
    val fileNo: String,
    val date: String?,
    val amount: Double,
    val receiptNo: String?,
    val doctor: String?,
    val service: String?,
    val method: String?,
    val classification: String?,
    val notes: String?,
    val caseName: String?,
)

@Entity(tableName = "doctors")
data class DoctorEntity(
    @PrimaryKey val name: String,
    val category: String?,
    val rawJson: String?,
)

@Entity(tableName = "services")
data class ServiceEntity(
    @PrimaryKey val key: String,
    val code: String?,
    val name: String,
    val department: String?,
    val specialty: String?,
    val price: Double?,
    val rawJson: String?,
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val fileNo: String,
    val text: String,
    val localStatus: String?,
    val updatedAt: Long,
)

@Entity(tableName = "import_log")
data class ImportLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val fileName: String,
    val mode: String,
    val ok: Boolean,
    val summary: String,
)

@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val k: String,
    val v: String?,
)

@Dao
interface ClinicDao {
    @Query("SELECT * FROM cases") suspend fun cases(): List<CaseEntity>
    @Query("SELECT * FROM visits") suspend fun visits(): List<VisitEntity>
    @Query("SELECT * FROM payments") suspend fun payments(): List<PaymentEntity>
    @Query("SELECT * FROM doctors") suspend fun doctors(): List<DoctorEntity>
    @Query("SELECT * FROM services") suspend fun services(): List<ServiceEntity>
    @Query("SELECT * FROM notes") suspend fun notes(): List<NoteEntity>
    @Query("SELECT * FROM import_log ORDER BY at DESC LIMIT 100") suspend fun logs(): List<ImportLogEntity>
    @Query("SELECT * FROM meta") suspend fun meta(): List<MetaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCases(l: List<CaseEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertVisits(l: List<VisitEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertPayments(l: List<PaymentEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertDoctors(l: List<DoctorEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertServices(l: List<ServiceEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertNotes(l: List<NoteEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertMeta(l: List<MetaEntity>)
    @Insert suspend fun insertLog(l: ImportLogEntity)

    @Query("DELETE FROM notes WHERE fileNo = :fileNo") suspend fun deleteNote(fileNo: String)
    @Query("DELETE FROM cases") suspend fun clearCases()
    @Query("DELETE FROM visits") suspend fun clearVisits()
    @Query("DELETE FROM payments") suspend fun clearPayments()
    @Query("DELETE FROM doctors") suspend fun clearDoctors()
    @Query("DELETE FROM services") suspend fun clearServices()
    @Query("DELETE FROM notes") suspend fun clearNotes()
    @Query("DELETE FROM meta") suspend fun clearMeta()
    @Query("DELETE FROM import_log") suspend fun clearLogs()
}

@Database(
    entities = [CaseEntity::class, VisitEntity::class, PaymentEntity::class, DoctorEntity::class,
        ServiceEntity::class, NoteEntity::class, ImportLogEntity::class, MetaEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class ClinicDatabase : RoomDatabase() {
    abstract fun dao(): ClinicDao

    companion object {
        fun open(ctx: Context): ClinicDatabase {
            System.loadLibrary("sqlcipher")
            val pass = Crypto.dbPassphrase(ctx)
            val factory = SupportOpenHelperFactory(pass.copyOf())
            return Room.databaseBuilder(ctx, ClinicDatabase::class.java, "alhuda_clinic.db")
                .openHelperFactory(factory)
                .build()
        }
    }
}
