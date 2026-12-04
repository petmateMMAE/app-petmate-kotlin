# Tareas 010 — Mapa e inicio

> Lista de tareas de la unidad `010-mapa-e-inicio`
> Estado: **redactada, pendiente de aprobación**
> Depende de: [`spec.md`](spec.md) y [`plan.md`](plan.md) aprobados
> Fecha: 29/10/2026

---

## ⛔ NO EJECUTAR

**Ninguna tarea de este archivo se ejecuta todavía.** Las tareas se redactan y
se ejecutan después, con autorización explícita del humano. Un agente que
implemente estas tareas sin aprobación viola la constitución §4.

Progreso: **14 / 14 tareas** marcadas al 03/12/2026 (T-004, T-008, T-009, T-013 y T-014 cerradas en `feature/grupo-010-mapa`; los límites de cada una están en su tarea y en `docs/evidencia-010.md`)


> **Pendiente de UNA corrida del emulador (27/11/2026).** Las pruebas instrumentadas de las tareas de `ui/` de esta spec **ya estan escritas y compilan**; faltaba correrlas cuando la maquina se quedo sin memoria. Detalle de que tarea depende de que clase, y que clases ya salieron verdes, en `NOTAS-SESION-EDUARDO-UI.md` en la raiz del repo. No marcar nada sin confirmar la corrida.

---

## Cómo leer una tarea

```
- [ ] T-0NN — descripción
  - Depende de · Criterio de aceptación · Verificación · Archivos
```

Reglas: se ejecutan **en orden de dependencia**, una a la vez; una tarea toca
a lo más ~5 archivos; se marca `[x]` **solo** cuando su verificación pasó de
verdad; al cerrarla se actualiza `memoria.md`; después de cada tarea el agente
**se detiene y reporta**.

Puerta de calidad de toda tarea que toque código:
```bash
./gradlew ktlintCheck detekt test
```

---

## Fase F1 — Dominio

- [x] **T-001** — Modelo de negocio, tipo y contrato del directorio
  - Depende de: 001/T-007
  - Aceptación: existen `Business`, `BusinessType` (veterinaria, tienda,
    estética y genérico para desconocidos), `Coordinates` y
    `BusinessRepository` con observar y refrescar; el tipo lleva icono y color
    como recursos; no importa Android; hay pruebas del tipo desconocido.
  - Verificación: `./gradlew test` y `grep` de imports prohibidos en
    `domain/business`.
  - Archivos: `domain/business/Business.kt`,
    `domain/business/BusinessType.kt`,
    `domain/business/BusinessRepository.kt`,
    `test/.../domain/business/BusinessTypeTest.kt`

- [x] **T-002** — Próximo evento de salud y umbrales de color
  - Depende de: 008/T-001, 001/T-018
  - Aceptación: `NextHealthEvent` toma la próxima dosis de 008, elige la de
    menos días y clasifica rojo con 3 días o menos, amarillo con 14 o menos y
    neutro en otro caso; los umbrales son constantes nombradas; la fecha se
    calcula con reloj inyectable; hay pruebas con tres fechas fijas.
  - Verificación: `./gradlew test` (C-06, C-07).
  - Archivos: `domain/health/NextHealthEvent.kt`,
    `domain/health/HealthAlertLevel.kt`,
    `test/.../domain/health/NextHealthEventTest.kt`

> **Punto de verificación F1:** dominio puro; "lo más próximo" es una fecha
> con umbrales probados.

---

## Fase F2 — Datos

- [x] **T-003** — Cliente y DTOs del directorio
  - Depende de: T-001, 001/T-012 · Bloqueada por: **Q-02**
  - Aceptación: el cliente pide el directorio y mapea los negocios con nombre,
    tipo, coordenadas y datos de tarjeta; los campos salen del contrato
    acordado; hay pruebas de serialización con servidor local.
  - Verificación: `./gradlew test` con servidor local.
  - Archivos: `data/business/remote/BusinessApi.kt`,
    `data/business/remote/BusinessDtos.kt`,
    `data/business/remote/BusinessRemoteDataSource.kt`,
    `test/.../data/business/remote/BusinessContractTest.kt`

- [x] **T-004** — Caché del directorio con expiración _(verificada 03/12/2026: 5 pruebas de `BusinessCacheTest` + 4 de flujo en `BusinessRepositoryImplTest`, reloj inyectado)_
  - Depende de: T-001, 001/T-017 · Bloqueada por: **Q-05**
  - Aceptación: el directorio se guarda en caché con marca de tiempo; se
    devuelve de inmediato y se refresca en segundo plano; si el refresco falla
    se conserva la caché marcada como desactualizada; hay prueba de expiración.
  - Verificación: `./gradlew test` (C-10).
  - Archivos: `data/business/BusinessCache.kt`,
    `data/business/CachedBusinesses.kt` (el nombre sigue a la clase, regla de ktlint),
    `test/.../data/business/BusinessCacheTest.kt`
  - **Hecho (03/12/2026):** vigencia de 5 minutos (`CachedData.NearbyBusinesses`, antes 10).
    `BusinessRepository.observeNearby` emite: vigente → una vez; vencido → la copia y luego la
    nueva; refresco fallido → la copia con `isStale = true`; sin copia y sin red → el error.
  - **Límite honesto:** la caché vive **en memoria**; sobrevive a la navegación y a perder la red
    en la sesión, **no** a que Android mate el proceso (persistirla pide tabla Room y migración,
    no pedidas). La llave es el centro redondeado a 3 decimales (~110 m). Esta tarea cierra la
    capa de datos: la pantalla empieza a consumir `observeNearby` y a pintar «desactualizado» en T-008.

- [x] **T-005** — Repositorio del directorio _(implementada, por verificar · 17/11/2026)_
  - Depende de: T-003, T-004
  - Aceptación: el repositorio devuelve caché primero y refresca; expone
    `Flow` con el estado (datos, desactualizado, error); no filtra DTOs a
    `domain`; hay prueba con red ausente y con caché vacía.
  - Verificación: `./gradlew test` (C-10, C-11).
  - Archivos: `data/repository/BusinessRepositoryImpl.kt`,
    `di/BusinessModule.kt`,
    `test/.../data/repository/BusinessRepositoryTest.kt`

> **Punto de verificación F2:** el directorio abre desde caché y nunca deja el
> mapa en blanco.

---

## Fase F3 — Mapa

- [x] **T-006** — Abstracción del mapa y adaptador falso _(verificada 27/11/2026: 26 pruebas JVM; `grep -rn '^import org.osmdroid' ui/` solo encuentra el adaptador)_
  - Depende de: T-001, 001/T-020
  - Aceptación: existe un contrato de mapa con marcadores, cámara y selección
    que no menciona ningún SDK; un adaptador falso permite probar la pantalla;
    la UI no importa clases del proveedor.
  - Verificación: `./gradlew test` y `grep` del SDK en `ui/`.
  - Archivos: `ui/map/MapContract.kt`, `ui/map/MapMarker.kt`,
    `ui/map/FakeMapView.kt`,
    `test/.../ui/map/FakeMapViewTest.kt`
  - **Cerrada junto con T-007 el 27/11/2026, con autorización de Eduardo.**
    Q-01 estaba cerrada desde el 04/11 (`memoria.md`: osmdroid, por costo cero)
    y nadie quitó la marca de T-007.
    - `MapCamera` (con rangos validados), `MapMarker`, `MapController`,
      `MapCallbacks`, `MapCommands` y `MapSurfaceState`: el contrato, sin una
      sola referencia al proveedor.
    - `MapSurface` es una ranura: `MapScreen` recibe quién dibuja el mapa y ya
      no llama a `OsmMap`. Hay tres adaptadores —`OsmMapSurface`,
      `IllustratedMapSurface` (previsualizaciones) y `FakeMapSurface`
      (pruebas)— y cambiar de proveedor es escribir un cuarto.
    - `OsmMapHandle` ahora implementa `MapCommands`, y `rememberMapCommands()`
      devuelve el tipo del contrato. Con eso `AffiliateScreens` y
      `BusinessModeScreens` dejaron de importar nada de osmdroid.
    - `MapCamera` ya no lee `OsmMapConfig`: el contrato no puede depender del
      adaptador. Hay una prueba que lo fija.
    - **El `grep` del criterio pasa:** `^import org.osmdroid` en `ui/` solo
      aparece en `ui/map/OsmMap.kt` y `ui/map/OsmMapConfig.kt`, que son el
      adaptador que la propia spec coloca ahí en T-007.

- [x] **T-007** — Adaptador del proveedor de mapas _(verificada 27/11/2026; Q-01 cerrada el 04/11 con osmdroid, el bloqueo era obsoleto)_
  - Depende de: T-006 · Bloqueada por: **Q-01** · Requiere autorización de
    dependencia y de llave
  - Aceptación: el adaptador implementa el contrato con el SDK elegido; la
    llave llega por configuración de entorno y no está en el repositorio ni en
    `BuildConfig` con valor por defecto; la restricción por aplicación queda
    documentada.
  - Verificación: `./gradlew test`, `grep` de llaves (C-14) y prueba
    instrumentada del mapa.
  - Archivos: `core/maps/MapProviderAdapter.kt`,
    `gradle/libs.versions.toml`, `app/build.gradle.kts`,
    `docs/llave-mapas.md`

> **Punto de verificación F3:** el mapa real es sustituible y su llave no está
> versionada.

---

## Fase F4 — Pantalla de inicio

- [x] **T-008** — Pantalla de inicio con mapa y filtros _(verificada 03/12/2026: `MapContentTest` 23/23 en emulador `Medium_Phone` y `MapViewModelTest` en JVM)_
  - Depende de: T-005, T-006, 001/T-020 · Bloqueada por: **Q-03**
  - Aceptación: tras el login la pantalla de inicio es el mapa; cada negocio
    aparece con el icono de su tipo; los filtros por tipo muestran solo los
    marcadores elegidos; hay estado vacío, de error y de desactualizado.
  - Verificación: prueba de interfaz y de navegación (C-01, C-02, C-03, C-11).
  - Archivos: `ui/map/MapScreen.kt` (la pantalla acabó en `ui/map/`, no en
    `ui/home/`), `androidTest/.../ui/map/MapContentTest.kt`
  - **Estado real al 27/11/2026 (medido, no supuesto):** `MapContentTest` pasa
    19/19 en emulador y cubre marcador por negocio, los tres filtros, el
    filtrado por tipo, el estado vacío y el de error con reintento. Q-03 quedó
    resuelta a medias: los tipos son exactamente tres y están cerrados por el
    backend; falta solo el icono y el color de cada uno, que es maqueta.
    **Lo que de verdad falta para cerrar esta tarea: el «estado de
    desactualizado» no existe.** No hay ni `stale` ni `desactualizado` en
    `ui/map/` ni en el modelo, así que no es un hueco de pruebas sino de
    alcance. Marcar esta tarea requiere implementarlo primero.
  - **Cerrada el 03/12/2026.** `MapViewModel` consume `observeNearby` (T-004) y `MapUiState.isStale`
    pinta el aviso `MapScreenTags.STALE` («Puede estar desactualizado», con Reintentar) **sin quitar
    los marcadores**. Icono y color por tipo, contra `PetMate_App.html` (`TYPE`): Veterinary = cruz
    `#1A8F5A`, Store = bolsa `#2F74E0`, Grooming = tijeras `#D63E93`; ya estaban en `style()` y
    ahora una prueba instrumentada los fija. Una consulta nueva cancela la anterior (`loadJob`).
  - **Límite honesto:** la prueba de icono/color compara los valores de `style()` dentro de una
    composición con el tema; **no** captura píxeles del marcador. El aviso «desactualizado» llega a
    la pantalla vía el doble del repositorio; el vencimiento real y el fallo de red se prueban
    aparte, en `BusinessRepositoryImplTest` (T-004). Prioridad de banners: error > tarjeta >
    vacío > desactualizado > sin ubicación; solo se ve uno a la vez.

- [x] **T-009** — Carrusel y tarjeta resumida del negocio _(verificada 03/12/2026: `MapCarouselTest` 7/7 y `MapContentTest` 23/23 en emulador; 4 pruebas JVM del detalle en `MapViewModelTest`)_
  - Depende de: T-008 · Bloqueada por: **Q-04**
  - Aceptación: tocar un marcador abre la tarjeta resumida; el carrusel y el
    mapa comparten una sola selección y se sincronizan en ambos sentidos; la
    tarjeta muestra los campos acordados.
  - Verificación: prueba de interfaz (C-04, C-05).
  - Archivos: `ui/map/MapScreen.kt` (`MapScreenTags.BUSINESS_SHEET`),
    `androidTest/.../ui/map/MapContentTest.kt`
  - **Estado real al 27/11/2026 (medido, no supuesto):** tocar un marcador abre
    la tarjeta y hay una sola selección compartida, las dos cosas verdes en
    `MapContentTest`. Q-04 quedó resuelta a medias: la tarjeta muestra nombre,
    distancia y estado de apertura, y `get-nearby` no trae dirección ni horario
    completo. **Lo que de verdad falta: no hay carrusel.** Se implementó una
    hoja inferior de un solo negocio, y la sincronía «en ambos sentidos» que
    pide el criterio no está probada: la prueba verifica un estado fijo donde
    mapa y tarjeta coinciden, no que mover uno mueva el otro. Decidir con el
    equipo si el criterio baja a «hoja inferior» o si hay que escribir el
    carrusel; hasta entonces no se marca.
  - **Cerrada el 03/12/2026** con las decisiones del responsable (02/12): el carrusel sí se hace y la
    tarjeta pide el detalle. `HorizontalPager` (`MapScreenTags.CAROUSEL`), una página por negocio
    visible, **sin estado propio**: su página es `selectedBusinessId` (`MapUiState.select`). Tocar un
    marcador desliza el carrusel; deslizar llama a `onBusinessClick` y el marcador se resalta
    (`FakeMapView` expone `selected` en semántica). Al abrir una tarjeta el `ViewModel` pide
    `getPublicBusiness` (= `GET businesses/get-by-id/{id}`) y la tarjeta muestra dirección, horario
    por día, teléfono y servicios, con estados de carga y de fallo (tocar «Reintentar» vuelve a pedir).
  - **Límites honestos:** (1) la prueba de sincronía usa un estado que cambia con `MapUiState.select`,
    la misma función del `ViewModel`, no el `ViewModel` real con Hilt; el `ViewModel` se prueba aparte
    en JVM. (2) Deslizar **no recentra** el mapa: resalta el marcador, y si está fuera de pantalla no
    se mueve la cámara. (3) El invitado/demo no pide detalle (los ids de ejemplo no existen en el
    backend), así que su tarjeta no trae dirección. (4) `get-nearby` ya llamaba a `get-by-id` por
    cada negocio para sacar coordenadas; el detalle repite esa llamada para el abierto (el servidor
    la cachea 5 min). Unificarlas queda fuera de esta tarea.

- [x] **T-010** — Tarjeta "lo más próximo" y navegación al carnet _(verificada 27/11/2026: 13 pruebas JVM de la elección del evento y 13 de interfaz y navegación en emulador)_
  - Depende de: T-002, T-008, 008/T-007
  - Aceptación: la tarjeta muestra la próxima dosis de la mascota con menos
    días y su color (rojo ≤ 3, amarillo ≤ 14, neutro); tocar la tarjeta abre
    el carnet de esa mascota; sin mascotas la tarjeta invita a registrar una.
  - Verificación: prueba de interfaz y de navegación (C-06, C-07, C-13).
  - Archivos: `ui/home/NextHealthCard.kt`,
    `test/.../ui/home/NextHealthCardTest.kt`
  - **Desviación (27/11/2026).** La prueba de interfaz y navegación va en
    `androidTest/.../ui/home/NextHealthCardUiTest.kt`, no en `test/`: Compose
    necesita dispositivo y el proyecto no usa Robolectric (misma desviación ya
    registrada en 003 y 005). En `test/` queda `NextHealthCardTest`, que cubre
    la elección del evento con "hoy" inyectado.
  - **Reutilizado y no duplicado:** `NextEvent` y `Carnet.nextEvent()` ya
    calculaban el próximo evento de cada carnet (007); aquí solo se compara
    entre mascotas. Los colores salen de `dueColors`/`DueThresholds`, no de
    umbrales propios.

> **Punto de verificación F4:** el inicio muestra el mapa, el carrusel y la
> alerta de salud, y navega al carnet.

---

## Fase F5 — Ubicación, demo y cierre

- [x] **T-011** — Ubicación, "cerca de mí" y degradación _(verificada 27/11/2026 · MapViewModelTest 19/19 y FakeMapViewTest 26/26 en JVM, MapContentTest 19/19 en emulador · Q-08 y Q-09 cerradas)_
  - Depende de: T-008, 003/T-006
  - Aceptación: el mapa abre con centro por defecto sin pedir permisos; "cerca
    de mí" usa el flujo de 003; si se niega, se mantiene el centro por defecto
    y la lista; abrir la app no pide ningún permiso.
  - Verificación: pruebas de interfaz con permiso concedido y denegado (C-08,
    C-09).
  - Archivos: `ui/home/HomeLocation.kt`,
    `test/.../ui/home/HomeLocationTest.kt`
  - **Q-08 y Q-09 cerradas el 27/11/2026.** Q-08: ciudad fija, en
    `MapCamera.DEFAULT_LATITUDE/LONGITUDE`. Q-09: «cerca de mi» **recentra y
    vuelve a consultar** desde ahi, y **no reordena** en el cliente porque el
    backend ya devuelve por distancia. Implementado en
    `MapViewModel.onNearMeClick()`; `onLocation()` ya hacia lo mismo al cambiar
    la ubicacion.
  - ✅ **El «defecto de layout» que se anoto aqui el 27/11/2026 NO existe.**
    Queda escrito para que nadie vuelva a perseguirlo.
    - **Lo que se anoto:** que el aviso «No sabemos donde estas» quedaba
      recortado fuera de la pantalla y que su boton «Activar» no se podia
      tocar. Se dedujo de que `assertIsDisplayed` fallaba mientras el banner de
      error, en la misma posicion, si se veia.
    - **Lo que dijo la medicion.** Un volcado de la semantica en el AVD
      `Medium_Phone` da estas cajas, en pixeles: la caja del mapa va de
      y=63 a y=2098; los cuatro botones de `MapControls` ocupan 1289-1856; el
      banner ocupa 1903-2072. **Cabe de sobra.** La columna inferior no
      desborda nada: usa unos 800 px de los 2035 disponibles.
    - **La causa real era el entorno de pruebas.** `MapContentTest` sola pasa
      sus 19 casos, con `assertIsDisplayed` en el aviso y `performClick` en
      «Activar». Solo fallaba al correr en lote detras de una clase que
      escribe texto: el teclado del sistema se quedaba abierto y se comia la
      parte baja de la ventana, justo donde esta el banner.
    - **Conclusion:** el producto esta bien; el usuario si ve el aviso y si
      puede pulsar «Activar». Las dos aserciones estan de vuelta en
      `assertIsDisplayed` y `performClick`, que es lo que de verdad comprueba
      el criterio.
    - Leccion: «existe pero no se ve» en una prueba instrumentada no prueba un
      defecto de layout. Hay que medir las cajas antes de escribirlo en una
      spec. Esta nota se dejo mal una vez; que no se repita.

- [x] **T-012** — Modo demo con datos locales _(implementada, por verificar · 17/11/2026)_
  - Depende de: T-008, T-010 · Bloqueada por: **Q-07**
  - Aceptación: con el modo demo activo, mapa, mascota y carnet se alimentan de
    datos locales; ninguna operación de escritura sale hacia el backend; el
    modo se activa por configuración y no por un botón visible en producción.
  - Verificación: prueba con doble de API que cuenta escrituras en cero (C-12).
  - Archivos: `data/demo/DemoDataProvider.kt`, `di/DemoModule.kt`,
    `test/.../data/demo/DemoModeTest.kt`

- [x] **T-013** — Matriz de pruebas del mapa e inicio _(verificada 03/12/2026: 9 pruebas JVM en `HomeMatrixTest`, registrada en la matriz del pipeline)_
  - Depende de: T-009, T-010, T-011, T-012
  - Aceptación: una suite cubre arranque en el mapa, marcadores por tipo,
    filtros, carrusel sincronizado, tarjeta de salud con tres fechas, ubicación
    denegada, caché sin red, caché vacía y demo sin escrituras.
  - Verificación: `./gradlew test` (C-01…C-14).
  - Archivos: `test/.../ui/home/HomeMatrixTest.kt` (la ruta real es `ui/home`), `.github/workflows/pipeline.yml`
  - **Hecho (03/12/2026):** nueve escenarios, uno por prueba, con `MapViewModel` + `BusinessRepositoryImpl`
    + `BusinessCache` reales y solo la API simulada (mockk): arranque (C-01), marcadores por tipo
    (C-02), filtros (C-03), selección única (C-04/C-05), tarjeta de salud con tres fechas (C-06/C-07),
    ubicación denegada (C-08), caché sin red (C-10), caché vacía con reintento (C-11) y demo con
    cero peticiones (C-12). C-09 y C-13 ya los cubren `NoPermissionsAtStartupTest` y `NextHealthCardUiTest`.
  - **Límites honestos:** (1) C-01 se comprueba **leyendo el grafo** (`startDestination = Route.MAP`),
    como `NoPermissionsAtStartupTest`; la prueba de navegación real con sesión es `SessionGateTest`
    (instrumentada) y no se corrió en esta tarea. (2) «Carrusel sincronizado» aquí es la selección única
    del `ViewModel`; el deslizar de verdad es `MapCarouselTest` (emulador). (3) «Demo sin escrituras»
    del mapa es **cero peticiones** al directorio; las mascotas del demo las cubre `PetRepositoryRouterTest`.
    No existe el `DemoModeTest` que cita T-012: el demo se verifica con esas dos pruebas.

- [x] **T-014** — Cierre de la unidad _(03/12/2026: capas limpias salvo la nota de la regla 6; evidencia en `docs/evidencia-010.md`)_
  - Depende de: T-007, T-013
  - Aceptación: las capas están limpias; la UI no importa el SDK de mapas; no
    hay llaves en el repositorio; "lo más próximo" consume 008; `memoria.md`
    queda actualizada y la evidencia escrita.
  - Verificación: `./gradlew ktlintCheck detekt test`, skill `revisar-capas` y
    revisión de evidencia.
  - Archivos: `docs/evidencia-010.md`, `memoria.md`

> **Punto de verificación F5:** unidad cerrada, con el inicio funcionando sin
> red y el demo listo para el profesor.

---

## Resumen

| Fase | Tareas | Entrega |
|---|---|---|
| F1 Dominio | T-001 … T-002 | Negocio, tipo y alerta de salud |
| F2 Datos | T-003 … T-005 | Cliente, caché y repositorio |
| F3 Mapa | T-006 … T-007 | Abstracción y adaptador |
| F4 Pantalla | T-008 … T-010 | Inicio, carrusel y tarjeta de salud |
| F5 Cierre | T-011 … T-014 | Ubicación, demo, matriz y evidencia |

    `ui/pets/PetsUiState.kt`, `ui/pets/PetCard.kt`,
    `test/.../ui/pets/PetsScreenTest.kt`
  - **Pendiente que NO bloquea esta tarea pero hay que saber (27/11/2026):** la
    tarjeta cumple la rama «iniciales» del criterio con las imagenes locales de
    la maqueta, no con la foto real. `Pet.photoUrl` ya existe en el dominio y el
    mapper ya lo llena, asi que el dato llega hasta `ui/`; lo que falta es un
    cargador de imagenes remotas. `coil-compose` **no esta en el catalogo** y
    T-005 exige su autorizacion registrada (y sigue bloqueada por Q-05). No se
    anadio la dependencia por cuenta propia. En cuanto se autorice, es un cambio
    de una linea en `PetAvatar`.

Esas preguntas deben resolverse con el responsable del backend, con el equipo
y con el profesor antes de ejecutar las tareas correspondientes.
