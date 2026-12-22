import type { BpeTokenizer } from '../core/bpe';
import {
  BRAIN_WATERMARK,
  type BrainArtifact,
  type MarketStateVector,
  type NewsImpactEvent,
  type PositionState,
  type StrategySpec,
  type TradingCorpusEntry,
} from '../core/types';
import { ContextualHemisphere } from './contextual';
import { OperativeHemisphere } from './operative';

export function buildOpenAiChatCompletion(
  artifact: BrainArtifact | null,
  vector: MarketStateVector,
  position: PositionState,
  strategies: StrategySpec[],
  news: NewsImpactEvent[],
  corpus: TradingCorpusEntry[],
  tokenizer: BpeTokenizer,
  contextual: ContextualHemisphere,
  operative: OperativeHemisphere,
): Record<string, unknown> {
  const dir = contextual.evaluate(vector, strategies, news, corpus, artifact?.atrChaosPercentile ?? 0.5);
  const dec = operative.decide(vector, dir, position, strategies, artifact?.strategyWeights ?? []);
  const content = JSON.stringify({ watermark: BRAIN_WATERMARK, ...dec, riskMultiplier: dir.riskMultiplier, directionalBias: dir.directionalBias });
  const promptTokens = tokenizer.encode(JSON.stringify(vector)).length;
  const completionTokens = tokenizer.encode(content).length;
  return {
    id: `chatcmpl-tug777-${Date.now().toString(36)}`,
    object: 'chat.completion',
    created: Math.floor(Date.now() / 1000),
    model: artifact?.openAiApiContract.modelId ?? 'tug777-brain-local',
    choices: [
      {
        index: 0,
        finish_reason: 'stop',
        message: { role: 'assistant', content },
      },
    ],
    usage: {
      prompt_tokens: promptTokens,
      completion_tokens: completionTokens,
      total_tokens: promptTokens + completionTokens,
    },
  };
}
