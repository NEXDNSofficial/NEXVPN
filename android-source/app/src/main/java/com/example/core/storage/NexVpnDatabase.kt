package com.example.core.storage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.core.model.PlanTier
import com.example.core.model.ServerNode
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "connection_history")
data class ConnectionRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val serverId: String,
  val serverLabel: String,
  val protocol: String,
  val planTierName: String,
  val startedAtEpochMs: Long,
  val endedAtEpochMs: Long,
  val durationSeconds: Long,
  val downloadedBytes: Long,
  val uploadedBytes: Long,
  val statusSummary: String,
)

@Entity(tableName = "cached_servers")
data class CachedServerEntity(
  @PrimaryKey val id: String,
  val label: String,
  val endpointHost: String,
  val endpointPort: Int,
  val protocol: String,
  val minPlanTier: String,
  val isEnabled: Boolean,
  val isHealthy: Boolean,
  val latencyMs: Int,
  val loadPercent: Int,
  val capacity: Int,
  val successRate: Double,
  val lastHealthCheckIso: String?,
  val feedVersion: Long,
  @ColumnInfo(defaultValue = "''") val rawConfig: String = "",
) {
  fun toDomain(): ServerNode? {
    val tier = runCatching { PlanTier.valueOf(minPlanTier) }.getOrNull() ?: return null
    val node =
      ServerNode(
        id = id,
        label = label,
        endpointHost = endpointHost,
        endpointPort = endpointPort,
        protocol = protocol,
        minPlanTier = tier,
        isEnabled = isEnabled,
        isHealthy = isHealthy,
        latencyMs = latencyMs,
        loadPercent = loadPercent,
        capacity = capacity,
        successRate = successRate,
        lastHealthCheckIso = lastHealthCheckIso,
        feedVersion = feedVersion,
        rawConfig = rawConfig,
      )
    return if (node.isValidRecord()) node else null
  }
}

data class AggregateTrafficStats(
  val totalDownloadedBytes: Long,
  val totalUploadedBytes: Long,
  val totalDurationSeconds: Long,
  val sessionCount: Int,
)

@Dao
interface ConnectionHistoryDao {
  @Query("SELECT * FROM connection_history ORDER BY startedAtEpochMs DESC")
  fun observeHistory(): Flow<List<ConnectionRecordEntity>>

  @Query(
    """
    SELECT 
      COALESCE(SUM(downloadedBytes), 0) AS totalDownloadedBytes,
      COALESCE(SUM(uploadedBytes), 0) AS totalUploadedBytes,
      COALESCE(SUM(durationSeconds), 0) AS totalDurationSeconds,
      COUNT(*) AS sessionCount
    FROM connection_history
    """
  )
  fun observeAggregateStats(): Flow<AggregateTrafficStats>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRecord(record: ConnectionRecordEntity)

  @Query("DELETE FROM connection_history")
  suspend fun clearAll()
}

@Dao
interface CachedServerDao {
  @Query("SELECT * FROM cached_servers")
  fun observeCachedServers(): Flow<List<CachedServerEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertServers(servers: List<CachedServerEntity>)

  @Query("DELETE FROM cached_servers")
  suspend fun clearServers()
}

@Database(
  entities = [ConnectionRecordEntity::class, CachedServerEntity::class],
  version = 2,
  exportSchema = false,
)
abstract class NexVpnDatabase : RoomDatabase() {
  abstract fun connectionHistoryDao(): ConnectionHistoryDao

  abstract fun cachedServerDao(): CachedServerDao

  companion object {
    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE cached_servers ADD COLUMN rawConfig TEXT NOT NULL DEFAULT ''")
      }
    }

    @Volatile private var instance: NexVpnDatabase? = null

    fun getInstance(context: Context): NexVpnDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                NexVpnDatabase::class.java,
                "nexvpn_local.db",
              )
              .addMigrations(MIGRATION_1_2)
              .build()
              .also { instance = it }
        }
    }
  }
}
