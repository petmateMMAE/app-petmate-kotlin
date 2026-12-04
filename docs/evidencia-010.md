# Evidencia — Unidad 010 · Mapa e inicio (grupo T-004, T-008, T-009, T-013, T-014)

> Fecha: 03/12/2026 · Rama: `feature/grupo-010-mapa` (desde `origin/feature/eduardo-008-011-012`)
> Estado: **verificada en JVM y en el emulador `Medium_Phone` (API 27); no probada en el Samsung**

## 1. Tareas y commits

| Tarea | Qué quedó | Prueba que lo respalda |
|---|---|---|
| T-004 | Caché del directorio, 5 min, reloj inyectado; vencida se muestra y se refresca; si falla se marca desactualizada | `BusinessCacheTest` (5), `BusinessRepositoryImplTest` (4 nuevas) |
| T-008 | `MapUiState.isStale` y aviso «Puede estar desactualizado» con marcadores; icono y color por tipo de la maqueta | `MapContentTest` (23, emulador), `MapViewModelTest` |
| T-009 | Carrusel `HorizontalPager` ligado a `selectedBusinessId`; la tarjeta pide `get-by-id/{id}` | `MapCarouselTest` (7, emulador), `MapViewModelTest` (4) |
| T-013 | Matriz de nueve escenarios con clases reales y API simulada | `HomeMatrixTest` (9) |
| T-014 | Esta evidencia, revisión de capas, `memoria.md` | — |

Un commit por tarea, más `style:` aparte para una línea de `app/build.gradle.kts` que ya rompía `ktlintCheck` en la base.

## 2. Resultados medidos

| Comando | Resultado |
|---|---|
| `./gradlew ktlintCheck detekt test` | verde (03/12/2026, tras T-013) |
| `connectedDebugAndroidTest` paquete `ui.map`, emulador | 30/30 (`MapContentTest` 23 + `MapCarouselTest` 7) |
| `scripts/ci/check-test-matrix.sh` | 0: `BusinessCacheTest` y `HomeMatrixTest` están en la matriz de `pipeline.yml` |

## 3. Revisión de capas (skill `revisar-capas`)

| Regla | Comando | Resultado |
|---|---|---|
| 1 `domain` sin framework | `grep` de `android/androidx/room/retrofit/okhttp/compose` en `domain/` | sin resultados |
| 2 `ui` no importa `data` | `grep "import mx.petmate.app.data" ui/` | sin resultados |
| 3 `domain` no importa `data`/`ui` | `grep` | sin resultados |
| 4 `*Entity`/`*Dto` fuera de `data/` | `grep -rln` | sin resultados |
| 5 `println`, `Dispatchers.IO/Default`, `@Suppress/@Ignore/TODO()` | `grep` | `Dispatchers.*` solo en `DispatcherProvider`; `TODO()` solo en dobles de `androidTest` (`LoginScreenTest`, `RegisterScreenTest`), previos y ajenos |
| 6 un `ViewModel`, un estado | `grep StateFlow ui/map` | **`MapViewModel` expone dos**: `state` y `center`. Es previo a este grupo (T-011); no se tocó. Pendiente de decisión del equipo |
| SDK de mapas fuera de `ui` | `grep "^import org.osmdroid" ui/` | solo `OsmMap.kt` y `OsmMapConfig.kt` (el adaptador de T-007) |
| Llaves (C-14) | `grep` de `api_key` y `AIza…` en `app/src` | solo el cebo de `NoEmbeddedSecretsTest`; esa prueba pasa en `test` |

«Lo más próximo» consume 008: `nearestHealthEvent` usa `NextEvent`/`Carnet.nextEvent()` y los umbrales compartidos (T-010, sin cambios aquí).

## 4. Límites que no se deben olvidar

1. **La caché vive en memoria.** No sobrevive a que Android mate el proceso; persistirla pide Room + migración.
2. **Icono y color** se comprueban contra los valores de `style()`, no con píxeles del marcador.
3. **La sincronía** se probó con `MapUiState.select`, la misma función del `ViewModel`, no con el `ViewModel` real bajo Hilt. Deslizar resalta el marcador pero **no recentra la cámara**.
4. **C-01** (arranque en el mapa) se comprueba leyendo el grafo; la prueba de navegación real, `SessionGateTest`, no se corrió en este grupo.
5. **El demo** no pide detalle de negocio; su tarjeta no trae dirección. «Sin escrituras» del mapa = cero peticiones al directorio; las mascotas del demo las cubre `PetRepositoryRouterTest`.
6. **Duplicidad:** `get-nearby` ya llamaba a `get-by-id` por cada negocio para sacar coordenadas; el detalle lo vuelve a pedir para el abierto.
7. **C-14 en el APK** (revisión del paquete) no se hizo; solo el `grep` del código.
8. **No se corrió** `connectedAndroidTest` completo ni se probó en el Samsung.

## 5. Hallazgos fuera de la tarea (no se arreglaron)

- `MapContentTest.diagnostico_del_banner_recortado` sigue marcado «TEMPORAL» aunque el defecto que perseguía se descartó el 27/11 (ver T-011); solo vuelca la semántica al log.
- `connectedDebugAndroidTest` con dos dispositivos conectados corre en ambos: hay que fijar `ANDROID_SERIAL=emulator-5554`.
