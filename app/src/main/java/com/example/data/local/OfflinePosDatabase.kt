package com.example.data.local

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_products")
data class CachedProductEntity(
    @PrimaryKey val productId: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val sku: String,
    val barcode: String,
    val sellingPrice: Double,
    val taxPercent: Double,
    val availableStock: Long,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_pos_sales")
data class OfflinePosSaleEntity(
    @PrimaryKey val clientTransactionId: String,
    val businessId: String,
    val branchId: String,
    val branchName: String,
    val ownerUid: String,
    val cashierUid: String,
    val invoiceNumber: String,
    val customerName: String,
    val customerMobile: String,
    val itemsJson: String,
    val subtotal: Double,
    val discountAmount: Double,
    val taxAmount: Double,
    val totalAmount: Double,
    val paymentMethod: String,
    val syncStatus: String = "PENDING_SYNC",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface OfflinePosDao {
    @Query("SELECT * FROM cached_products WHERE branchId = :branchId ORDER BY name ASC")
    fun observeCachedProducts(branchId: String): Flow<List<CachedProductEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(items: List<CachedProductEntity>)

    @Query("SELECT * FROM offline_pos_sales WHERE businessId = :businessId ORDER BY createdAtMillis DESC")
    fun observePendingSales(businessId: String): Flow<List<OfflinePosSaleEntity>>

    @Query("SELECT * FROM offline_pos_sales WHERE syncStatus = 'PENDING_SYNC'")
    suspend fun getAllPendingSales(): List<OfflinePosSaleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOfflineSale(sale: OfflinePosSaleEntity)

    @Query("UPDATE offline_pos_sales SET syncStatus = 'SYNCED' WHERE clientTransactionId = :txId")
    suspend fun markSaleSynced(txId: String)

    @Query("DELETE FROM offline_pos_sales WHERE syncStatus = 'SYNCED'")
    suspend fun purgeSynced()
}

@Database(
    entities = [CachedProductEntity::class, OfflinePosSaleEntity::class],
    version = 1,
    exportSchema = false
)
abstract class OfflinePosDatabase : RoomDatabase() {
    abstract fun offlinePosDao(): OfflinePosDao

    companion object {
        @Volatile
        private var INSTANCE: OfflinePosDatabase? = null

        fun getInstance(context: Context): OfflinePosDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OfflinePosDatabase::class.java,
                    "oneshop_offline_pos.db"
                ).build().also { INSTANCE = it }
            }
    }
}
