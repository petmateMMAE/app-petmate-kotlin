# Evidencia — tareas pendientes (03/12/2026)

Rama `feature/grupo-pendientes-015-016-012`, desde `ca3d4f0`. Un commit por tarea.

## Cerradas con prueba
| Tarea | Prueba | Dónde corrió | Límite |
|---|---|---|---|
| 010 (limpieza) | se borró `MapContentTest.diagnostico_del_banner_recortado` | — | — |
| 012/T-003 | `ClassifyReviewDateUseCaseTest` (barrido -5..19 días contra `DueThresholds.level`) | JVM | solo compara las dos reglas de dominio |
| 012/T-005 | `NoDashboardEndpointTest` (no existen `DashboardApiService` ni `DashboardDto`) | JVM | no valida las llamadas con que se arma el panel |
| 002/T-015 | `RecoveryViewModelTest`, `RecoveryRepositoryImplTest`, `RecoveryScreenTest` | JVM + emulador | `forgot-password` real no se llamó; el backend responde igual exista o no la cuenta |
| 002/T-017 | `SessionPushObserverTest` (7) | JVM | no se probó el push real en el Samsung |
| 017/T-004 | verificación de ajustes (nota en el task) | — | — |
| 016/T-004 (parcial) | `MessageDaoTest` (5) | emulador | falta la ventana paginada |
| 017/T-012 | `ProfileScreenTest` (5) | emulador | — |

## Siguen abiertas (sin marcar)
- **011/T-013:** intento de prueba de mascotas al alternar modo; no apareció la mascota sembrada en 10 s y se descartó la prueba. Falta el salto automático tras la afiliación (`LaunchedEffect(state.done)`), que necesita el mapa OSM.
- **012/T-013, 015/T-006, T-009, T-010, T-011, 016/T-008, T-013, 002/T-003, T-004, T-013:** bloqueadas por contrato (sin endpoint de verificación ni autor en la bitácora, sin vista del dueño) o dependientes de moderación/cola, que no se tocó. Detalle en cada `task.md`.
- 015/T-011 solo tiene cubierto C-15.

## Puertas
`ktlintCheck`, `detekt` y `testDebugUnitTest` completos: verdes. `scripts/ci/check-test-matrix.sh`: sin avisos.

## No se hizo
APK, Samsung, agente `security`, moderación de texto e imágenes, cola de mascotas, tareas de Play, 018 y 019. Instrumentadas solo en `emulator-5554`.
