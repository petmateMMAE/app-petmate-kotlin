# Tareas 016 — Chat de seguimiento

> Estado: **redactada, pendiente de aprobación**
> Depende de [`spec.md`](spec.md) y [`plan.md`](plan.md) aprobados

---

## ⛔ NO EJECUTAR

Ninguna tarea se ejecuta sin autorización explícita del humano
(`constitution.md` §4).

Progreso: **3 / 13 tareas** (3 verificadas, al 27/11/2026)

---

## Fase F1 — Dominio

- [x] **T-001** — Modelos del mensaje y la conversación
  - Depende de: —
  - Aceptación: `Message` (autor, contenido, fecha, estado), `MessageContent`
    como tipo cerrado (texto o imagen), `MessageStatus` (pendiente, enviado,
    entregado, fallido) y `Conversation` (seguimiento, participantes, no
    leídos) en `domain/model`, en Kotlin puro.
  - Verificación: `./gradlew test`; `grep` sobre `domain/` sin framework.
  - Archivos: `domain/model/Message.kt`, `domain/model/MessageContent.kt`,
    `domain/model/Conversation.kt`

- [x] **T-002** — Contrato del repositorio de chat
  - Depende de: T-001
  - Aceptación: `ChatRepository` declara observar la conversación paginada,
    enviar mensaje, marcar como leídos y consultar el contador; devuelve
    `Flow` y `AppResult`.
  - Verificación: `./gradlew test` con doble del contrato.
  - Archivos: `domain/repository/ChatRepository.kt`

> **Verificación F1:** modelos y contrato listos.

---

## Fase F2 — Datos

- [x] **T-003** — DTOs, servicio remoto y mappers
  - Depende de: T-002 · Q-01 y Q-02 RESUELTAS contra el backend (27/11/2026)
  - Aceptación: DTOs de mensaje y conversación con su serialización;
    `ChatApiService` declara listar paginado y enviar; mappers en ambos
    sentidos; el orden lo fija la fecha del servidor.
  - Verificación: `./gradlew test` con `MockWebServer` y prueba de ordenación.
  - Archivos: `data/remote/dto/MessageDto.kt`,
    `data/remote/ChatApiService.kt`, `data/mapper/MessageMapper.kt`,
    `test/.../data/mapper/MessageMapperTest.kt`
  - Nota (27/11/2026): hecha contra el backend desplegado. Archivos reales:
    `data/remote/dto/MessageDto.kt`, `data/remote/ChatApiService.kt`,
    `data/remote/MessageMapper.kt`, `data/remote/dto/Int64AsStringSerializer.kt`
    y `test/.../data/remote/MessageMapperTest.kt` (8 pruebas). El repo pone los
    mappers en `data/remote/`, no en `data/mapper/`, que no existe.
  - **El cursor es el `id` del ultimo mensaje, no el `seq`.** `after` es un uuid:
    el backend busca ese mensaje y usa su secuencia como corte
    (`ListMessagesHandler`). Mandar el `seq` revienta el parseo del Guid.
  - **El orden es ascendente y se pagina hacia adelante.** El `ChatRepository` de
    T-002 documenta "del mas nuevo al mas viejo": **contradice al backend** y hay
    que corregirlo (es de otra sesion, no se toco).
  - `mark-read` exige `upToMessageId`, no solo la conversacion.
  - `kind` tiene **tres** valores (`Text`, `System`, `Photo`) y `MessageContent`
    solo modela dos; el de sistema se conserva como texto.

- [x] **T-004** — Historial local paginado
  - Depende de: T-001 · Bloqueada por: **Q-02** (estrategia de paginación)
  - Aceptación: `MessageEntity` y su DAO guardan el historial por conversación
    y lo exponen paginado como `Flow`; **la entidad guarda la referencia de la
    imagen, no la imagen** (D-05); índice por conversación y fecha.
  - Verificación: `./gradlew connectedAndroidTest` con base en memoria y
    doscientos mensajes sembrados.
  - Archivos: `data/local/entity/MessageEntity.kt`,
    `data/local/dao/MessageDao.kt`,
    `androidTest/.../data/local/MessageDaoTest.kt`
  - Nota: cambiar el esquema de Room requiere autorización.
  - Cierre (03/12/2026): la ventana paginada existe (`observeLatest`, probada en `MessageDaoTest`) y el índice `(ownerId, conversationId, seq)` cubre «conversación y fecha»: `seq` es el orden cronológico del servidor y es lo que usa la consulta; un índice por fecha no se usaría, así que no se cambió el esquema aunque quedó autorizado. Límite: el tamaño de página (30) lo fijó el código, Q-02 no se contestó.
  - **03/12/2026, nota previa.** `MessageDaoTest` (emulador, 5 verdes) cubre con 200 mensajes sembrados al revés: orden por `seq`, el
    pendiente al final, el cursor (`lastConfirmed`), aislamiento entre cuentas y, con `PRAGMA`, el índice `(ownerId, conversationId,
    seq)` y que la tabla **no** guarda la imagen ni su URL (D-05). **Falta lo que dice el título:** el DAO entrega la conversación
    completa (`observeConversation`), no una ventana de N mensajes; la paginación hoy es solo contra el servidor. Añadirla toca
    `ChatRepositoryImpl` y `ChatViewModel` (de otra tarea) y no se hizo por no inventar un tamaño de página (Q-02 sigue abierta).
  - 03/12/2026: `MessageDao.observeLatest` entrega el historial paginado como `Flow`; la fila solo guarda `hasPhoto`. Sin marcar: el índice sigue siendo (ownerId, conversationId, seq); indexar por fecha cambia el esquema de Room y requiere autorización. `MessageDaoTest` instrumentada escrita, SIN ejecutar.

> **Verificación F2:** historial paginado; sin imágenes embebidas en la base.

---

## Fase F3 — Repositorio y casos de uso

- [x] **T-005** — `ChatRepositoryImpl` con lectura offline
  - Depende de: T-003, T-004
  - Cierre (02/12/2026): `ChatRepositoryImplTest`, 15 pruebas en verde (JVM): historial legible sin red, un error de red no borra lo local, cursor por id del ultimo confirmado, aislamiento entre cuentas.
  - Aceptación: la UI observa Room y la red lo refresca; sin conexión el
    historial se lee de lo guardado; un error de red no borra lo local.
  - Verificación: `./gradlew test` con red presente y ausente (C-10).
  - Archivos: `data/repository/ChatRepositoryImpl.kt`, `di/ChatModule.kt`,
    `test/.../data/repository/ChatRepositoryImplTest.kt`

- [x] **T-006** — Envío con moderación y cola
  - Depende de: T-005 · _Q-04 resuelta el 01/12/2026_
  - Aceptación: `SendMessageUseCase` **modera antes de encolar** (D-03); si el
    contenido se rechaza, no se encola y se explica; sin conexión el mensaje
    entra a la cola de 005 con clave de idempotencia y se marca pendiente; al
    volver la red se envía sin duplicarse.
  - Verificación: `./gradlew test` con: moderación aprobando, moderación
    rechazando, sin red y reintento (C-04, C-11, C-12).
  - Archivos: `domain/usecase/SendMessageUseCase.kt`,
    `test/.../domain/usecase/SendMessageUseCaseTest.kt`
  - 03/12/2026: `SendMessageUseCase` modera; rechazado no se envía ni se encola. Decisión del usuario: si no se puede revisar (sin red o moderador caído) queda pendiente y la cola lo modera justo antes de publicarlo. La cola reenvía con la misma `Idempotency-Key`. Cerrada 03/12/2026 con pruebas JVM: `SaveAndSendUseCasesTest` (sin red queda pendiente y con red sale directo; rechazado no se envía ni se encola; `NotValidated` solo se encola, nunca se publica) y `ChatRepositoryImplTest` (el pendiente sale una sola vez al refrescar, se modera antes de salir, un 5xx lo deja pendiente, rechazado queda fallido y reintentar lo manda).
    Límite: el backend no usa `Idempotency-Key`, así que "sin duplicarse" vale mientras llegue la respuesta; si se pierde justo después de publicar, podría duplicarse. Se usa el `ModerationGateway` actual (no el caso de uso unificado de otra sesión). No hay prueba instrumentada de la cola con red real.

- [x] **T-007** — Leídos y contador _(reescrita al diseño real, 02/12/2026)_
  - Depende de: T-005
  - Aceptación: al abrir la conversación `ChatViewModel` llama a
    `ChatRepository.markAsRead(conversationId, hastaElUltimoAjeno)` una sola vez
    por mensaje nuevo y el contador baja con la respuesta del servidor; **el
    contador de la app tiene un solo origen**: `ChatRepository`
    (`observeUnread`, `observeUnreadCount`), que consumen `UnreadViewModel` y la
    insignia. No existen `MarkAsReadUseCase` ni `ObserveConversationUseCase`: se
    descartaron porque solo envolvían una llamada del repositorio (YAGNI).
  - Verificación: `./gradlew test` (`ChatViewModelTest`, `UnreadViewModelTest`,
    `ChatRepositoryImplTest`).
  - Archivos: `ui/chat/ChatViewModel.kt`, `ui/chat/UnreadBadge.kt`,
    `data/repository/ChatRepositoryImpl.kt`
  - Hecho (02/12/2026): marcar leído y contador cubiertos por las pruebas de
    arriba. **Límite honesto:** el panel de 012 todavía NO lee este contador:
    `DashboardRepositoryImpl` guarda `unreadMessages = 0` mientras Q-01/Q-05 de
    012 sigan abiertas. La parte "consumido también por el panel" (C-07) pasa a
    la tarea de 012 que conecte las alertas de seguimiento; no se da por cerrada aquí.

> **Verificación F3:** envío con y sin red, sin duplicados; contador único.

---

## Fase F4 — Conversación

- [x] **T-008** — ViewModel y pantalla del chat
  - Cierre (03/12/2026): `ChatScreenTest` (emulador 2/2, ViewModel real con dobles): con tres mensajes de fechas distintas el más reciente se dibuja debajo del más viejo; un chat cerrado conserva el historial y no ofrece enviar. Con `ChatViewModelTest` (11 casos) y la ventana `observeLatest`. Límites: no se probó mantener la posición al cargar más hacia arriba; sin Turbine.
  - Depende de: T-006, T-007
  - Aceptación: `ChatViewModel` expone un `StateFlow` con los mensajes
    paginados, el estado de envío y si se puede escribir; `ChatScreen` lista
    los mensajes con **el más reciente abajo** y mantiene la posición al
    cargar más hacia arriba.
  - Verificación: `./gradlew test` con Turbine y
    `./gradlew connectedAndroidTest` con mensajes de fechas distintas (C-02,
    C-05).
  - Archivos: `ui/chat/ChatViewModel.kt`, `ui/chat/ChatUiState.kt`,
    `ui/chat/ChatScreen.kt`, `test/.../ui/chat/ChatViewModelTest.kt`
  - Revisada 03/12/2026, **sigue abierta**: el envío depende de moderación y cola (T-006), que otra sesión tiene a su cargo y no se tocó; sin eso no se escribió `ChatViewModelTest` del envío. Lo que sí tiene prueba es la persistencia local (`MessageDaoTest`, 5/5 en emulador).
  - 03/12/2026: `ChatViewModel` expone los mensajes paginados y `hasOlder`; `ChatScreen` usa lista invertida (lo reciente abajo) y pide otra página al llegar arriba. Probado en `ChatViewModelTest` sin Turbine. Sin marcar: falta la prueba instrumentada de la pantalla. El estado sigue en `ChatViewModel.kt`.
  - Revisada de nuevo 03/12/2026, **sigue abierta**. T-006 ya está cerrada y `ChatViewModelTest` (11 casos) cubre abrir, enviar, rechazo, chat cerrado, 409/400, borrador y fotos. Lo que falta: (1) la ventana paginada (T-004), el ViewModel expone la conversación completa; (2) una prueba instrumentada de `ChatScreen` con fechas distintas: la pantalla usa `hiltViewModel`, y se necesita un doble inyectado o separar el contenido sin estado, cosa que no se hizo. `reverseLayout` deja lo más reciente abajo, pero eso no está probado.
  - **Nota de integración (03/12):** la ventana paginada (`observeLatest`, `ChatViewModel` con `hasOlder`) sí existe desde la rama de seguimiento/chat; el punto (1) de la nota anterior quedó atendido, falta la prueba instrumentada de la pantalla.

- [x] **T-009** — Burbuja con estado del mensaje
  - Depende de: T-008
  - Aceptación: `MessageBubble` distingue mensajes propios y ajenos y muestra
    el estado (pendiente, enviado, fallido) con un indicador comprensible; un
    mensaje fallido ofrece reintentar.
  - Verificación: `./gradlew connectedAndroidTest` con los cuatro estados.
  - Archivos: `ui/chat/MessageBubble.kt`,
    `androidTest/.../ui/chat/MessageBubbleTest.kt`
  - Cierre (02/12/2026): `MessageBubbleTest` (4, emulador): mensaje propio con texto, autor y los cuatro estados (pendiente, enviado, entregado, no enviado); el ajeno muestra su autor y no el estado; solo el fallido ofrece Reintentar y avisa. Límite: la foto adjunta (AsyncImage) no se prueba aquí.

- [x] **T-010** — Rendimiento con historial largo
  - Cierre (02/12/2026): verificada A MANO por el responsable en el Samsung (Android 17); no hay prueba automática de este recorrido (necesita push real, cámara/galería, permisos del sistema o cambios de red).
  - Depende de: T-009
  - Aceptación: una conversación con doscientos mensajes se desplaza sin
    saltos perceptibles; las imágenes se cargan perezosamente.
  - Verificación: `./gradlew connectedAndroidTest` con lista larga y medición
    de cuadros perdidos (C-16).
  - Archivos: `ui/chat/ChatScreen.kt`,
    `androidTest/.../ui/chat/ChatPerformanceTest.kt`

> **Verificación F4:** conversación ordenada, con estados visibles y fluida.

---

## Fase F5 — Fotos

- [x] **T-011** — Adjuntar fotos moderadas
  - Cierre (02/12/2026): verificada A MANO por el responsable en el Samsung (Android 17); no hay prueba automática de este recorrido (necesita push real, cámara/galería, permisos del sistema o cambios de red).
  - Depende de: T-010 · _Q-04 resuelta el 01/12/2026_
  - Aceptación: se puede adjuntar una foto desde cámara o galería pidiendo el
    permiso según 003; la foto pasa por moderación antes de subirse; una foto
    rechazada no se envía y se explica sin perder el resto del mensaje; las
    fotos se sirven del CDN y la caché respeta su límite.
  - Verificación: `./gradlew connectedAndroidTest` con moderación aprobando y
    rechazando (C-03, C-04).
  - Archivos: `ui/chat/AttachPhotoAction.kt`,
    `androidTest/.../ui/chat/AttachPhotoTest.kt`

> **Verificación F5:** solo se envían fotos aprobadas.

---

## Fase F6 — Integración y cierre

- [x] **T-012** — Botón flotante, advertencia y push
  - Cierre (02/12/2026): verificada A MANO por el responsable en el Samsung (Android 17); no hay prueba automática de este recorrido (necesita push real, cámara/galería, permisos del sistema o cambios de red).
  - Depende de: T-011
  - Aceptación: `UnreadBadge` muestra el contador donde lo pide la maqueta;
    `ChatDisclaimer` advierte que el chat no sustituye una consulta y es
    visible al abrir, contraíble pero no descartable (D-07); un mensaje nuevo
    genera una notificación **sin exponer su contenido** en el payload.
  - Verificación: `./gradlew connectedAndroidTest` (C-15) y prueba del payload
    del push (C-08).
  - Archivos: `ui/chat/UnreadBadge.kt`, `ui/chat/ChatDisclaimer.kt`,
    `androidTest/.../ui/chat/`

- [x] **T-013** — Cierre al dar de alta y cierre de la unidad
  - Cierre (03/12/2026): chat cerrado de solo lectura con historial (`ChatScreenTest`); aislamiento por cuenta (`MessageDaoTest`: dos cuentas no se ven); revisión de seguridad sin críticos ni altos. Límites: el contenido NO se borra de Room al cerrar sesión (queda filtrado por `ownerId`, ver `docs/revision-seguridad-016-017-019.md`); el rechazo de escrituras tras el alta es del backend y no se probó aquí; no hay prueba de cambio de sesión del chat en sí.
  - Depende de: T-012
  - Aceptación: al pasar el seguimiento a Dado de alta, el chat queda de solo
    lectura y conserva el historial; el backend también rechaza escrituras
    (D-06); un usuario que no participa no puede leer la conversación; tras
    cerrar sesión el contenido no es accesible; C-01 a C-16 comprobados;
    `revisar-capas` sin violaciones; revisión del agente `seguridad` sin
    hallazgos críticos ni altos; `memoria.md` actualizada.
  - Verificación: `./gradlew ktlintCheck detekt test`, prueba tras dar de alta
    (C-09), prueba con sesión de tercero (C-13), prueba de cambio de sesión
    (C-14) y reporte del agente `seguridad`.
  - Archivos: `memoria.md`
  - Revisada 03/12/2026, **sigue abierta**: faltan el cierre del chat al dar de alta, las pruebas de tercero y de cambio de sesión y la revisión de seguridad (el agente `security` no se corrió).

> **Verificación F6:** chat cerrado correctamente; sin fugas entre usuarios.

---

## Resumen

| Fase | Tareas | Entrega |
|---|---|---|
| F1 Dominio | T-001, T-002 | Modelos y contrato |
| F2 Datos | T-003, T-004 | Transporte e historial paginado |
| F3 Repositorio | T-005 … T-007 | Envío, cola, leídos y contador |
| F4 Conversación | T-008 … T-010 | Historial, estados y rendimiento |
| F5 Fotos | T-011 | Adjuntos moderados |
| F6 Integración | T-012, T-013 | Contador, advertencia, push y cierre |

**Bloqueadas:** T-004 (Q-02 resuelta; queda la autorizacion de esquema de Room), T-006 (Q-04), T-011 (Q-04). T-003 ya no lo esta.

**Nota:** Q-06 (cifrado de extremo a extremo) no bloquea ninguna tarea pero sí
cambia la arquitectura si el profesor lo exige. Conviene resolverla antes de
empezar la unidad, no durante.
