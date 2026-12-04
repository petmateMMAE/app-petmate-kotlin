# Tareas 006 — Notificaciones push

> Lista de tareas de la unidad `006-notificaciones-push`
> Estado: **redactada, pendiente de aprobación**
> Depende de: [`spec.md`](spec.md) y [`plan.md`](plan.md) aprobados
> Fecha: 29/10/2026

---

## ⛔ NO EJECUTAR

**Ninguna tarea de este archivo se ejecuta todavía.** Las tareas se redactan y
se ejecutan después, con autorización explícita del humano. Un agente que
implemente estas tareas sin aprobación viola la constitución §4.

Progreso: **2 / 11 tareas** (2 verificadas; 2 sin marcar: implementadas, falta prueba instrumentada, al 26/11/2026)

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

## Fase F1 — Modelo

- [x] **T-001** — Categorías y modelo de preferencias
  - Depende de: 001/T-039, 001/T-007
  - Aceptación: `NotificationCategory` es un conjunto cerrado con salud,
    seguimiento, chat, novedades y seguridad; `NotificationPreferences` define
    valores por defecto y la regla de que seguridad no se apaga; no importa
    Android; hay pruebas del modelo.
  - Verificación: `./gradlew test` y `grep` de imports prohibidos en
    `domain/push`.
  - Archivos: `domain/push/NotificationCategory.kt`,
    `domain/push/NotificationPreferences.kt`,
    `test/.../domain/push/NotificationPreferencesTest.kt`

- [x] **T-002** — Contrato y parser del payload
  - Depende de: T-001 · _Q-01 resuelta el 01/12/2026_
  - Cierre (02/12/2026): el parser es `NotificationPresenter` (no `PushPayloadParser`): `NotificationPresenterTest`, 15 pruebas en verde con payload valido, incompleto (sin categoria), categoria desconocida, espacios, claves clinicas no permitidas y sin texto del servidor. Ninguno cierra la app.
  - Aceptación: existe un contrato de mensaje con categoría, destino y clave de
    evento; el parser descarta un payload inválido o con campos prohibidos y no
    cierra la app; hay pruebas con mensajes válidos, incompletos y malformados.
  - Verificación: `./gradlew test` (C-04, C-11).
  - Archivos: `domain/push/PushMessage.kt`,
    `data/push/PushPayloadParser.kt`,
    `test/.../data/push/PushPayloadParserTest.kt`

> **Punto de verificación F1:** categorías cerradas y payload validado.

---

## Fase F2 — Recepción

- [x] **T-003** — Recepción en primer y segundo plano
  - Cierre (02/12/2026): verificada A MANO por el responsable en el Samsung (Android 17); no hay prueba automática de este recorrido (necesita push real, cámara/galería, permisos del sistema o cambios de red).
  - Depende de: T-002, 001/T-039
  - Aceptación: con la app abierta se muestra un aviso interno; en segundo
    plano se muestra la notificación del sistema; la recepción no bloquea el
    hilo principal ni depende de que la app esté abierta.
  - Verificación: prueba instrumentada con mensajes simulados (C-01).
  - Archivos: `data/push/PushReceiver.kt`, `data/push/ForegroundNotice.kt`,
    `androidTest/.../data/push/PushReceiverTest.kt`

- [x] **T-004** — Presentación con texto genérico
  - Depende de: T-003
  - Aceptación: cada categoría tiene un texto fijo en `strings.xml`; el
    payload no se muestra crudo; el detalle se carga al abrir; hay prueba de
    que ningún campo clínico llega a la notificación.
  - Verificación: prueba de interfaz y de esquema (C-04).
  - Archivos: `data/push/NotificationPresenter.kt`,
    `res/values/strings.xml`,
    `test/.../data/push/NotificationPresenterTest.kt`

- [x] **T-005** — Deduplicación por clave de evento
  - Depende de: T-003 · _Q-08 resuelta el 01/12/2026_
  - Cierre (02/12/2026): la deduplicacion vive en `PushMessageRouter` (no `PushDeduplicator`): `PushMessageRouterTest`, 7 pruebas en verde, con entrega duplicada (mismo `eventKey` se ignora), sin clave no se deduplica y dos eventos distintos con el mismo texto se muestran ambos.
  - Aceptación: un mensaje con una clave ya mostrada se ignora; dos eventos
    distintos con el mismo texto se muestran ambos; hay prueba con entrega
    duplicada.
  - Verificación: `./gradlew test` (C-11).
  - Archivos: `data/push/PushDeduplicator.kt`,
    `test/.../data/push/PushDeduplicatorTest.kt`

> **Punto de verificación F2:** recepción correcta y sin duplicados.

---

## Fase F3 — Destinos

- [x] **T-006** — Deep links a las pantallas
  - Depende de: T-002, 001/T-022
  - ~~Bloqueada por: **Q-07**~~ · **Q-07 resuelta el 01/12/2026**: esquema propio
    `petmate://<seccion>/<id>`, no enlaces HTTPS. Ver el spec para el por qué (el QR no trae URL y
    el dominio no existe). Falta el `intent-filter` con `scheme="petmate"` en el manifiesto.
  - Aceptación: cada categoría abre su destino (mascota/carnet, chat,
    seguimiento, mapa); un destino desconocido abre el inicio sin cerrar la
    app; las rutas son tipadas.
  - Verificación: prueba instrumentada de deep links (C-05, C-06).
  - Archivos: `ui/navigation/PushDeepLinks.kt`,
    `androidTest/.../ui/navigation/PushDeepLinksTest.kt`
  - Cierre (02/12/2026): `DeepLinkHiltTest` (4, `MainActivity` real con sesión y Hilt de pruebas) + `PushDeepLinksTest` (JVM, mapeo de rutas): destino desconocido y `petmate://map` abren el inicio sin cerrar la app; `pet/<id>` y `chat/<id>` salen del inicio sin caer en login. Límites: no se comprueba qué pantalla exacta abre cada uno (carnet o chat dependen de datos de red) y `followup` solo está cubierto por la prueba JVM del mapeo.

> **Punto de verificación F3:** ningún enlace deja la app rota.

---

## Fase F4 — Preferencias

- [x] **T-007** — Persistencia local de preferencias
  - Cierre (02/12/2026): `NotificationPreferencesStoreDeviceTest` (emulador, 5 verdes, archivo real del dispositivo) además de `NotificationPreferencesStoreTest` (JVM): el cambio se ve de inmediato, sobrevive a cerrar y abrir la app (otro DataStore sobre el mismo archivo), seguridad no se apaga ni tras reabrir, y un archivo dañado vuelve a los valores por defecto sin tumbar la app.
  - Depende de: T-001
  - Aceptación: el interruptor cambia de inmediato y sobrevive al cierre de la
    app; la preferencia de seguridad no se puede apagar; hay prueba de
    persistencia.
  - Verificación: `./gradlew test` e instrumentada (C-02, C-03, C-09).
  - Archivos: `data/push/NotificationPreferencesStore.kt`,
    `test/.../data/push/NotificationPreferencesStoreTest.kt`

- [x] **T-008** — Sincronización de preferencias con el servidor
  - Depende de: T-007 · **Q-02 RESUELTA el 27/11/2026**: ya no bloquea
  - Estado (30/11/2026): cerrada. `NotificationSettingsApiService`,
    `NotificationSettingsMapper`, `PreferencesSync` y el proveedor en
    `NetworkModule`. **7 pruebas en verde** con doble de API contando
    peticiones y leyendo el cuerpo.
    **Dos hallazgos del contrato real** (verificados contra `openapi.json`):
    1. `notification-settings/update` es **`PUT`, no POST**. Como POST el
       backend responde 405.
    2. Los nombres **no coinciden** con las categorías de la app: el servidor
       usa `vaccines`, `reviews`, `chat`, `followups`; la app tiene `health`,
       `followup`, `chat`, `news`, `security`. El mapeo está en
       `NotificationSettingsMapper`, con la tabla escrita en su KDoc.
       `News` y `Security` **no se sincronizan**: el servidor no tiene dónde
       guardarlas. `Security` no importa (no se puede apagar, A-09) y `News`
       viene apagada por omisión, así que el caso molesto no ocurre.
       `reviews`, `sound` y `reminderDaysBefore` se **conservan** tal como
       vinieron: pisarlos con valores inventados borraría ajustes que la
       persona configuró en otro lado. Hay prueba de eso.
    **El teléfono manda**: se guarda local y después se envía. Si el envío
    falla, el cambio queda aplicado y pendiente de reintento; y un `pull` con
    un cambio pendiente **envía en vez de leer**, porque leer sobreescribiría
    con un valor viejo justo lo que la persona acaba de cambiar sin red.
  - Aceptación: al cambiar una preferencia se envía al servidor; si falla,
    queda pendiente y se reintenta; el servidor recibe el mismo valor que ve el
    usuario.
  - Verificación: `./gradlew test` con doble de API (C-03).
  - Archivos: `data/push/PreferencesSync.kt`,
    `test/.../data/push/PreferencesSyncTest.kt`

- [x] **T-009** — Permiso al activar una categoría
  - Cierre (02/12/2026): verificada A MANO por el responsable en el Samsung (Android 17), con el permiso revocado: la app no lo pide al arrancar, al encender una categoría sale el diálogo del sistema y, si se niega, la categoría queda activa con el aviso dentro de la app. No hay prueba automática de la parte del diálogo (Compose no maneja el diálogo del sistema y el emulador API 27 no lo tiene); la lógica de activación está en `NotificationPreferencesStoreTest` (JVM) y el aviso en `NotificationFallbackTest`.
  - Depende de: T-007, 003/T-004
  - Aceptación: al encender la primera categoría se usa el flujo de 003; si se
    niega, la categoría queda activa y la app avisa dentro de la interfaz; el
    permiso no se pide al arrancar.
  - Verificación: prueba de interfaz (C-07, C-08).
  - Archivos: `data/push/NotificationActivation.kt`,
    `test/.../data/push/NotificationActivationTest.kt`

> **Punto de verificación F4:** preferencias consistentes y permiso en el
> momento correcto.

---

## Fase F5 — Cierre

- [x] **T-010** — Matriz de pruebas de notificaciones _(03/12/2026)_
  - **Cierre (03/12/2026):** `PushMatrixTest` (5 pruebas JVM) en la matriz del pipeline; ver `docs/evidencia-004-006.md`. **Límite:** el permiso denegado del sistema lo cubre la prueba instrumentada `NotificationFallbackTest`; no se probó la entrega real por FCM.
  - Depende de: T-004, T-005, T-006, T-008, T-009
  - Aceptación: una sola suite cubre cada categoría, preferencia apagada,
    payload inválido, duplicado, deep link y permiso denegado; el doble de FCM
    entrega los mensajes de ejemplo.
  - Verificación: `./gradlew test` (C-01…C-11).
  - Archivos: `test/.../push/PushMatrixTest.kt`

- [x] **T-011** — Cierre de la unidad _(03/12/2026)_
  - **Cierre (03/12/2026):** capas limpias, payloads sin datos clínicos, token que sigue a la sesión; evidencia en `docs/evidencia-004-006.md`. **Límite:** sin push real de FCM a un teléfono.
  - Depende de: T-010
  - Aceptación: las capas están limpias; ningún payload de ejemplo contiene
    datos clínicos; el token se registra y se borra con la sesión; `memoria.md`
    queda actualizada y la evidencia escrita.
  - Verificación: `./gradlew ktlintCheck detekt test`, skill `revisar-capas` y
    revisión de evidencia.
  - Archivos: `docs/evidencia-006.md`, `memoria.md`

> **Punto de verificación F5:** unidad cerrada con la matriz en verde.

---

## Resumen

| Fase | Tareas | Entrega |
|---|---|---|
| F1 Modelo | T-001 … T-002 | Categorías y payload |
| F2 Recepción | T-003 … T-005 | Primer plano, segundo plano y dedupe |
| F3 Destinos | T-006 | Deep links |
| F4 Preferencias | T-007 … T-009 | Persistencia, sincronización y permiso |
| F5 Cierre | T-010 … T-011 | Matriz y evidencia |

**Tareas bloqueadas por preguntas abiertas:** T-002 (Q-01), T-005 (Q-08),
T-006 (Q-07), T-008 (Q-02), T-003 y T-004 (Q-06), T-007 y T-009 (Q-03), T-010
(Q-04, Q-05, Q-09, Q-10).

Esas preguntas deben resolverse con el responsable del backend y con el equipo
antes de ejecutar las tareas correspondientes.
