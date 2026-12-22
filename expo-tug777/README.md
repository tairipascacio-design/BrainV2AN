# TUG777 Brain Foundry — Expo SDK 52

Proyecto Expo SDK 52 listo para compilar un **APK interno (`preview`)** con EAS Build.
Arquitectura de 5 capas + doble hemisferio + tokenizador BPE + memoria evolutiva SQLite (`TUG777_BRAIN_MEMORY`) + auditoría `ShadowAuditRunner` sobre stream real de Hyperliquid Mainnet (**CERO llaves privadas, CERO `/exchange`**).

## Compilar APK (`preview`)

```bash
cd expo-tug777
npm install
npx expo install --fix
npx tsc --noEmit
npx eas-cli login
npx eas-cli init
npx eas-cli build -p android --profile preview
```

## Estructura
- `eas.json`: perfil `preview` configurado con `"distribution": "internal"` y `"buildType": "apk"`.
- `app.json`: Expo SDK 52 (`newArchEnabled: true`), íconos adaptativos en `assets/`, permisos mínimos `INTERNET` y `ACCESS_NETWORK_STATE`.
- `src/core/`: `types.ts`, `bpe.ts`, `db.ts` (`expo-sqlite`).
- `src/ingestion/`: `01-history.ts`, `02-live-stream.ts`, `03-real-fills.ts`, `04-strategies.ts`, `05-news-corpus.ts`.
- `src/brain/`: `contextual.ts`, `operative.ts`, `trainer.ts`, `inference.ts` (contrato OpenAI-compatible).
- `src/audit/shadow-runner.ts`: corre exclusivamente en `05-RedTeamAudit`.
- `src/index.ts`: `BrainFoundryPipeline`.
- `App.tsx`: interfaz **Aviónica Furtiva** de 6 pestañas con `LivingBrainCanvas` y marca de agua plana `tug777`.
