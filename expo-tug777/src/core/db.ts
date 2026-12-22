import * as SQLite from 'expo-sqlite';
import type {
  BrainArtifact,
  BrainMemoryCounts,
  FundingBar,
  HistoricalBar,
  MarketStateVector,
  NewsImpactEvent,
  RealTradeRecord,
  StrategySpec,
  TradingCorpusEntry,
} from './types';

const DB_NAME = 'TUG777_BRAIN_MEMORY.db';

/**
 * BrainMemoryDB: Local persistent memory over expo-sqlite (Expo SDK 52)
 * mirroring all 7+ stores: history, funding_history, live_vectors, real_trades,
 * strategies, news_impact, trading_corpus, and brain_artifacts.
 */
export class BrainMemoryDB {
  private dbPromise: Promise<SQLite.SQLiteDatabase> | null = null;

  private async db(): Promise<SQLite.SQLiteDatabase> {
    if (!this.dbPromise) {
      this.dbPromise = (async () => {
        const database = await SQLite.openDatabaseAsync(DB_NAME);
        await database.execAsync(`
          PRAGMA journal_mode = WAL;
          CREATE TABLE IF NOT EXISTS history (
            id TEXT PRIMARY KEY NOT NULL,
            coin TEXT NOT NULL,
            interval TEXT NOT NULL,
            timestamp INTEGER NOT NULL,
            payload TEXT NOT NULL
          );
          CREATE TABLE IF NOT EXISTS funding_history (
            id TEXT PRIMARY KEY NOT NULL,
            coin TEXT NOT NULL,
            timestamp INTEGER NOT NULL,
            payload TEXT NOT NULL
          );
          CREATE TABLE IF NOT EXISTS live_vectors (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            coin TEXT NOT NULL,
            timestamp INTEGER NOT NULL,
            payload TEXT NOT NULL
          );
          CREATE TABLE IF NOT EXISTS real_trades (
            id TEXT PRIMARY KEY NOT NULL,
            coin TEXT NOT NULL,
            timestamp INTEGER NOT NULL,
            payload TEXT NOT NULL
          );
          CREATE TABLE IF NOT EXISTS strategies (
            id TEXT PRIMARY KEY NOT NULL,
            payload TEXT NOT NULL
          );
          CREATE TABLE IF NOT EXISTS news_impact (
            id TEXT PRIMARY KEY NOT NULL,
            timestamp INTEGER NOT NULL,
            payload TEXT NOT NULL
          );
          CREATE TABLE IF NOT EXISTS trading_corpus (
            id TEXT PRIMARY KEY NOT NULL,
            createdAt INTEGER NOT NULL,
            payload TEXT NOT NULL
          );
          CREATE TABLE IF NOT EXISTS brain_artifacts (
            version TEXT PRIMARY KEY NOT NULL,
            createdAt INTEGER NOT NULL,
            auditPassed INTEGER NOT NULL,
            payload TEXT NOT NULL
          );
        `);
        return database;
      })();
    }
    return this.dbPromise;
  }

  async putHistory(bars: HistoricalBar[]): Promise<void> {
    if (bars.length === 0) return;
    const d = await this.db();
    await d.withTransactionAsync(async () => {
      for (const b of bars) {
        await d.runAsync(
          'INSERT OR REPLACE INTO history (id, coin, interval, timestamp, payload) VALUES (?, ?, ?, ?, ?)',
          b.id,
          b.coin,
          b.interval,
          b.timestamp,
          JSON.stringify(b),
        );
      }
    });
  }

  async getAllHistory(): Promise<HistoricalBar[]> {
    const d = await this.db();
    const rows = await d.getAllAsync<{ payload: string }>('SELECT payload FROM history ORDER BY timestamp ASC');
    return rows.map((r) => JSON.parse(r.payload) as HistoricalBar);
  }

  async putFunding(bars: FundingBar[]): Promise<void> {
    if (bars.length === 0) return;
    const d = await this.db();
    await d.withTransactionAsync(async () => {
      for (const f of bars) {
        await d.runAsync(
          'INSERT OR REPLACE INTO funding_history (id, coin, timestamp, payload) VALUES (?, ?, ?, ?)',
          f.id,
          f.coin,
          f.timestamp,
          JSON.stringify(f),
        );
      }
    });
  }

  async getRecentFunding(limit = 40): Promise<FundingBar[]> {
    const d = await this.db();
    const rows = await d.getAllAsync<{ payload: string }>(
      'SELECT payload FROM funding_history ORDER BY timestamp DESC LIMIT ?',
      limit,
    );
    return rows.map((r) => JSON.parse(r.payload) as FundingBar);
  }

  async putLiveVectors(vectors: MarketStateVector[]): Promise<void> {
    if (vectors.length === 0) return;
    const d = await this.db();
    await d.withTransactionAsync(async () => {
      for (const v of vectors) {
        await d.runAsync(
          'INSERT INTO live_vectors (coin, timestamp, payload) VALUES (?, ?, ?)',
          v.coin,
          v.timestamp,
          JSON.stringify(v),
        );
      }
    });
  }

  async findNearestVector(coin: string, ts: number): Promise<MarketStateVector | null> {
    const d = await this.db();
    const row = await d.getFirstAsync<{ payload: string }>(
      'SELECT payload FROM live_vectors WHERE coin = ? ORDER BY ABS(timestamp - ?) ASC LIMIT 1',
      coin,
      ts,
    );
    return row ? (JSON.parse(row.payload) as MarketStateVector) : null;
  }

  async putRealTrades(trades: RealTradeRecord[]): Promise<void> {
    if (trades.length === 0) return;
    const d = await this.db();
    await d.withTransactionAsync(async () => {
      for (const t of trades) {
        await d.runAsync(
          'INSERT OR REPLACE INTO real_trades (id, coin, timestamp, payload) VALUES (?, ?, ?, ?)',
          t.id,
          t.coin,
          t.timestamp,
          JSON.stringify(t),
        );
      }
    });
  }

  async getAllRealTrades(): Promise<RealTradeRecord[]> {
    const d = await this.db();
    const rows = await d.getAllAsync<{ payload: string }>('SELECT payload FROM real_trades ORDER BY timestamp DESC');
    return rows.map((r) => JSON.parse(r.payload) as RealTradeRecord);
  }

  async putStrategies(specs: StrategySpec[]): Promise<void> {
    const d = await this.db();
    await d.withTransactionAsync(async () => {
      for (const s of specs) {
        await d.runAsync(
          'INSERT OR REPLACE INTO strategies (id, payload) VALUES (?, ?)',
          s.id,
          JSON.stringify(s),
        );
      }
    });
  }

  async getAllStrategies(): Promise<StrategySpec[]> {
    const d = await this.db();
    const rows = await d.getAllAsync<{ payload: string }>('SELECT payload FROM strategies ORDER BY id ASC');
    return rows.map((r) => JSON.parse(r.payload) as StrategySpec);
  }

  async putNewsImpact(events: NewsImpactEvent[]): Promise<void> {
    if (events.length === 0) return;
    const d = await this.db();
    await d.withTransactionAsync(async () => {
      for (const e of events) {
        await d.runAsync(
          'INSERT OR REPLACE INTO news_impact (id, timestamp, payload) VALUES (?, ?, ?)',
          e.id,
          e.timestamp,
          JSON.stringify(e),
        );
      }
    });
  }

  async getAllNewsImpact(): Promise<NewsImpactEvent[]> {
    const d = await this.db();
    const rows = await d.getAllAsync<{ payload: string }>('SELECT payload FROM news_impact ORDER BY timestamp DESC');
    return rows.map((r) => JSON.parse(r.payload) as NewsImpactEvent);
  }

  async putCorpus(entries: TradingCorpusEntry[]): Promise<void> {
    const d = await this.db();
    await d.withTransactionAsync(async () => {
      for (const c of entries) {
        await d.runAsync(
          'INSERT OR REPLACE INTO trading_corpus (id, createdAt, payload) VALUES (?, ?, ?)',
          c.id,
          c.createdAt,
          JSON.stringify(c),
        );
      }
    });
  }

  async getAllCorpus(): Promise<TradingCorpusEntry[]> {
    const d = await this.db();
    const rows = await d.getAllAsync<{ payload: string }>('SELECT payload FROM trading_corpus ORDER BY createdAt DESC');
    return rows.map((r) => JSON.parse(r.payload) as TradingCorpusEntry);
  }

  async putArtifact(artifact: BrainArtifact): Promise<void> {
    const d = await this.db();
    await d.runAsync(
      'INSERT OR REPLACE INTO brain_artifacts (version, createdAt, auditPassed, payload) VALUES (?, ?, ?, ?)',
      artifact.version,
      artifact.createdAt,
      artifact.auditMetrics?.passed ? 1 : 0,
      JSON.stringify(artifact),
    );
  }

  async getLatestArtifact(): Promise<BrainArtifact | null> {
    const d = await this.db();
    const row = await d.getFirstAsync<{ payload: string }>(
      'SELECT payload FROM brain_artifacts ORDER BY createdAt DESC LIMIT 1',
    );
    return row ? (JSON.parse(row.payload) as BrainArtifact) : null;
  }

  async getCounts(): Promise<BrainMemoryCounts> {
    const d = await this.db();
    const countOf = async (table: string): Promise<number> => {
      const r = await d.getFirstAsync<{ c: number }>(`SELECT COUNT(*) AS c FROM ${table}`);
      return r?.c ?? 0;
    };
    const [history, funding, live_vectors, real_trades, strategies, news_impact, trading_corpus, brain_artifacts] =
      await Promise.all([
        countOf('history'),
        countOf('funding_history'),
        countOf('live_vectors'),
        countOf('real_trades'),
        countOf('strategies'),
        countOf('news_impact'),
        countOf('trading_corpus'),
        countOf('brain_artifacts'),
      ]);
    return { history, funding, live_vectors, real_trades, strategies, news_impact, trading_corpus, brain_artifacts };
  }
}

export const brainDB = new BrainMemoryDB();
