# Evidencia: carnet (008), afiliación (011), panel (012) y mis mascotas (007), 03/12/2026

| Tarea | Estado | Prueba | Límite |
|---|---|---|---|
| 011/T-013 | abierta (parcial) | `AffiliateJumpTest` (emulador-5554): terminar la afiliación pide `setBusinessMode` tras `refreshSession` | Sin mapa ni botón del paso 3; falta "las mascotas no se pierden al alternar" |
| 008/T-010 | cerrada | `HealthFormsTest` (10 casos, emulador-5554), incluye la fecha "desde cuándo" | La fecha viaja en las notas (el backend no tiene el campo) |
| 008/T-013 | cerrada | `CarnetMatrixTest` (7 casos, JVM) y entrada en la matriz de CI | Room en memoria; el modo avión se simula con el API fallando |
| 008/T-014 | abierta | — | T-002 (esquema de Room) sin tocar; `revisar-capas` no corrió |
| 007/T-013 | cerrada | `grep` de capas (0), sin `ui/verificacion/`, alias de coil en el catálogo | Capas con `grep`, no con la skill |
| 012/T-013 | abierta | — | El panel no usa `GetDashboardUseCase` ni muestra "datos desactualizados"; falta código, no solo pruebas |
| 009/T-011, 005/T-012 | ya cerradas | `docs/evidencia-cierre-005-009.md` | — |

Puertas: ktlintCheck, detekt y testDebugUnitTest completos en verde; `check-test-matrix.sh` sin avisos.
Instrumentadas en emulador-5554. No hubo APK ni Samsung ni el agente `security`.
