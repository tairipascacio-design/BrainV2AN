package com.example.core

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

@Entity(tableName = "history")
data class HistoricalBarEntity(
    @PrimaryKey val id: String, // coin_interval_timestamp
    val coin: String,
    val interval: String,
    val timestamp: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val trades: Int
)

@Entity(tableName = "funding_history")
data class FundingBarEntity(
    @PrimaryKey val id: String, // coin_timestamp
    val coin: String,
    val timestamp: Long,
    val fundingRate: Double,
    val premium: Double
)

@Entity(tableName = "live_vectors")
data class LiveVectorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val coin: String,
    val timestamp: Long,
    val midPrice: Double,
    val bestBid: Double,
    val bestAsk: Double,
    val l2Imbalance: Double,
    val spreadBps: Double,
    val atr: Double,
    val atrPct: Double,
    val rsi14: Double,
    val directionalStrength: Double,
    val cvd: Double,
    val fundingRate: Double,
    val openInterest: Double,
    val recentVolume: Double,
    val regime: String
)

@Entity(tableName = "real_trades")
data class RealTradeEntity(
    @PrimaryKey val id: String,
    val coin: String,
    val side: String,
    val price: Double,
    val size: Double,
    val closedPnl: Double,
    val fee: Double,
    val timestamp: Long,
    val source: String,
    val strategyId: String,
    val matchedRegime: String,
    val matchedSpreadBps: Double,
    val matchedRsi: Double,
    val matchedL2Imbalance: Double
)

@Entity(tableName = "strategies")
data class StrategyEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val description: String,
    val idealRegimesCsv: String,
    val minRsi: Double,
    val maxRsi: Double,
    val minImbalance: Double,
    val maxSpreadBps: Double,
    val baseRiskFraction: Double,
    val maxScaleIns: Int,
    val gridRangeAtrMult: Double,
    val stopAtrMult: Double,
    val takeProfitAtrMult: Double,
    val priorWeight: Double,
    val rulesText: String
)

@Entity(tableName = "news_impact")
data class NewsImpactEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val coin: String,
    val timestamp: Long,
    val summary: String,
    val measured: Boolean,
    val basePrice: Double,
    val impact5mPct: Double,
    val impact1hPct: Double,
    val impact24hPct: Double,
    val volatilitySpikeRatio: Double
)

@Entity(tableName = "trading_corpus")
data class TradingCorpusEntity(
    @PrimaryKey val id: String,
    val domain: String,
    val title: String,
    val content: String,
    val polarity: String,
    val createdAt: Long,
    val source: String
)

@Entity(tableName = "brain_artifacts")
data class BrainArtifactEntity(
    @PrimaryKey val version: String,
    val watermark: String,
    val createdAt: Long,
    val atrChaosPercentile: Double,
    val realTradesUsed: Int,
    val calibratedFromEmpiricalFills: Boolean,
    val auditPassed: Boolean,
    val profitFactor: Double,
    val maxDrawdownPct: Double,
    val winRate: Double,
    val jsonPayload: String
)

@Dao
interface HistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<HistoricalBarEntity>)

    @Query("SELECT * FROM history WHERE coin = :coin ORDER BY timestamp ASC")
    suspend fun getBarsForCoin(coin: String): List<HistoricalBarEntity>

    @Query("SELECT * FROM history ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 120): Flow<List<HistoricalBarEntity>>

    @Query("SELECT * FROM history ORDER BY timestamp ASC")
    suspend fun getAllBars(): List<HistoricalBarEntity>

    @Query("SELECT COUNT(*) FROM history")
    fun observeCount(): Flow<Int>
}

@Dao
interface FundingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<FundingBarEntity>)

    @Query("SELECT * FROM funding_history ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 80): Flow<List<FundingBarEntity>>

    @Query("SELECT COUNT(*) FROM funding_history")
    fun observeCount(): Flow<Int>
}

@Dao
interface LiveVectorDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(items: List<LiveVectorEntity>)

    @Query("SELECT * FROM live_vectors ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<LiveVectorEntity>>

    @Query("SELECT * FROM live_vectors WHERE coin = :coin ORDER BY ABS(timestamp - :ts) ASC LIMIT 1")
    suspend fun findNearest(coin: String, ts: Long): LiveVectorEntity?

    @Query("SELECT COUNT(*) FROM live_vectors")
    fun observeCount(): Flow<Int>
}

@Dao
interface RealTradeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<RealTradeEntity>)

    @Query("SELECT * FROM real_trades ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<RealTradeEntity>>

    @Query("SELECT * FROM real_trades ORDER BY timestamp ASC")
    suspend fun getAll(): List<RealTradeEntity>

    @Query("SELECT COUNT(*) FROM real_trades")
    fun observeCount(): Flow<Int>
}

@Dao
interface StrategyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<StrategyEntity>)

    @Query("SELECT * FROM strategies ORDER BY id ASC")
    fun observeAll(): Flow<List<StrategyEntity>>

    @Query("SELECT * FROM strategies ORDER BY id ASC")
    suspend fun getAll(): List<StrategyEntity>

    @Query("SELECT COUNT(*) FROM strategies")
    fun observeCount(): Flow<Int>
}

@Dao
interface NewsImpactDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<NewsImpactEntity>)

    @Query("SELECT * FROM news_impact ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<NewsImpactEntity>>

    @Query("SELECT * FROM news_impact ORDER BY timestamp DESC")
    suspend fun getAll(): List<NewsImpactEntity>

    @Query("SELECT COUNT(*) FROM news_impact")
    fun observeCount(): Flow<Int>
}

@Dao
interface TradingCorpusDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<TradingCorpusEntity>)

    @Query("SELECT * FROM trading_corpus ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TradingCorpusEntity>>

    @Query("SELECT * FROM trading_corpus ORDER BY createdAt DESC")
    suspend fun getAll(): List<TradingCorpusEntity>

    @Query("SELECT COUNT(*) FROM trading_corpus")
    fun observeCount(): Flow<Int>
}

@Dao
interface BrainArtifactDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: BrainArtifactEntity)

    @Query("SELECT * FROM brain_artifacts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BrainArtifactEntity>>

    @Query("SELECT * FROM brain_artifacts ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatest(): BrainArtifactEntity?

    @Query("SELECT COUNT(*) FROM brain_artifacts")
    fun observeCount(): Flow<Int>
}

@Database(
    entities = [
        HistoricalBarEntity::class,
        FundingBarEntity::class,
        LiveVectorEntity::class,
        RealTradeEntity::class,
        StrategyEntity::class,
        NewsImpactEntity::class,
        TradingCorpusEntity::class,
        BrainArtifactEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class BrainDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun fundingDao(): FundingDao
    abstract fun liveVectorDao(): LiveVectorDao
    abstract fun realTradeDao(): RealTradeDao
    abstract fun strategyDao(): StrategyDao
    abstract fun newsImpactDao(): NewsImpactDao
    abstract fun tradingCorpusDao(): TradingCorpusDao
    abstract fun brainArtifactDao(): BrainArtifactDao

    companion object {
        private const val DB_NAME = "TUG777_BRAIN_MEMORY"

        @Volatile
        private var instance: BrainDatabase? = null

        fun getInstance(context: Context): BrainDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrainDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
        }
    }
}
