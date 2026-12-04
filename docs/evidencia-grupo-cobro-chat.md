# Evidencia: cobro (014) y chat (016), 03/12/2026

| Tarea | Estado | Prueba | Límite |
|---|---|---|---|
| 014/T-013 | cerrada | `ChargeSummaryTest` (20 renglones < 100 ms, JVM), `ChargeMapperTest`, `ChargeSectionTest` (3, emulador-5554) | Mide el cálculo, no el repintado; sin backend real |
| 014/T-014 | cerrada | `NewServiceDialogTest` (2, emulador-5554), `ConsultationViewModelTest` | "Disponible para el negocio" probado con doble, no con backend |
| 016/T-006 | cerrada | `SaveAndSendUseCasesTest`, `ChatRepositoryImplTest` | El backend no usa `Idempotency-Key`; moderación = gateway actual |
| 016/T-004, T-008, T-013 | abiertas | — | Falta la ventana paginada, prueba de `ChatScreen` y revisión de seguridad |
| 015/T-009, T-010, T-011 | abiertas | — | Sin vista del dueño ni autor en la bitácora (contrato) |
| 011/T-013 | abierta | — | El `LaunchedEffect` de la pantalla necesita el mapa OSM |

Puertas: ktlintCheck y detekt sin hallazgos; testDebugUnitTest falló una vez en `RetryInterceptorTest`
(timeout de socket con la PC cargada) y pasó al repetirlo solo. No hubo APK ni Samsung.
