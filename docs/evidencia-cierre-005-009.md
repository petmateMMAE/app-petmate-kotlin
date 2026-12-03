# Evidencia — cierre de las unidades 005 y 009

> Fecha: 02/12/2026 · Revisión hecha por el agente de integración (no por quien escribió el código).

## Revisión de capas (skill `revisar-capas`, rutas reales `mx/petmate/app`)

| Regla | Comando | Resultado |
|---|---|---|
| 1. `domain` es Kotlin puro | `grep -rnE "^import (android\|androidx\|kotlinx\.coroutines\.android)\." domain` y `grep -rnE "^import .*(room\|retrofit2\|okhttp3\|compose\|sqlite)" domain` | 0 coincidencias |
| 2. `ui` no importa `data` | `grep -rn "import mx.petmate.app.data" ui` | 0 coincidencias |
| 3. `domain` no importa `data` ni `ui` | `grep -rnE "import mx\.petmate\.app\.(data\|ui)\." domain` | 0 coincidencias |

## 005 — sincronización offline

- La política (qué puede hacer cada entidad sin red y cómo se resuelven sus conflictos) vive solo en `domain/sync/SyncPolicy.kt`; `data/sync` la consume. `SyncRetryPolicy` (data) solo decide reintentos y espera, no qué entidades se sincronizan.
- Hay una sola cola: `SyncOutbox` con su `OutboxSyncRunner` y `OutboxSyncWorker`; no existe una segunda.

## 009 — compartir historial

- Las alergias compartidas vienen de 008: `ShareSections` recibe la lista ya filtrada por `GetCriticalAllergiesUseCase` y no calcula criticidad por su cuenta.
- No se agregó ninguna librería por esta unidad (el lockfile de dependencias lo vigila el job «Dependencias» del CI).

## Límites honestos

- `ktlintCheck detekt test` se comprueba con el CI del commit (jobs «Estilo», «Cobertura por capa» y una «Prueba» por clase), no con una corrida local.
- La búsqueda de capas es mecánica (grep): no detecta una dependencia indirecta mal ubicada.
