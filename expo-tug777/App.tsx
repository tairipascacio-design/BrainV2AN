import React, { useEffect, useState } from 'react';
import {
  Alert,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { StatusBar } from 'expo-status-bar';
import { SafeAreaProvider, SafeAreaView } from 'react-native-safe-area-context';
import { LivingBrainCanvas } from './src/components/LivingBrainCanvas';
import { brainDB } from './src/core/db';
import {
  BRAIN_WATERMARK,
  type BrainArtifact,
  type BrainMemoryCounts,
  type MarketStateVector,
  type ShadowAuditReport,
  type StreamStatus,
} from './src/core/types';
import { brainPipeline } from './src/index';
import { importExternalFillsJson, ingestPublicUserFills } from './src/ingestion/03-real-fills';

type TabKey = '01' | '02' | '03' | '04' | '05' | '06';

const TABS: Array<{ key: TabKey; short: string; full: string }> = [
  { key: '01', short: 'RADAR', full: '01-GhostRadar' },
  { key: '02', short: 'VAULT', full: '02-CortexVault' },
  { key: '03', short: 'HIST', full: '03-MarketArchive' },
  { key: '04', short: 'CORE', full: '04-WarcoreFoundry' },
  { key: '05', short: 'AUDIT', full: '05-RedTeamAudit' },
  { key: '06', short: 'FLEET', full: '06-FleetDistro' },
];

const COINS = ['BTC', 'ETH', 'SOL', 'ARB'];

export default function App() {
  const [tab, setTab] = useState<TabKey>('01');
  const [coin, setCoin] = useState('BTC');
  const [status, setStatus] = useState<StreamStatus>('OFFLINE');
  const [statusMsg, setStatusMsg] = useState('Listo para conectar WS público');
  const [vector, setVector] = useState<MarketStateVector | null>(null);
  const [counts, setCounts] = useState<BrainMemoryCounts>({
    history: 0,
    funding: 0,
    live_vectors: 0,
    real_trades: 0,
    strategies: 0,
    news_impact: 0,
    trading_corpus: 0,
    brain_artifacts: 0,
  });
  const [artifact, setArtifact] = useState<BrainArtifact | null>(null);
  const [report, setReport] = useState<ShadowAuditReport>(brainPipeline.shadowRunner.getReport());
  const [logs, setLogs] = useState<string[]>(['TUG777 listo · CERO llaves privadas · CERO /exchange']);
  const [busy, setBusy] = useState(false);
  const [versionTag, setVersionTag] = useState('v1.0.0');
  const [publicAddr, setPublicAddr] = useState('');
  const [externalJson, setExternalJson] = useState('');
  const [bpeText, setBpeText] = useState('Grilla adaptativa ATR con barrida L2 y protección liquidación');
  const [bpeTokens, setBpeTokens] = useState<string[]>([]);
  const [openAiResp, setOpenAiResp] = useState('');

  const addLog = (msg: string) => setLogs((prev) => [msg, ...prev].slice(0, 30));

  const refreshCounts = async () => {
    setCounts(await brainDB.getCounts());
  };

  useEffect(() => {
    void (async () => {
      await brainPipeline.ensureSeeded();
      const latest = await brainDB.getLatestArtifact();
      if (latest) setArtifact(latest);
      await refreshCounts();
    })();
    const offVec = brainPipeline.liveStream.onVector((v) => setVector(v));
    const offSt = brainPipeline.liveStream.onStatus((s, m) => {
      setStatus(s);
      setStatusMsg(m);
    });
    const offRep = brainPipeline.shadowRunner.onReport((r) => setReport(r));
    brainPipeline.liveStream.connect('BTC');
    const cTimer = setInterval(() => void refreshCounts(), 5000);
    return () => {
      clearInterval(cTimer);
      offVec();
      offSt();
      offRep();
      brainPipeline.shadowRunner.stop();
      brainPipeline.liveStream.disconnect();
    };
  }, []);

  const handleRunIngestion = async () => {
    if (busy) return;
    setBusy(true);
    try {
      await brainPipeline.runIngestion(addLog);
      await refreshCounts();
      Alert.alert('Ingesta completa', 'Datos reales de Hyperliquid guardados en SQLite.');
    } catch (e) {
      Alert.alert('Error', e instanceof Error ? e.message : 'Fallo de red');
    } finally {
      setBusy(false);
    }
  };

  const handleTrain = async () => {
    if (busy) return;
    setBusy(true);
    try {
      const a = await brainPipeline.train(versionTag, addLog);
      setArtifact(a);
      await refreshCounts();
    } finally {
      setBusy(false);
    }
  };

  const handleStartAudit = async () => {
    const a = artifact ?? (await brainPipeline.train('v1.0.0', addLog));
    setArtifact(a);
    await brainPipeline.startShadowAudit(a);
    addLog(`ShadowAuditRunner iniciado (${a.version})`);
  };

  const handleSealAudit = async () => {
    if (!artifact) {
      Alert.alert('Sin artefacto', 'Entrena primero en 04-WarcoreFoundry.');
      return;
    }
    const sealed = await brainPipeline.sealAndExport(artifact);
    setArtifact(sealed);
    addLog(`Veredicto sellado: ${sealed.auditMetrics?.passed ? 'APROBADO' : 'RECHAZADO'}`);
  };

  const handleDownloadJson = async () => {
    if (!artifact?.auditMetrics?.passed) return;
    try {
      const uri = await brainPipeline.downloadBrainJson(artifact);
      addLog(`Exportado: ${uri}`);
    } catch (e) {
      Alert.alert('Bloqueado', e instanceof Error ? e.message : 'No aprobado');
    }
  };

  const passed = artifact?.auditMetrics?.passed === true;

  return (
    <SafeAreaProvider>
      <SafeAreaView style={styles.root} edges={['top', 'bottom']}>
        <StatusBar style="light" />
        {/* Top bar */}
        <View style={styles.topBar}>
          <View style={styles.rowCenter}>
            <Text style={styles.brand}>TUG777</Text>
            <Text style={styles.watermarkFlat}>{BRAIN_WATERMARK}</Text>
          </View>
          <Text style={[styles.badge, { color: status === 'LIVE' ? '#00E699' : '#FFB300' }]}>
            {status === 'LIVE' ? 'HL WS' : status}
          </Text>
        </View>

        <ScrollView style={styles.body} contentContainerStyle={styles.bodyPad}>
          {tab === '01' && (
            <View style={styles.stack}>
              <Text style={styles.h1}>01-GhostRadar</Text>
              <Text style={styles.sub}>{statusMsg}</Text>
              <View style={styles.rowWrap}>
                {COINS.map((c) => (
                  <Pressable
                    key={c}
                    onPress={() => {
                      setCoin(c);
                      brainPipeline.liveStream.switchCoin(c);
                    }}
                    style={[styles.chip, coin === c && styles.chipActive]}
                  >
                    <Text style={[styles.chipTxt, coin === c && { color: '#00E5FF' }]}>{c}</Text>
                  </Pressable>
                ))}
              </View>
              <View style={styles.panel}>
                <View style={styles.center}>
                  <LivingBrainCanvas
                    regime={vector?.regime ?? 'WARMUP'}
                    l2Imbalance={vector?.l2Imbalance ?? 0}
                    auditActive={report.running}
                  />
                  <Text style={styles.midPrice}>
                    {vector ? `$${vector.midPrice.toFixed(2)}` : '---'}
                  </Text>
                  <Text style={styles.cyanMono}>{vector?.regime ?? 'WARMUP'}</Text>
                </View>
              </View>
              <View style={styles.panel}>
                <Text style={styles.panelTitle}>MARKETSTATEVECTOR (LIVE WS)</Text>
                {vector ? (
                  <View style={styles.grid}>
                    <Stat label="SPREAD" value={`${vector.spreadBps.toFixed(2)} bps`} />
                    <Stat label="RSI 14" value={vector.rsi14.toFixed(1)} />
                    <Stat label="ATR %" value={`${vector.atrPct.toFixed(3)}%`} />
                    <Stat label="L2 IMB" value={vector.l2Imbalance.toFixed(2)} />
                    <Stat label="CVD" value={vector.cvd.toFixed(2)} />
                    <Stat label="FUNDING" value={vector.fundingRate.toFixed(5)} />
                  </View>
                ) : (
                  <Text style={styles.sub}>Esperando ticks reales de wss://api.hyperliquid.xyz/ws...</Text>
                )}
              </View>
            </View>
          )}

          {tab === '02' && (
            <View style={styles.stack}>
              <Text style={styles.h1}>02-CortexVault</Text>
              <View style={styles.panel}>
                <Text style={styles.panelTitle}>CONTEOS TUG777_BRAIN_MEMORY</Text>
                <View style={styles.grid}>
                  <Stat label="ESTRATEGIAS" value={String(counts.strategies)} />
                  <Stat label="CORPUS" value={String(counts.trading_corpus)} />
                  <Stat label="NOTICIAS" value={String(counts.news_impact)} />
                  <Stat label="ARTEFACTOS" value={String(counts.brain_artifacts)} />
                </View>
                <Pressable style={styles.btnCyan} onPress={() => void handleRunIngestion()}>
                  <Text style={styles.btnDarkTxt}>{busy ? 'INGESTANDO...' : 'EJECUTAR runIngestion()'}</Text>
                </Pressable>
              </View>
              <View style={styles.panel}>
                <Text style={styles.panelTitle}>TOKENIZADOR BPE & API OPENAI</Text>
                <TextInput value={bpeText} onChangeText={setBpeText} style={styles.input} placeholderTextColor="#566B82" />
                <Pressable
                  style={styles.btnOutline}
                  onPress={() => setBpeTokens(brainPipeline.tokenizer.encodeTokens(bpeText))}
                >
                  <Text style={styles.btnLightTxt}>TOKENIZAR BPE</Text>
                </Pressable>
                {bpeTokens.length > 0 && (
                  <Text style={styles.monoSmall}>{bpeTokens.slice(0, 24).join(' | ')}</Text>
                )}
                <Pressable
                  style={[styles.btnOutline, { marginTop: 8 }]}
                  onPress={() => {
                    if (!vector) {
                      setOpenAiResp('{"error":"Sin MarketStateVector en vivo todavía"}');
                      return;
                    }
                    void brainPipeline.inferOpenAi(artifact, vector).then(setOpenAiResp);
                  }}
                >
                  <Text style={styles.btnLightTxt}>PROBAR /v1/chat/completions</Text>
                </Pressable>
                {openAiResp.length > 0 && <Text style={styles.monoSmall}>{openAiResp.slice(0, 600)}</Text>}
              </View>
            </View>
          )}

          {tab === '03' && (
            <View style={styles.stack}>
              <Text style={styles.h1}>03-MarketArchive</Text>
              <View style={styles.panel}>
                <View style={styles.grid}>
                  <Stat label="VELAS" value={String(counts.history)} />
                  <Stat label="FUNDING" value={String(counts.funding)} />
                  <Stat label="LIVE VEC" value={String(counts.live_vectors)} />
                  <Stat label="REAL FILLS" value={String(counts.real_trades)} />
                </View>
                <Pressable style={styles.btnCyan} onPress={() => void handleRunIngestion()}>
                  <Text style={styles.btnDarkTxt}>INGESTAR HISTÓRICO HYPERLIQUID</Text>
                </Pressable>
              </View>
              <View style={styles.panel}>
                <Text style={styles.panelTitle}>USERFILLS PÚBLICOS (SOLO LECTURA)</Text>
                <TextInput
                  value={publicAddr}
                  onChangeText={setPublicAddr}
                  placeholder="0x... dirección pública"
                  placeholderTextColor="#566B82"
                  style={styles.input}
                />
                <Pressable
                  style={styles.btnOutline}
                  onPress={() => {
                    void ingestPublicUserFills(publicAddr)
                      .then((n) => {
                        addLog(`${n} fills públicos emparejados`);
                        return refreshCounts();
                      })
                      .catch((e) => Alert.alert('Error', e instanceof Error ? e.message : 'Error'));
                  }}
                >
                  <Text style={styles.btnLightTxt}>CONSULTAR userFills</Text>
                </Pressable>
                <TextInput
                  value={externalJson}
                  onChangeText={setExternalJson}
                  placeholder="Importar fills JSON"
                  placeholderTextColor="#566B82"
                  style={[styles.input, { marginTop: 10 }]}
                  multiline
                />
                <Pressable
                  style={styles.btnOutline}
                  onPress={() => {
                    void importExternalFillsJson(externalJson)
                      .then((n) => {
                        addLog(`${n} fills externos importados`);
                        setExternalJson('');
                        return refreshCounts();
                      })
                      .catch((e) => Alert.alert('Error', e instanceof Error ? e.message : 'JSON inválido'));
                  }}
                >
                  <Text style={styles.btnLightTxt}>IMPORTAR JSON</Text>
                </Pressable>
              </View>
            </View>
          )}

          {tab === '04' && (
            <View style={styles.stack}>
              <Text style={styles.h1}>04-WarcoreFoundry</Text>
              <View style={styles.panel}>
                <TextInput value={versionTag} onChangeText={setVersionTag} style={styles.input} placeholderTextColor="#566B82" />
                <Pressable style={[styles.btnCyan, { backgroundColor: '#00E699' }]} onPress={() => void handleTrain()}>
                  <Text style={styles.btnDarkTxt}>{busy ? 'ENTRENANDO...' : `ENTRENAR ${versionTag}`}</Text>
                </Pressable>
              </View>
              {artifact && (
                <View style={styles.panel}>
                  <Text style={styles.panelTitle}>ARTEFACTO {artifact.version} ({artifact.watermark})</Text>
                  <View style={styles.grid}>
                    <Stat label="ATR CHAOS" value={`${(artifact.atrChaosPercentile * 100).toFixed(1)}%`} />
                    <Stat label="FILLS" value={String(artifact.realTradesUsed)} />
                    <Stat label="BPE VOCAB" value={String(artifact.bpeTokenizer.vocabSize)} />
                    <Stat label="PESOS" value={String(artifact.strategyWeights.length)} />
                  </View>
                </View>
              )}
              <View style={styles.panel}>
                <Text style={styles.panelTitle}>LOG DE FUNDICIÓN</Text>
                {logs.slice(0, 10).map((l, i) => (
                  <Text key={i} style={styles.monoSmall}>{l}</Text>
                ))}
              </View>
            </View>
          )}

          {tab === '05' && (
            <View style={styles.stack}>
              <Text style={styles.h1}>05-RedTeamAudit</Text>
              <View style={styles.panel}>
                <View style={styles.rowGap}>
                  <Pressable style={[styles.btnCyan, { flex: 1 }]} onPress={() => void handleStartAudit()}>
                    <Text style={styles.btnDarkTxt}>INICIAR</Text>
                  </Pressable>
                  <Pressable style={[styles.btnOutline, { flex: 1 }]} onPress={() => brainPipeline.shadowRunner.stop()}>
                    <Text style={styles.btnLightTxt}>DETENER</Text>
                  </Pressable>
                  <Pressable style={[styles.btnCyan, { flex: 1, backgroundColor: '#00E699' }]} onPress={() => void handleSealAudit()}>
                    <Text style={styles.btnDarkTxt}>SELLAR</Text>
                  </Pressable>
                </View>
                <View style={[styles.grid, { marginTop: 12 }]}>
                  <Stat label="EQUITY" value={`$${report.currentEquity.toFixed(2)}`} />
                  <Stat label="TICKS" value={String(report.ticksProcessed)} />
                  <Stat label="MAX DD" value={`${report.maxDrawdownPct.toFixed(2)}%`} />
                  <Stat label="PF" value={report.profitFactor.toFixed(2)} />
                </View>
                {report.metrics && (
                  <View style={{ marginTop: 10 }}>
                    <Text style={[styles.badge, { color: report.metrics.passed ? '#00E699' : '#FF4057' }]}>
                      VEREDICTO: {report.metrics.passed ? 'APROBADO' : 'RECHAZADO'}
                    </Text>
                    {report.metrics.verdictReasons.map((r, i) => (
                      <Text key={i} style={styles.monoSmall}>• {r}</Text>
                    ))}
                  </View>
                )}
              </View>
            </View>
          )}

          {tab === '06' && (
            <View style={styles.stack}>
              <Text style={styles.h1}>06-FleetDistro</Text>
              <View style={styles.panel}>
                <Text style={styles.panelTitle}>
                  EXPORTACIÓN .tugbrain.json · {passed ? 'DESBLOQUEADO' : 'BLOQUEADO'}
                </Text>
                <Text style={styles.sub}>
                  {passed
                    ? 'Veredicto APROBADO sellado. Listo para descargar y compartir con tus bots.'
                    : 'Habilitado únicamente cuando auditMetrics.passed === true en 05-RedTeamAudit.'}
                </Text>
                <Pressable
                  disabled={!passed}
                  style={[styles.btnCyan, { backgroundColor: passed ? '#00E699' : '#2B3544', marginTop: 12 }]}
                  onPress={() => void handleDownloadJson()}
                >
                  <Text style={styles.btnDarkTxt}>
                    {passed ? 'DESCARGAR .tugbrain.json' : 'BLOQUEADO'}
                  </Text>
                </Pressable>
              </View>
            </View>
          )}

          <Text style={styles.watermarkCorner}>{BRAIN_WATERMARK}</Text>
        </ScrollView>

        {/* Bottom 6-tab bar */}
        <View style={styles.bottomBar}>
          {TABS.map((t) => {
            const active = t.key === tab;
            return (
              <Pressable key={t.key} style={styles.tabBtn} onPress={() => setTab(t.key)}>
                <Text style={[styles.tabCode, active && { color: '#00E5FF' }]}>{t.key}</Text>
                <Text style={[styles.tabLbl, active && { color: '#00E5FF' }]}>{t.short}</Text>
              </Pressable>
            );
          })}
        </View>
      </SafeAreaView>
    </SafeAreaProvider>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.statCell}>
      <Text style={styles.statLbl}>{label}</Text>
      <Text style={styles.statVal}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: '#060A0F' },
  topBar: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    paddingHorizontal: 14,
    paddingVertical: 10,
    backgroundColor: '#0B1118',
    borderBottomWidth: 1,
    borderBottomColor: '#1F3044',
  },
  rowCenter: { flexDirection: 'row', alignItems: 'center', gap: 10 },
  rowWrap: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  rowGap: { flexDirection: 'row', gap: 8 },
  brand: { color: '#E6F1FA', fontSize: 18, fontWeight: '700', letterSpacing: 1.5 },
  watermarkFlat: { color: 'rgba(157,196,217,0.28)', fontSize: 11, letterSpacing: 3.2 },
  watermarkCorner: {
    color: 'rgba(157,196,217,0.22)',
    fontSize: 11,
    letterSpacing: 3.2,
    textAlign: 'right',
    marginTop: 18,
  },
  badge: { fontSize: 11, fontWeight: '700', letterSpacing: 0.8 },
  body: { flex: 1 },
  bodyPad: { padding: 14, paddingBottom: 28 },
  stack: { gap: 12 },
  h1: { color: '#E6F1FA', fontSize: 22, fontWeight: '700' },
  sub: { color: '#8FA6BE', fontSize: 12 },
  panel: {
    backgroundColor: '#101822',
    borderWidth: 1,
    borderColor: '#1F3044',
    borderRadius: 10,
    padding: 14,
    gap: 8,
  },
  panelTitle: { color: '#E6F1FA', fontSize: 11, fontWeight: '700', letterSpacing: 0.8 },
  center: { alignItems: 'center' },
  midPrice: { color: '#E6F1FA', fontSize: 24, fontWeight: '700', marginTop: 6 },
  cyanMono: { color: '#00E5FF', fontSize: 11, letterSpacing: 0.8 },
  grid: { flexDirection: 'row', flexWrap: 'wrap', gap: 12 },
  statCell: { width: '46%' },
  statLbl: { color: '#566B82', fontSize: 10 },
  statVal: { color: '#E6F1FA', fontSize: 15, fontWeight: '700' },
  chip: {
    minHeight: 40,
    justifyContent: 'center',
    paddingHorizontal: 14,
    borderRadius: 8,
    backgroundColor: '#101822',
    borderWidth: 1,
    borderColor: '#1F3044',
  },
  chipActive: { borderColor: '#00E5FF', backgroundColor: 'rgba(0,229,255,0.12)' },
  chipTxt: { color: '#8FA6BE', fontSize: 12, fontWeight: '700' },
  input: {
    backgroundColor: '#0B1118',
    borderWidth: 1,
    borderColor: '#1F3044',
    borderRadius: 8,
    color: '#E6F1FA',
    padding: 10,
    fontSize: 12,
  },
  btnCyan: {
    backgroundColor: '#00E5FF',
    minHeight: 48,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 12,
  },
  btnDarkTxt: { color: '#060A0F', fontWeight: '700', fontSize: 11, letterSpacing: 0.5 },
  btnOutline: {
    borderWidth: 1,
    borderColor: '#2B4561',
    minHeight: 48,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 12,
  },
  btnLightTxt: { color: '#00E5FF', fontWeight: '700', fontSize: 11 },
  monoSmall: { color: '#8FA6BE', fontSize: 11 },
  bottomBar: {
    flexDirection: 'row',
    backgroundColor: '#0B1118',
    borderTopWidth: 1,
    borderTopColor: '#1F3044',
    height: 58,
  },
  tabBtn: { flex: 1, alignItems: 'center', justifyContent: 'center', minHeight: 48 },
  tabCode: { color: '#566B82', fontSize: 10, fontWeight: '700' },
  tabLbl: { color: '#566B82', fontSize: 9 },
});
