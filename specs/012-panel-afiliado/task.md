# Tareas 012 — Panel del afiliado

> Estado: **redactada, pendiente de aprobación**
> Depende de [`spec.md`](spec.md) y [`plan.md`](plan.md) aprobados

---

## ⛔ NO EJECUTAR

Ninguna tarea se ejecuta sin autorización explícita del humano
(`constitution.md` §4).

Progreso: **8 / 13 tareas** (6 verificadas; 2 implementadas, por verificar; 2 sin marcar: implementadas, falta prueba instrumentada, al 26/11/2026)

---

## Fase F1 — Dominio

- [x] **T-001** — Modelos del panel
  - Depende de: —
  - Aceptación: `BusinessDashboard`, `FollowUpAlert`, `AttendedPet`,
    `AlertSeverity` y `DayFilter` existen en `domain/model`, en Kotlin puro,
    sin referencias a Android ni a framework.
  - Verificación: `./gradlew test`; `grep` sobre `domain/` sin importaciones
    de `android`, `androidx`, Room, Retrofit ni Compose.
  - Archivos: `domain/model/BusinessDashboard.kt`,
    `domain/model/FollowUpAlert.kt`, `domain/model/AttendedPet.kt`,
    `domain/model/DayFilter.kt`

- [x] **T-002** — Contrato del repositorio del panel _(implementada, por verificar · 17/11/2026)_
  - Depende de: T-001
  - Aceptación: `DashboardRepository` declara observar el panel, refrescarlo y
    consultar mascotas atendidas por rango; devuelve `Flow` y `AppResult`.
  - Verificación: `./gradlew test` con doble del contrato.
  - Archivos: `domain/repository/DashboardRepository.kt`

- [x] **T-003** — Clasificación de alertas por fecha _(03/12/2026: `ClassifyReviewDateUseCaseTest`, 7 casos, con el barrido de 25 días)_
  - Depende de: T-001
  - ~~Bloqueada por: **Q-02** (umbral configurable)~~ · **Q-02 resuelta el 01/12/2026**: fijo en
    14 días, el mismo umbral que 010, no configurable. Una sola constante compartida.
  - Aceptación: `ClassifyAlertUseCase` recibe fecha de revisión y reloj y
    devuelve atrasada (vencida), próxima (≤ 3 días rojo, ≤ 14 amarillo) o
    normal; los umbrales son constantes compartidas con 008 y 010, no
    redefinidas aquí.
  - Verificación: `./gradlew test` adelantando el reloj inyectado, con un caso
    por frontera: vencida, exactamente 3 días, 4 días, 14 días y 15 días
    (C-03, C-04, C-05).
  - Archivos: `domain/usecase/ClassifyAlertUseCase.kt`,
    `test/.../domain/usecase/ClassifyAlertUseCaseTest.kt`
  - **Cerrada el 03/12/2026 sin crear `ClassifyAlertUseCase`.** Ya existe `ClassifyReviewDateUseCase` (015, T-003) y `DueThresholds`
    (3 y 14 días), que consumen el carnet, el inicio, el seguimiento y el panel (`AlertList` vía `dueColors`). Un segundo caso de uso
    sería «redefinir» la regla, que es justo lo que el criterio prohíbe. Las cinco fronteras (vencida, 3, 4, 14, 15 días) las prueba
    `ClassifyReviewDateUseCaseTest`; se agregó un barrido de -5 a 19 días contra `DueThresholds.level`.
  - **Límite:** la prueba comprueba que el caso de uso y la constante coinciden; que cada pantalla *llame* a esa regla se sostiene
    leyendo el código (`grep dueColors|DueThresholds`), no con una prueba por pantalla.

- [x] **T-004** — Casos de uso del panel y del filtro por día
  - Depende de: T-002, T-003
  - Aceptación: `GetDashboardUseCase` observa el panel desde el repositorio;
    `GetAttendedPetsUseCase` traduce `DayFilter` a un rango de fechas con el
    reloj inyectado y respeta la zona horaria.
  - Verificación: `./gradlew test` con pruebas de Hoy, Ayer, Semana y fecha
    concreta, incluida una con zona horaria distinta (C-08, C-09).
  - Archivos: `domain/usecase/GetDashboardUseCase.kt`,
    `domain/usecase/GetAttendedPetsUseCase.kt`, `test/.../domain/usecase/`

> **Verificación F1:** clasificación y filtros probados con reloj controlado;
> dominio sin framework.

---

## Fase F2 — Datos

- [x] **T-005** — DTOs, servicio remoto y mappers _(reescrita 03/12/2026; desmarcada 26/11/2026: estaba `[x]` y "Bloqueada por Q-01, Q-05" a la vez, y no existe ningún endpoint de panel ni `DashboardApiService`/`DashboardDto`. No se implementa hasta que Miguel responda Q-01.)_ **Actualización 01/12/2026: Miguel ya respondió — no hay endpoint de resumen y no lo habrá. `DashboardApiService` no debe existir; el panel se arma con las llamadas que ya hay. Esta tarea necesita reescribir su aceptación, no esperar.**
  - Depende de: T-002
  - ~~Bloqueada por: **Q-01, Q-05**~~ · **las dos resueltas**: Q-01 el 27/11 (no hay endpoint de
    resumen; la app lo arma con varias llamadas) y Q-05 el 01/12 (las alertas las calcula el
    backend: `FollowupResponse` ya trae `isOverdue`). Ya no queda nada esperando respuesta.
  - Aceptación (reescrita 03/12/2026): la app **no** declara `DashboardApiService` ni `DashboardDto`, porque el backend no tiene endpoint de resumen; el panel usa las llamadas existentes. Lo comprueba `NoDashboardEndpointTest`.
  - Límite: la prueba solo vigila que esas dos clases no existan; no valida las llamadas con las que se arma el panel (eso es de T-006 en adelante).
  - Verificación: `./gradlew testDebugUnitTest --tests '*NoDashboardEndpointTest'`.
  - Archivos: `test/.../data/remote/NoDashboardEndpointTest.kt`

- [x] **T-006** — Caché local del panel _(verificada 26/11/2026 en emulador: DashboardDaoTest, 16 casos)_
  - Depende de: T-001
  - Aceptación: entidades y DAOs guardan el resumen, las alertas y las
    mascotas atendidas; **la caché guarda identificadores y fechas, no
    contenido clínico** (decisión D-05); los DAOs exponen `Flow`.
  - Verificación: `./gradlew connectedAndroidTest` con base en memoria;
    inspección que confirme que no se persiste diagnóstico ni receta.
  - Archivos: `data/local/entity/DashboardEntity.kt`,
    `data/local/dao/DashboardDao.kt`,
    `androidTest/.../data/local/DashboardDaoTest.kt`
  - Nota: cambiar el esquema de Room requiere autorización.

> **Verificación F2:** mapeo sin pérdida; la caché no contiene datos clínicos.

---

## Fase F3 — Repositorio

- [x] **T-007** — `DashboardRepositoryImpl`
  - Depende de: T-005, T-006
  - Aceptación: la UI observa Room y la red refresca Room según la política de
    caché de 001; un error de red no borra los datos locales y se reporta; el
    detalle clínico no se sirve desde caché, se pide al backend (D-05).
  - Verificación: `./gradlew test` con los casos: sin datos locales y red
    exitosa; con datos locales vigentes; con datos locales y red fallida
    (se conservan y se reporta el error) (C-11).
  - Archivos: `data/repository/DashboardRepositoryImpl.kt`,
    `di/DashboardModule.kt`,
    `test/.../data/repository/DashboardRepositoryImplTest.kt`

- [x] **T-008** — Aislamiento por cuenta
  - Depende de: T-007
  - Aceptación: los datos del panel se asocian al negocio del usuario activo y
    se limpian en el logout; tras cambiar de cuenta no se ven datos del
    negocio anterior.
  - Verificación: `./gradlew test` con cambio de sesión simulado (C-13).
  - Archivos: `data/repository/DashboardRepositoryImpl.kt`,
    `test/.../data/repository/`

> **Verificación F3:** offline-first probado; sin fuga entre cuentas.

---

## Fase F4 — Presentación

- [x] **T-009** — ViewModel y pantalla del panel _(implementada, por verificar · 17/11/2026)_
  - Depende de: T-004, T-007
  - Aceptación: `DashboardViewModel` expone un `StateFlow` con **un estado por
    bloque** (portada, alertas, atendidas), no un `isLoading` global (D-03);
    `DashboardScreen` monta los tres bloques; en modo negocio es el destino
    inicial.
  - Verificación: `./gradlew test` con Turbine y prueba de navegación (C-01).
  - Archivos: `ui/panel/DashboardViewModel.kt`, `ui/panel/DashboardUiState.kt`,
    `ui/panel/DashboardScreen.kt`,
    `test/.../ui/panel/DashboardViewModelTest.kt`

- [x] **T-010** — Portada del negocio y resumen _(01/12/2026)_
  - Depende de: T-009
  - Aceptación: muestra nombre, tipos y foto del negocio, y los contadores de
    atrasadas, próximas y mensajes sin leer; los textos salen de
    `strings.xml`; con cero mensajes el contador muestra cero, no se oculta.
  - Verificación: `./gradlew connectedAndroidTest` (C-02, C-06).
  - Archivos: `ui/panel/BusinessHeader.kt`,
    `androidTest/.../ui/panel/BusinessHeaderTest.kt`

> **Verificación F4:** el panel abre en modo negocio con portada y contadores.

---

## Fase F5 — Bloques

  - 30/11/2026: CORRECCION: la nota "implementada, falta prueba instrumentada" era falsa. `ui/panel/BusinessHeader.kt` NO existe: en
    `ui/panel/` solo esta `AlertList.kt`. No hay componente que muestre nombre, tipos y foto del negocio con los
    contadores de atrasadas, proximas y mensajes sin leer. Falta el codigo, no solo la prueba. No se escribio
    `BusinessHeaderTest` porque probaria un componente que no existe.
  - 01/12/2026: `ui/panel/BusinessHeader.kt` creado (la nota anterior "implementada" era falsa: no existia) y `BusinessHeaderTest`, 3 casos corridos en emulador: OK (3 tests). Nombre, tipos y foto del negocio; contadores de atrasadas, proximas y sin leer; con cero mensajes y cero alertas MUESTRA cero en vez de ocultarse (C-06). Textos de strings.xml, usado en el panel. La revision encontro un fallo real: el chip de cada contador no fusionaba su semantica, asi que la prueba no podia leer el numero junto a su etiqueta; se corrigio con `semantics(mergeDescendants = true)` en el componente, lo que ademas hace que TalkBack lea "3, atrasadas" como una sola frase.
- [x] **T-011** — Lista de alertas con color y navegación _(verificada 26/11/2026 en emulador: AlertListTest, 12 casos)_
  - Depende de: T-010
  - Aceptación: las alertas se pintan con el color de su severidad; tocar una
    navega al seguimiento con el identificador correcto; si 015 no existe, la
    navegación apunta a un destino provisional sin romper; con cero alertas se
    muestra el estado vacío explicativo.
  - Verificación: `./gradlew connectedAndroidTest` con prueba de navegación
    con argumento (C-07, C-10).
  - Archivos: `ui/panel/AlertList.kt`,
    `androidTest/.../ui/panel/AlertListTest.kt`

- [x] **T-012** — Mascotas atendidas con filtro por día
  - Depende de: T-011 · _Q-03 resuelta el 01/12/2026_
  - Aceptación: lista paginada con filtro Hoy, Ayer, Semana y selección de
    fecha; tocar una mascota navega a su consulta o a un destino provisional
    si 014 no existe; refrescar no duplica elementos; con cero resultados se
    muestra el estado vacío del filtro aplicado.
  - Verificación: `./gradlew connectedAndroidTest` con datos de varios días y
    prueba de refresco sin duplicados (C-08, C-09, C-10).
  - Archivos: `ui/panel/AttendedPetList.kt`,
    `androidTest/.../ui/panel/AttendedPetListTest.kt`
  - Cierre (02/12/2026): `AttendedPetListTest` (8 pruebas, emulador): filtros Hoy/Ayer/Semana avisan su periodo o día, selector de fecha presente, lista de mascotas con toque que la entrega, vacío distinto para hoy / semana / día concreto, sin lista ni vacío mientras carga o con error. Límites: la lista no está paginada (el backend devuelve el periodo completo) y "refrescar no duplica" se cubre en `AttendedViewModelTest` (JVM) porque la lista se pinta del estado, que se reemplaza en cada carga; el selector de fecha nativo no se abre en prueba.

> **Verificación F5:** los dos bloques funcionan y navegan; estados vacíos
> correctos.

---

## Fase F6 — Cierre

- [x] **T-013** — Integración y cierre de la unidad
  - Cierre (03/12/2026): se escribió el aviso (`DashboardFreshnessViewModel` + `StaleNotice` en el panel). Pruebas: `DashboardFreshnessViewModelTest` (JVM), `StaleNoticeTest` (emulador 2/2), repositorio sin red/servidor colgado y `ModeNavigationHiltTest` (botón al escáner). Límites: el aviso no se probó de punta a punta dentro del `NavHost`; C-12 en tiempo virtual; el panel sigue pintando `MyBusinessViewModel` y no los bloques de alertas del dashboard.
  - 03/12/2026, **reabierta**: hay pruebas de repositorio (sin red, servidor colgado) y del botón al escáner (`ModeNavigationHiltTest`), pero `BusinessPanelScreen` no usa `GetDashboardUseCase` ni muestra el aviso de datos desactualizados: falta código, no solo pruebas. Ver `docs/evidencia-012.md`.
  - Depende de: T-012
  - Aceptación: el panel abre sin conexión con los últimos datos y avisa que
    pueden estar desactualizados; pinta contenido local antes de 1 s con
    servidor lento; el botón central abre el escáner; C-01 a C-14 comprobados;
    la skill `revisar-capas` sin violaciones; `memoria.md` actualizada.
  - Verificación: `./gradlew ktlintCheck detekt test`, prueba con servidor
    lento (C-12), prueba con red ausente (C-11) y prueba de navegación al
    escáner (C-14).
  - Archivos: `memoria.md`
  - Revisada 03/12/2026, **sigue abierta**: no se escribieron las pruebas de panel sin conexión (C-11), servidor lento (C-12) ni navegación al escáner (C-14). `ScanScreensTest` cubre las pantallas del escáner, pero no el botón central del panel. Tampoco se corrió `revisar-capas` específica del panel ni se actualizó su `memoria.md`.
  - Revisada de nuevo 03/12/2026, **sigue abierta** y por una razón de código, no solo de pruebas: el panel de negocio (`BusinessPanelScreen`) no usa `GetDashboardUseCase` ni muestra el aviso de "datos desactualizados"; arma su resumen en el teléfono con el contador de no leídos. Sin ese aviso no hay qué probar en C-11, y C-12 (servidor lento) tampoco tiene contenido local propio del panel. Lo único probable hoy es C-14 (el botón de escanear llama a `onScanClick`), que no escribí porque no cerraría la tarea.

> **Verificación F6:** panel completo, sin conexión y con capas limpias.

---

## Resumen

| Fase | Tareas | Entrega |
|---|---|---|
| F1 Dominio | T-001 … T-004 | Modelos, contrato, clasificación y filtros |
| F2 Datos | T-005, T-006 | Transporte y caché sin contenido clínico |
| F3 Repositorio | T-007, T-008 | Offline-first y aislamiento por cuenta |
| F4 Presentación | T-009, T-010 | Panel, portada y contadores |
| F5 Bloques | T-011, T-012 | Alertas y mascotas atendidas |
| F6 Cierre | T-013 | Integración y verificación |

**Bloqueadas: ninguna.** Las tres que lo estaban quedaron libres: T-003 (Q-02 resuelta el 01/12),
T-005 (Q-01 el 27/11 y Q-05 el 01/12) y T-012 (Q-03 el 01/12). Ojo con T-005: su aceptación habla
de un `DashboardApiService` que no debe existir, porque el backend no tiene endpoint de resumen.
Hay que reescribir la aceptación antes de trabajarla.

**Nota de dependencias parciales:** esta unidad se puede cerrar sin que 014,
015 y 016 existan. Sus bloques se muestran vacíos con el estado explicativo y
la navegación apunta a destinos provisionales (decisión D-03).
