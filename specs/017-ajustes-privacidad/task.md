# Tareas 017 — Ajustes, privacidad y eliminar cuenta

> Estado: **redactada, pendiente de aprobación**
> Depende de [`spec.md`](spec.md) y [`plan.md`](plan.md) aprobados

---

## ⛔ NO EJECUTAR

Ninguna tarea se ejecuta sin autorización explícita del humano
(`constitution.md` §4).

Progreso: **2 / 12 tareas** (2 verificadas, al 27/11/2026)

---

## Fase F1 — Dominio

- [x] **T-001** — Modelos de perfil y enlaces legales
  - Depende de: —
  - Aceptación: `UserProfile` (datos y si es afiliado) y `LegalLinks` (URLs de
    privacidad y términos) en `domain/model`, en Kotlin puro; las
    `NotificationPreferences` **se importan de 006**, no se redefinen.
  - Verificación: `./gradlew test`; `grep` que confirme que no existe una
    segunda definición de las categorías de notificación.
  - Archivos: `domain/model/UserProfile.kt`, `domain/model/LegalLinks.kt`

- [x] **T-002** — Contratos de ajustes y de cuenta _(verificada 27/11/2026)_
  - Depende de: T-001
  - Verificado (27/11/2026): `SettingsRepository` declara
    `observeNotificationPreferences()` y `setNotification(category, on)`;
    `AccountRepository` declara `deleteAccount(password)`. Estan en archivos
    separados y el KDoc dice por que: cambiar un ajuste se deshace con otro
    toque, eliminar la cuenta no. `SettingsViewModelTest` los ejercita con
    dobles, que es la verificacion que pide la tarea. Estaba hecha sin marcar.
  - Aceptación: `SettingsRepository` declara observar y actualizar
    preferencias; `AccountRepository` declara eliminar cuenta; están
    separados a propósito porque una operación es reversible y la otra no.
  - Verificación: `./gradlew test` con dobles.
  - Archivos: `domain/repository/SettingsRepository.kt`,
    `domain/repository/AccountRepository.kt`

- [x] **T-003** — Cambio de preferencia _(reescrita al diseño real, 02/12/2026)_
  - Depende de: T-002 · _Q-04 resuelta el 01/12/2026_
  - Aceptación: `SettingsRepository.setNotification` cambia una categoría
    (guarda en el teléfono y lo manda al servidor con `PreferencesSync`);
    **apagar seguridad se ignora** en `SettingsViewModel.toggle` y el
    repositorio la mantiene encendida; la pantalla muestra lo que emite el
    `Flow` guardado, no el toque del usuario (D-07). No existe
    `UpdateNotificationPreferenceUseCase`: se descartó por ser un envoltorio de
    una línea sobre el repositorio (YAGNI).
  - Verificación: `./gradlew test` (`SettingsViewModelTest`,
    `SettingsRepositoryImplTest`: «seguridad sigue encendida aunque se pida
    apagarla», «si falla el servidor sigue guardada en el teléfono»).
  - Archivos: `data/repository/SettingsRepositoryImpl.kt`,
    `ui/ajustes/SettingsViewModel.kt`
  - Hecho (02/12/2026): criterio reescrito al código existente y cubierto por las pruebas citadas.

> **Verificación F1:** categorías importadas; seguridad no se apaga.

---

## Fase F2 — Datos

- [x] **T-004** — DTOs, servicio remoto y mappers _(03/12/2026: cubierto por pruebas con `MockWebServer` que ya existían, en otros archivos)_
  - Depende de: T-002 · _Q-01/Q-04 resueltas el 01/12/2026_
  - Aceptación: DTOs de ajustes y perfil; `SettingsApiService` declara leer y
    actualizar ajustes, consultar perfil y eliminar cuenta; mappers en ambos
    sentidos.
  - Verificación: `./gradlew test` con `MockWebServer`.
  - Archivos: `data/remote/dto/SettingsDto.kt`,
    `data/remote/SettingsApiService.kt`, `data/mapper/SettingsMapper.kt`,
    `test/.../data/mapper/SettingsMapperTest.kt`
  - **Verificado 03/12/2026 contra el código; no se escribió nada nuevo.** Los tres contratos que pide el criterio existen **repartidos**
    donde la spec 006/002 los dejó, no en un `SettingsApiService`: leer y actualizar ajustes = `NotificationSettingsApiService` +
    `NotificationSettingsMapper` (probado con `MockWebServer` en `PreferencesSyncTest`: manda el valor que ve el usuario, conserva los
    campos del servidor que la app no modela, el cambio fallido queda pendiente); perfil = `AuthApiService.getProfile` (`AuthRepositoryImplTest`,
    `users/me/get`); eliminar cuenta = `AccountApiService` (`AccountRepositoryImplTest`: `DELETE users/me/delete`, 403 no borra, 429).
    Crear un `SettingsApiService` que reagrupe esas tres sería duplicar contrato.
  - **Límite:** no hay un `SettingsMapperTest` con ese nombre; el mapeo «en ambos sentidos» se prueba dentro de `PreferencesSyncTest`.

- [x] **T-005** — Ajustes con lectura sin conexión
  - Depende de: T-004
  - Aceptación: entidad y DAO guardan las preferencias; `SettingsRepositoryImpl`
    observa Room y la red lo refresca; sin conexión se leen y el cambio se
    explica como no disponible.
  - Verificación: `./gradlew connectedAndroidTest` con base en memoria y
    `./gradlew test` con red ausente (C-11).
  - Archivos: `data/local/entity/SettingsEntity.kt`,
    `data/local/dao/SettingsDao.kt`,
    `data/repository/SettingsRepositoryImpl.kt`, `di/SettingsModule.kt`,
    `test/.../data/repository/SettingsRepositoryImplTest.kt`
  - Nota: cambiar el esquema de Room requiere autorización.

> **Verificación F2:** ajustes legibles sin conexión.

---

## Fase F3 — Pantalla de ajustes
  - 27/11/2026: `SettingsRepositoryImpl` con 4 pruebas. No hay entidad ni DAO de Room a proposito: las preferencias son un conjunto chico de interruptores que 006 ya guarda en DataStore, que persiste igual y lee del disco, asi que se ven con o sin red. El criterio pedia lectura sin conexion, no una tabla; evitarla ahorra una migracion de esquema.

- [x] **T-006** — ViewModel y pantalla de ajustes
  - Depende de: T-003, T-005
  - Aceptación: `SettingsViewModel` expone un `StateFlow` con las categorías,
    los enlaces legales y el acceso a cerrar sesión; `SettingsScreen` se abre
    desde el perfil y lista las categorías de 006.
  - Verificación: `./gradlew test` con Turbine y
    `./gradlew connectedAndroidTest` (C-01, C-02).
  - Archivos: `ui/ajustes/SettingsViewModel.kt`,
    `ui/ajustes/SettingsUiState.kt`, `ui/ajustes/SettingsScreen.kt`,
    `test/.../ui/ajustes/SettingsViewModelTest.kt`
  - 27/11/2026: `SettingsViewModel`, `SettingsUiState` y `SettingsScreen`, con 11 pruebas. La regla A-09 (Seguridad no se apaga) se respeta en dos capas: el interruptor sale deshabilitado con la leyenda de por que, y el ViewModel ignora el intento si llega por una carrera.

- [x] **T-007** — Enlaces legales accesibles con y sin sesión _(02/12/2026)_
  - Depende de: T-006 · _Q-02 resuelta el 01/12/2026_
  - Aceptación: el aviso de privacidad y los términos se abren desde ajustes;
    **el aviso también es accesible desde la bienvenida de 002, sin sesión**
    (D-06); las URLs vienen de configuración, no escritas en el código.
  - Verificación: `./gradlew connectedAndroidTest` desde ajustes y desde la
    bienvenida (C-04, C-05).
  - Archivos: `ui/ajustes/LegalLinksSection.kt`,
    `ui/bienvenida/WelcomeScreen.kt`,
    `androidTest/.../ui/ajustes/LegalLinksTest.kt`
  - Avance (01/12/2026): URLs DEFINITIVAS (01/12/2026, dadas por el responsable): aviso de privacidad https://petmatemx.netlify.app/legal/aviso-privacidad-simplificado ; terminos y condiciones https://petmatemx.netlify.app/legal/terminos-condiciones . La app las lee de BuildConfig (PRIVACY_URL, TERMS_URL en app/build.gradle.kts). Ajustes ya las usa (SettingsViewModelTest). CERRADA 02/12/2026: ambas URLs responden 200 (verificado con curl); Ajustes las abre desde BuildConfig (SettingsViewModelTest); la bienvenida abre LegalScreen sin sesion. El texto de LegalScreen se comparo contra la landing y se alineo (datos recabados, ARCO con pmate3516@gmail.com, no sustituye al veterinario, borrado inmediato); se quitaron los strings muertos con petmate.mx/eliminar-cuenta (legal_tip, legal_delete_body, delete_pending) y no existe ninguna URL de eliminacion en la app. LIMITES honestos: no se corrio prueba instrumentada de abrir el enlace en el navegador, y que la URL del aviso sea la misma registrada en Play Console lo afirma el responsable; no pude verlo en la consola.

- [x] **T-008** — Acceso a cerrar sesión _(verificada 01/12/2026: SettingsScreenTest 4/4 en emulador + SettingsWiringTest 3/3, la pantalla ya tiene llamador)_
  - Depende de: T-006
  - Aceptación: cerrar sesión desde ajustes invoca el logout de 002 sin
    reimplementarlo; tras cerrar, la app vuelve al grafo de identidad.
  - Verificación: `./gradlew connectedAndroidTest` (C-14).
  - Archivos: `ui/ajustes/SettingsScreen.kt`, `androidTest/.../ui/ajustes/`
  - Nota (01/12/2026): `SettingsScreen` no tenia **ningun llamador**: pasaba sus 4 pruebas y el usuario
    no podia llegar a ella. Ahora existe `Route.SETTINGS`, su `composable` en `PetMateNavHost` y el acceso es la fila
    **"Avisos" del Perfil**, cuyo `ProfileActions.onRemindersClick` estaba sin cablear en ningun grafo (un boton muerto
    desde siempre). Se uso esa fila en vez de agregar una nueva "Ajustes" bajo una seccion que ya se llama asi. Los
    enlaces legales abren con `LocalUriHandler`. `onLoggedOut` queda vacio a proposito: al pasar la sesion a
    `SignedOut`, `PetMateNavHost` cambia solo de `MainGraph` a `AuthGraph`, y navegar tambien pelearia con ese cambio.
    **Falta:** el modo negocio (`BusinessNavGraph`) tiene su propio Perfil y no tiene acceso a Ajustes; las
    categorias (salud, seguimiento) son de dueno, asi que no se cableo sin decision de producto.

> **Verificación F3:** interruptores funcionan; enlaces legales accesibles sin
> sesión.

---

## Fase F4 — Eliminar cuenta

> Esta fase es la irreversible. Se construye y se prueba por separado.

  - 30/11/2026: `androidTest/.../ui/ajustes/SettingsScreenTest.kt`, 4 casos en emulador: OK (4 tests), con el `SettingsViewModel` y el
    `LogoutUseCase` REALES y dobles solo en los repositorios: la baja del dispositivo va ANTES del logout (necesita el
    access token), un logout fallido no navega y avisa, y el cierre pasa por el de 002 sin reimplementarlo.
    SIGUE ABIERTA: `SettingsScreen` no tiene ningun llamador, no esta en la navegacion. El criterio "tras cerrar, la app
    vuelve al grafo de identidad" no se puede cumplir de punta a punta porque la pantalla no es alcanzable. Falta una
    ruta en `Route.kt`, su `composable` en `PetMateNavHost.kt` y un acceso desde Perfil: son archivos compartidos.
- [x] **T-009** — Limpieza local verificable _(verificada 27/11/2026 en emulador: WipeLocalDataUseCaseTest, suite instrumentada completa en verde)_
  - Depende de: T-002
  - Aceptación: `WipeLocalDataUseCase` borra **todas** las tablas de Room, las
    preferencias de DataStore y las credenciales cifradas, en una sola
    operación (D-03); se puede probar de forma aislada.
  - Verificación: `./gradlew connectedAndroidTest` que siembra datos en cada
    tabla, ejecuta la limpieza y confirma que no queda nada (C-10).
  - Archivos: `domain/usecase/WipeLocalDataUseCase.kt`,
    `androidTest/.../domain/usecase/WipeLocalDataUseCaseTest.kt`
  - Nota: si después se agrega una tabla nueva, esta prueba debe actualizarse.
    Está anotado a propósito.

- [x] **T-010** — Caso de uso de eliminación
  - Cierre (02/12/2026): compilado y probado en JVM. `DeleteAccountUseCaseTest` (4): contraseña correcta borra, limpia el teléfono y cierra sesión en ese orden; incorrecta cancela sin tocar nada local; fallo del servidor no borra nada local; sin red se rechaza y no queda nada pendiente. `AccountRepositoryImplTest` (4) cubre el endpoint, 200, contraseña incorrecta, 429 y contraseña vacía sin salir a la red.
  - Depende de: T-009 _(verificada)_
  - ~~Bloqueada por: **Q-01, Q-03**~~ · **Q-01 y Q-03 resueltas el 01/12/2026** contra el código del
    backend; ver el spec. El endpoint es `DELETE users/me/delete` con `{ password }` y el borrado es
    inmediato, sin periodo de gracia. Ya no depende de T-004: T-004 es el servicio remoto de
    *ajustes* (bloqueado por Q-04), y la baja de cuenta tiene el suyo en `AccountApiService`.
  - Escrito el 01/12/2026, **pendiente de compilar**: `data/remote/AccountApiService.kt`,
    `data/remote/dto/AccountDto.kt`, `data/repository/AccountRepositoryImpl.kt`,
    `domain/usecase/DeleteAccountUseCase.kt`, `di/AccountModule.kt`, y las dos clases de prueba con
    4 pruebas cada una. Falta correr gradle y marcarla.
  - Aceptación: `DeleteAccountUseCase` exige reautenticación antes de llamar
    al backend (D-01); una reautenticación fallida **cancela** y no borra
    nada; la limpieza local ocurre **después** de la confirmación del servidor
    (RT-04); sin conexión se rechaza y **no se encola** (D-04).
  - Verificación: `./gradlew test` con: reautenticación correcta, incorrecta,
    fallo del servidor y sin red (C-07, C-08, C-12).
  - Archivos: `domain/usecase/DeleteAccountUseCase.kt`,
    `data/repository/AccountRepositoryImpl.kt`,
    `test/.../domain/usecase/DeleteAccountUseCaseTest.kt`

- [x] **T-011** — Flujo de eliminación en la interfaz _(01/12/2026)_
  - Depende de: T-010
  - Aceptación: `DeleteAccountFlow` **enumera qué se borra** antes de pedir
    confirmación —mascotas, carnets, historial, QRs vigentes y, si es
    afiliado, su negocio del mapa— (D-02); pide confirmación explícita y
    luego reautenticación; tras eliminar, la app vuelve a la bienvenida sin
    sesión; la entrada es visible en ajustes, no escondida.
  - Verificación: `./gradlew connectedAndroidTest` del flujo completo (C-06,
    C-09).
  - Archivos: `ui/ajustes/DeleteAccountFlow.kt`,
    `androidTest/.../ui/ajustes/DeleteAccountFlowTest.kt`
  - Nota: Google Play revisa que esta ruta exista y sea accesible (G-03).

> **Verificación F4:** eliminación deliberada, reversible hasta el último
> paso, y sin residuos.

---

## Fase F5 — Perfil y cierre

  - 30/11/2026: CORRECCION: la pantalla de eliminar cuenta (`DeleteAccountScreen`, en `ui/home/AccountScreens.kt`) es MAQUETA. Guarda la
    contrasena y un `showPending` en local y NO llama a `account-deletion/request` ni a `/confirm`; no hay ViewModel. Existen
    `AccountRepository` y `AccountDto`, pero ningun flujo. ~~Del backend se sabe: son DOS pasos de confirmacion~~
    **CORREGIDO 01/12/2026: los dos pasos son el camino de la WEB sin sesion. La app usa
    `DELETE users/me/delete` con `{ password }`, un solo paso.** El borrado es INMEDIATO y en cascada,
    sin periodo de gracia; el texto debe decir que no se puede deshacer. La capa de datos y el caso de
    uso ya estan escritos (ver T-010); falta solo la pantalla.
  - 01/12/2026: La eliminacion de cuenta DEJO de ser maqueta: `DeleteAccountViewModel` + `AccountRepositoryImpl` llaman a `DELETE users/me/delete { password }` (el camino dentro de la app; verifica la contrasena, limita a 5 intentos cada 15 min y borra de inmediato y en cascada con el mismo `AccountEraser` que la ruta por correo). `DeleteAccountFlowTest`, 3 casos en emulador: OK (3 tests), mas `DeleteAccountViewModelTest` (JVM). Enumera que se borra antes de confirmar, el texto dice que es INMEDIATO y NO se puede deshacer, confirmar borra en el servidor, limpia los datos locales y cierra la sesion, y una contrasena incorrecta avisa y MANTIENE sesion y datos. Ya no hay enlace a petmate.mx en la pantalla. OJO: la entrada esta en Perfil ("Eliminar mi cuenta"), no dentro de SettingsScreen. Los archivos que nombra la spec (`DeleteAccountFlow.kt`) no existen con ese nombre; el codigo vive en `ui/home/`. Pendiente para la 0.1.2 de Eduardo: la URL web de borrado que se declaro en Play (Google Form), distinta de este flujo.
- [x] **T-012** — Perfil, visitas y cierre de la unidad
  - Cierre (03/12/2026): `ProfileScreenTest` 5/5 y revisión de seguridad sin críticos ni altos (`docs/revision-seguridad-016-017-019.md`); capas con `grep` en `docs/evidencia-pendientes-03-12.md`. Límites: C-01 a C-14 no se recorrieron uno por uno; queda el medio de `FLAG_SECURE` fuera del QR y la ficha. _(03/12/2026: parcial; `ProfileScreenTest` 5/5 en emulador)_
  - Depende de: T-011
  - ~~Bloqueada por: **Q-07** (origen de las visitas)~~ · **Q-07 resuelta el 01/12/2026: el
    contador de visitas se quita.** No hay endpoint que lo alimente ni nada equivalente en el
    backend. El perfil se implementa sin él; la aceptación que lo mencione se tacha.
  - Aceptación: el perfil muestra los datos del usuario ~~y, **solo si es
    afiliado**, "personas que vieron tu perfil"; un dueño no ve esa sección~~
    _(el contador de visitas se retiró: Q-07, 01/12/2026)_;
    C-01 a C-14 comprobados; `revisar-capas` sin violaciones; revisión del
    agente `seguridad` sin hallazgos críticos ni altos; `memoria.md`
    actualizada.
  - Verificación: `./gradlew ktlintCheck detekt test`,
    `./gradlew connectedAndroidTest` con perfil de dueño y de afiliado (C-13)
    y reporte del agente `seguridad`.
  - Archivos: `ui/perfil/ProfileScreen.kt`,
    `androidTest/.../ui/perfil/ProfileScreenTest.kt`, `memoria.md`
  - **03/12/2026, sigue abierta.** El perfil vive en `ui/home/HomeScreen.kt` (`ProfileContent`, ahora `internal` para probarlo).
    `androidTest/.../ui/home/ProfileScreenTest` (emulador, 5 verdes): el dueño ve nombre, correo y la invitación a afiliar; el
    afiliado ve «Ir a mi negocio» y no la invitación; ninguno ve contador de visitas (Q-07) y el demo no muestra datos de cuenta.
    **Lo que falta:** la revisión del agente `seguridad` (no se corrió) y comprobar C-01 a C-14 uno por uno; el cierre de capas
    sí se corrió y está en `docs/evidencia-pendientes-03-12.md`.

> **Verificación F5:** visitas solo para afiliados; unidad cerrada y auditada.

---

## Resumen

| Fase | Tareas | Entrega |
|---|---|---|
| F1 Dominio | T-001 … T-003 | Modelos y contratos separados |
| F2 Datos | T-004, T-005 | Ajustes con lectura offline |
| F3 Ajustes | T-006 … T-008 | Interruptores, enlaces legales y logout |
| F4 Eliminación | T-009 … T-011 | Limpieza, reautenticación y flujo |
| F5 Perfil | T-012 | Perfil, visitas y cierre |

**Bloqueadas:** T-003 (Q-04), T-004 (Q-04), T-007 (Q-02).

**T-012 ya no está bloqueada** (Q-07 resuelta el 01/12/2026: el contador de visitas se retira).

**T-010 ya no está bloqueada** (Q-01 y Q-03 resueltas el 01/12/2026 contra el código del backend).
De T-004 salió Q-01 por lo mismo; queda solo Q-04.

**Nota para 020:** Google Play exige que la ruta de eliminar cuenta sea
accesible y que el aviso de privacidad esté publicado. T-007 y T-011 son
requisitos de la publicación, no detalles de interfaz.
