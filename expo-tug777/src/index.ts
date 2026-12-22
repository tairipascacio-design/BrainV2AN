import * as FileSystem from 'expo-file-system';
import * as Sharing from 'expo-sharing';
import { ShadowAuditRunner } from './audit/shadow-runner';
import { ContextualHemisphere } from './brain/contextual';
import { buildOpenAiChatCompletion } from './brain/inference';
import { OperativeHemisphere } from './brain/operative';
import { trainBrainArtifact } from './brain/trainer';
import { BpeTokenizer } from './core/bpe';
import { brainDB } from './core/db';
import type { BrainArtifact, MarketStateVector } from './core/types';
import { ingestMarketHistory } from './ingestion/01-history';
import { LiveMarketStream } from './ingestion/02-live-stream';
import { FULL_STRATEGY_CATALOG } from './ingestion/04-strategies';
import { BASE_TRADING_CORPUS, measureNewsImpactsFromHistory } from './ingestion/05-news-corpus';

export class BrainFoundryPipeline {
  public readonly tokenizer = new BpeTokenizer();
  public readonly liveStream = new LiveMarketStream();
  public readonly contextual = new ContextualHemisphere();
  public readonly operative = new OperativeHemisphere();
  public readonly shadowRunner = new ShadowAuditRunner(this.liveStream, this.contextual, this.operative);

  async ensureSeeded(): Promise<void> {
    if ((await brainDB.getAllStrategies()).length === 0) {
      await brainDB.putStrategies(FULL_STRATEGY_CATALOG);
    }
    if ((await brainDB.getAllCorpus()).length === 0) {
      await brainDB.putCorpus(BASE_TRADING_CORPUS);
    }
    if (this.tokenizer.lastSummary.vocabSize === 0) {
      this.tokenizer.train(
        [
          ...BASE_TRADING_CORPUS.map((c) => `${c.domain} ${c.title} ${c.content}`),
          ...FULL_STRATEGY_CATALOG.map((s) => `${s.name} ${s.description} ${s.rulesText}`),
        ],
        160,
      );
    }
  }

  async runIngestion(onLog: (msg: string) => void = () => undefined): Promise<void> {
    await brainDB.putStrategies(FULL_STRATEGY_CATALOG);
    await brainDB.putCorpus(BASE_TRADING_CORPUS);
    onLog('Consultando Hyperliquid /info (CERO llaves, CERO /exchange)...');
    await ingestMarketHistory(['BTC', 'ETH', 'SOL'], ['1h', '5m'], 168, onLog);
    const news = await measureNewsImpactsFromHistory();
    onLog(`Noticias/choques medidos: ${news.filter((n) => n.measured).length}/${news.length}`);
  }

  async train(version: string, onLog: (msg: string) => void = () => undefined): Promise<BrainArtifact> {
    await this.ensureSeeded();
    return trainBrainArtifact(version, this.tokenizer, onLog);
  }

  async startShadowAudit(artifact: BrainArtifact): Promise<void> {
    await this.ensureSeeded();
    const [strategies, news, corpus] = await Promise.all([
      brainDB.getAllStrategies(),
      brainDB.getAllNewsImpact(),
      brainDB.getAllCorpus(),
    ]);
    this.shadowRunner.start(artifact, strategies, news, corpus);
  }

  async sealAndExport(artifact: BrainArtifact): Promise<BrainArtifact> {
    const metrics = this.shadowRunner.seal();
    const sealed: BrainArtifact = { ...artifact, auditMetrics: metrics };
    await brainDB.putArtifact(sealed);
    return sealed;
  }

  async inferOpenAi(artifact: BrainArtifact | null, vector: MarketStateVector): Promise<string> {
    await this.ensureSeeded();
    const [strategies, news, corpus] = await Promise.all([
      brainDB.getAllStrategies(),
      brainDB.getAllNewsImpact(),
      brainDB.getAllCorpus(),
    ]);
    const resp = buildOpenAiChatCompletion(
      artifact,
      vector,
      this.shadowRunner.getReport().position,
      strategies,
      news,
      corpus,
      this.tokenizer,
      this.contextual,
      this.operative,
    );
    return JSON.stringify(resp, null, 2);
  }

  async downloadBrainJson(artifact: BrainArtifact): Promise<string> {
    if (!artifact.auditMetrics?.passed) {
      throw new Error('Bloqueado: auditMetrics.passed debe ser true antes de exportar');
    }
    const fileName = `${artifact.version.replace(/[^a-zA-Z0-9._-]/g, '_')}.tugbrain.json`;
    const uri = `${FileSystem.documentDirectory ?? FileSystem.cacheDirectory}${fileName}`;
    await FileSystem.writeAsStringAsync(uri, JSON.stringify(artifact, null, 2), {
      encoding: FileSystem.EncodingType.UTF8,
    });
    if (await Sharing.isAvailableAsync()) {
      await Sharing.shareAsync(uri, {
        mimeType: 'application/json',
        dialogTitle: fileName,
      });
    }
    return uri;
  }
}

export const brainPipeline = new BrainFoundryPipeline();
