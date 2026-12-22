import type { BpeModelSummary } from './types';

const END_OF_WORD = '▁';
const SPECIAL_TOKENS = [
  '<PAD>', '<BOS>', '<EOS>', '<UNK>',
  '<LONG>', '<SHORT>', '<FLAT>', '<CHAOS>', '<GRID>', '<SWEEP>',
  '<LIQ_GUARD>', '<FUNDING>', '<OI>', '<L2>',
];

export class BpeTokenizer {
  private merges: Array<[string, string]> = [];
  private tokenToId = new Map<string, number>();
  private idToToken = new Map<number, string>();

  public lastSummary: BpeModelSummary = {
    vocabSize: 0,
    mergeCount: 0,
    corpusCharCount: 0,
    totalTokensEncoded: 0,
    compressionRatio: 1.0,
    topMerges: [],
  };

  train(corpusTexts: string[], maxMerges = 160): BpeModelSummary {
    this.merges = [];
    this.tokenToId.clear();
    this.idToToken.clear();
    for (const st of SPECIAL_TOKENS) this.addToken(st);

    const fullText = corpusTexts.join('\n');
    const preWords = this.preTokenize(fullText);
    const wordFreq = new Map<string, { symbols: string[]; freq: number }>();

    for (const w of preWords) {
      const syms = [...Array.from(w), END_OF_WORD];
      for (const ch of syms) this.addToken(ch);
      const key = syms.join('\u0001');
      const existing = wordFreq.get(key);
      if (existing) {
        existing.freq += 1;
      } else {
        wordFreq.set(key, { symbols: syms, freq: 1 });
      }
    }

    for (let step = 0; step < maxMerges; step++) {
      const pairCounts = new Map<string, { pair: [string, string]; count: number }>();
      for (const entry of wordFreq.values()) {
        for (let i = 0; i < entry.symbols.length - 1; i++) {
          const a = entry.symbols[i];
          const b = entry.symbols[i + 1];
          const pk = `${a}\t${b}`;
          const prev = pairCounts.get(pk);
          if (prev) prev.count += entry.freq;
          else pairCounts.set(pk, { pair: [a, b], count: entry.freq });
        }
      }

      let best: { pair: [string, string]; count: number } | null = null;
      for (const candidate of pairCounts.values()) {
        if (!best || candidate.count > best.count) best = candidate;
      }
      if (!best || best.count < 2) break;

      const [a, b] = best.pair;
      const merged = a + b;
      this.merges.push([a, b]);
      this.addToken(merged);

      const nextFreq = new Map<string, { symbols: string[]; freq: number }>();
      for (const entry of wordFreq.values()) {
        const updated = this.mergeSymbols(entry.symbols, a, b, merged);
        const key = updated.join('\u0001');
        const ex = nextFreq.get(key);
        if (ex) ex.freq += entry.freq;
        else nextFreq.set(key, { symbols: updated, freq: entry.freq });
      }
      wordFreq.clear();
      for (const [k, v] of nextFreq.entries()) wordFreq.set(k, v);
    }

    const encodedCount = Math.max(1, this.encode(fullText).length);
    const charCount = Math.max(1, fullText.length);
    this.lastSummary = {
      vocabSize: this.tokenToId.size,
      mergeCount: this.merges.length,
      corpusCharCount: fullText.length,
      totalTokensEncoded: encodedCount,
      compressionRatio: charCount / encodedCount,
      topMerges: this.merges.slice(0, 18).map(([a, b]) => `${a}+${b}`),
    };
    return this.lastSummary;
  }

  exportMerges(): string[] {
    return this.merges.map(([a, b]) => `${a}\t${b}`);
  }

  encode(text: string): number[] {
    const out: number[] = [this.tokenToId.get('<BOS>') ?? 1];
    for (const w of this.preTokenize(text)) {
      let syms = [...Array.from(w), END_OF_WORD];
      for (const [a, b] of this.merges) {
        if (syms.length < 2) break;
        syms = this.mergeSymbols(syms, a, b, a + b);
      }
      for (const s of syms) {
        out.push(this.tokenToId.get(s) ?? this.tokenToId.get('<UNK>') ?? 3);
      }
    }
    out.push(this.tokenToId.get('<EOS>') ?? 2);
    return out;
  }

  encodeTokens(text: string): string[] {
    return this.encode(text).map((id) => this.idToToken.get(id) ?? '<UNK>');
  }

  decode(ids: number[]): string {
    let raw = '';
    for (const id of ids) {
      const tok = this.idToToken.get(id) ?? '';
      if (tok === '<BOS>' || tok === '<EOS>' || tok === '<PAD>') continue;
      raw += tok;
    }
    return raw.replaceAll(END_OF_WORD, ' ').trim();
  }

  private addToken(tok: string): void {
    if (!this.tokenToId.has(tok)) {
      const id = this.tokenToId.size;
      this.tokenToId.set(tok, id);
      this.idToToken.set(id, tok);
    }
  }

  private preTokenize(text: string): string[] {
    const matches = text.toLowerCase().match(/[a-záéíóúñ0-9_]+|[^\sa-záéíóúñ0-9_]/gi);
    return matches ?? [];
  }

  private mergeSymbols(symbols: string[], a: string, b: string, merged: string): string[] {
    const out: string[] = [];
    let i = 0;
    while (i < symbols.length) {
      if (i < symbols.length - 1 && symbols[i] === a && symbols[i + 1] === b) {
        out.push(merged);
        i += 2;
      } else {
        out.push(symbols[i]);
        i += 1;
      }
    }
    return out;
  }
}
