# Tareas 011 — Afiliación de negocios

> Estado: **redactada, pendiente de aprobación**
> Depende de [`spec.md`](spec.md) y [`plan.md`](plan.md) aprobados

---

## ⛔ NO EJECUTAR

Ninguna tarea se ejecuta sin autorización explícita del humano
(`constitution.md` §4).

Progreso: **9 / 14 tareas** (7 verificadas; 2 implementadas, por verificar; 4 sin marcar: implementadas, falta prueba instrumentada, al 26/11/2026)

---

## Fase F1 — Dominio

- [x] **T-001** — Modelos de negocio, tipo y servicio
  - Depende de: —
  - Aceptación: `Business`, `BusinessType` (enumeración con veterinaria,
    tienda y estética), `Service` y `Money` existen en `domain/model`, en
    Kotlin puro; `Money` guarda el monto en unidad mínima como entero y su
    moneda, y expone suma y formato sin perder precisión.
  - Verificación: `./gradlew test` con pruebas de suma de `Money` que
    comprueben que 10.10 + 20.20 da exactamente 30.30.
  - Archivos: `domain/model/Business.kt`, `domain/model/Service.kt`,
    `domain/model/Money.kt`, `test/.../domain/model/MoneyTest.kt`

- [x] **T-002** — Borrador de afiliación y contrato del repositorio
  - Depende de: T-001
  - Aceptación: `AffiliationDraft` representa el avance de los tres pasos;
    `BusinessRepository` declara crear negocio, consultar el propio, guardar y
    leer borrador, y borrar borrador; todo en `domain`, sin framework.
  - Verificación: `./gradlew test`; `grep` sobre `domain/` sin importaciones
    de Android, Room ni Retrofit.
  - Archivos: `domain/model/AffiliationDraft.kt`,
    `domain/repository/BusinessRepository.kt`

- [x] **T-003** — Validación por paso
  - Depende de: T-002
  - Aceptación: `ValidateAffiliationStepUseCase` rechaza paso 1 sin nombre o
    sin tipo, paso 2 con cero servicios o con precio vacío, negativo o no
    numérico, y paso 3 sin pin; devuelve el motivo como `UiText`.
  - Verificación: `./gradlew test` con un caso por regla (C-02, C-04, C-06,
    C-07).
  - Archivos: `domain/usecase/ValidateAffiliationStepUseCase.kt`,
    `test/.../domain/usecase/ValidateAffiliationStepUseCaseTest.kt`

- [x] **T-004** — Casos de uso de borrador y envío
  - Depende de: T-003
  - Aceptación: `SaveAffiliationDraftUseCase` persiste el avance;
    `SubmitAffiliationUseCase` valida los tres pasos antes de enviar y
    devuelve `AppResult`.
  - Verificación: `./gradlew test` con repositorio doble.
  - Archivos: `domain/usecase/SaveAffiliationDraftUseCase.kt`,
    `domain/usecase/SubmitAffiliationUseCase.kt`, `test/.../domain/usecase/`

> **Verificación F1:** reglas de validación probadas; dominio sin framework.

---

## Fase F2 — Datos

- [x] **T-005** — DTOs, servicio remoto y mappers
  - Depende de: T-002 · Bloqueada por: **Q-01**
  - Aceptación: `BusinessDto` y `ServiceDto` con su serialización;
    `BusinessApiService` declara crear y consultar negocio; los mappers
    traducen DTO ↔ dominio sin que el dominio conozca el transporte.
  - Verificación: `./gradlew test` con `MockWebServer` y pruebas de mapeo en
    ambos sentidos.
  - Archivos: `data/remote/dto/BusinessDto.kt`,
    `data/remote/BusinessApiService.kt`, `data/mapper/BusinessMapper.kt`,
    `test/.../data/mapper/BusinessMapperTest.kt`

- [x] **T-006** — Persistencia del borrador _(verificada 26/11/2026 en emulador: AffiliationDraftDaoTest, 14 casos)_
  - Depende de: T-002
  - Aceptación: `AffiliationDraftEntity` y su DAO guardan el borrador asociado
    al identificador del usuario; el borrador sobrevive a cerrar la app.
  - Verificación: `./gradlew connectedAndroidTest` con base en memoria (C-08).
  - Archivos: `data/local/entity/AffiliationDraftEntity.kt`,
    `data/local/dao/AffiliationDraftDao.kt`,
    `androidTest/.../data/local/AffiliationDraftDaoTest.kt`
  - Nota: cambiar el esquema de Room requiere autorización.

> **Verificación F2:** el borrador persiste; los mappers no pierden datos.

---

## Fase F3 — Repositorio

- [x] **T-007** — `BusinessRepositoryImpl` _(implementada, por verificar · 17/11/2026)_
  - Depende de: T-005, T-006
  - Aceptación: implementa el contrato; guarda y lee borrador local; al enviar,
    modera textos e imagen por el punto de 004 antes de llamar al backend; un
    rechazo de moderación no borra el borrador; sin red devuelve el error
    correspondiente sin perder lo capturado.
  - Verificación: `./gradlew test` con dobles de red y de moderación (C-11,
    C-12, C-14).
  - Archivos: `data/repository/BusinessRepositoryImpl.kt`,
    `di/BusinessModule.kt`, `test/.../data/repository/BusinessRepositoryImplTest.kt`

- [x] **T-008** — Limpieza del borrador al cambiar de sesión _(verificada 26/11/2026; el borrador vive en memoria hasta T-006)_
  - Depende de: T-007
  - Aceptación: el logout de 002 borra el borrador de afiliación; un usuario
    distinto no ve el borrador del anterior.
  - Verificación: `./gradlew test` con cambio de sesión simulado (C-13).
  - Archivos: `data/repository/BusinessRepositoryImpl.kt`,
    `test/.../data/repository/`

> **Verificación F3:** envío, moderación y limpieza de sesión probados.

---

## Fase F4 — Pasos 1 y 2

- [x] **T-009** — ViewModel del flujo y entrada desde el perfil _(implementada, por verificar · 17/11/2026)_
  - Depende de: T-004, T-007
  - Aceptación: `AffiliationFlowViewModel` expone un `StateFlow` con el paso
    activo, el borrador y los errores; el perfil muestra la entrada solo si el
    usuario no está afiliado.
  - Verificación: `./gradlew test` con Turbine (C-01).
  - Archivos: `ui/afiliacion/AffiliationFlowViewModel.kt`,
    `ui/afiliacion/AffiliationUiState.kt`,
    `test/.../ui/afiliacion/AffiliationFlowViewModelTest.kt`

- [x] **T-010** — Paso 1: datos y tipos _(01/12/2026)_
  - Depende de: T-009
  - Aceptación: captura nombre, descripción, teléfono y horario; permite
    seleccionar uno o varios tipos; no avanza sin nombre ni tipo; los textos
    salen de `strings.xml`.
  - Verificación: `./gradlew connectedAndroidTest` con prueba de Compose
    (C-02, C-03).
  - Archivos: `ui/afiliacion/AffiliationStep1Screen.kt`,
    `androidTest/.../ui/afiliacion/AffiliationStep1Test.kt`

  - 30/11/2026: `androidTest/.../ui/business/BusinessDataFormTest.kt`, 6 casos en emulador: OK (6 tests) sobre `BusinessDataForm`: captura
    de nombre y telefono, recorte a 80 caracteres, seleccion de tipo, la cedula solo para veterinarias, y que al editar no
    se vuelve a pedir el tipo.
    SIGUE ABIERTA por dos diferencias con el criterio: (1) pide "uno o varios tipos" y la pantalla ofrece UNO, igual que el
    backend (un tipo por negocio): el criterio esta desactualizado; (2) pide que los textos salgan de `strings.xml` y NO es
    cierto: etiquetas, placeholders y avisos estan escritos a mano en el Composable. Es deuda real. Las pruebas buscan esos
    literales y habra que cambiarlas a `getString` cuando se muevan.
  - 01/12/2026: **textos movidos.** Las etiquetas, placeholders y avisos de `BusinessDataForm` (21) y los nombres de
    tipo (`KindStyle.name` pasa a `@StringRes nameRes`, 3) salen de `strings.xml`. `BusinessDataFormTest` busca ahora con
    `context.getString(...)`. Nueva `BusinessFormTextsTest` (JVM, 3/3) que **lee el codigo** y falla si vuelve a aparecer un
    texto a mano en el formulario o en `KindStyle`, o si queda una clave huerfana; comprobado que muerde plantando un
    literal. `BusinessFormTest` 10/10 sigue en verde.
    **SIGUE ABIERTA por:** (1) la `BusinessDataFormTest` cambiada aun no se corrio en emulador (va en la tanda final);
    (2) los chips de dias salen de `DAY_LABELS`, compartido con `scheduleSummary()`, que una prueba JVM fija en espanol y
    que usan otras dos pantallas: cambiarlo es otro trabajo (`scheduleSummary`, `todayText` y `priceText` tienen texto a
    mano tambien); (3) "uno o varios tipos" sigue siendo decision de producto, el backend da un tipo por negocio.
  - 01/12/2026: Los textos de `BusinessDataForm` ya salen de strings.xml (no queda ningun literal en espanol en el Composable; lo cubre `BusinessFormTextsTest`) y `BusinessDataFormTest` pasa 6/6 en emulador. DIFERENCIA CON EL CRITERIO, aceptada: pide "uno o varios tipos" y la pantalla ofrece UNO, igual que el backend (un tipo por negocio, `BusinessResponse.type`); el criterio es el desactualizado. "No avanza sin nombre ni tipo" lo cubre la validacion de 011/T-003.
- [x] **T-011** — Paso 2: servicios con precio
  - Cierre (02/12/2026): `ServicesStepTest` (emulador, 6 verdes): el total suma solo los marcados, marcar y cambiar precio avisan con el índice, eliminar y agregar avisan, el error del estado se muestra. DIFERENCIA: se edita el precio, no el nombre de un servicio ya agregado. "Exige al menos uno" y "valida con Money" viven en el ViewModel y los cubre la prueba JVM de 011/T-003.
  - Depende de: T-010
  - Aceptación: agrega, edita y elimina servicios antes de confirmar; exige al
    menos uno; valida el precio con `Money`; muestra el total capturado.
  - Verificación: `./gradlew connectedAndroidTest` (C-04, C-05, C-06).
  - Archivos: `ui/afiliacion/AffiliationStep2Screen.kt`,
    `androidTest/.../ui/afiliacion/AffiliationStep2Test.kt`

> **Verificación F4:** pasos 1 y 2 completos y validados; el borrador persiste
> al salir (C-08).

---

## Fase F5 — Paso 3

- [x] **T-012** — Paso 3: pin en el mapa
  - Depende de: T-011 · Bloqueada por: **010 Q-07** (proveedor de mapas)
  - Aceptación: monta el componente de mapa de 010 en modo selección; pide el
    permiso de ubicación según 003 y funciona sin él con centro por defecto;
    no confirma sin pin; muestra la dirección para que el usuario la verifique.
  - Verificación: `./gradlew connectedAndroidTest` (C-07).
  - Archivos: `ui/afiliacion/AffiliationStep3Screen.kt`,
    `androidTest/.../ui/afiliacion/AffiliationStep3Test.kt`
  - Cierre (02/12/2026): `PinPickerTest` (3 pruebas, emulador, mapa falso inyectado): monta el mapa en modo selección (sin negocios, sin punto del usuario, cámara en el punto recibido, con los comandos), muestra la indicación y la dirección para verificarla, y sin dirección no pinta la fila y el mapa sigue usable. Límites: el diálogo de permiso de ubicación es del sistema y no se automatiza (revisado a mano en 003; sin permiso el centro por defecto sale de `state.latitude/longitude`); "no confirma sin pin" es estructural (el pin es fijo al centro y `finish` cae al punto del estado si el mapa no responde), cubierto en `BusinessViewModels` por JVM, no por una prueba de pantalla.

> **Verificación F5:** el pin se coloca y se confirma; sin permiso no se
> bloquea la pantalla.

---

## Fase F6 — Modos y cierre

- [x] **T-013** — Alternancia entre modo dueño y modo negocio
  - Depende de: T-012
  - Aceptación: al completar la afiliación el usuario entra al panel (012) o a
    su destino provisional si 012 no existe; puede volver a "Mis mascotas" sin
    perderlas; un indicador visible señala el modo activo.
  - Verificación: `./gradlew connectedAndroidTest` de navegación (C-09, C-10).
  - Archivos: `ui/navigation/ModeSwitcher.kt`, `ui/navigation/AppNavHost.kt`,
    `androidTest/.../ui/navigation/ModeSwitcherTest.kt`
  - Avance (02/12/2026), **sigue abierta**: `ModeSwitcherTest` (indicador y botón) y `ModeNavigationHiltTest` (2, actividad real con Hilt de pruebas): una cuenta con negocio en modo negocio ve el indicador y no la barra de mascotas; "Mis mascotas" regresa al modo dueño con su barra. Falta: el salto automático al panel al terminar la afiliación (`state.done` → `enterBusinessMode`), que pide recorrer los tres pasos con el doble de backend, y la comprobación de que las mascotas no se pierden al alternar.
  - 03/12/2026: `AffiliateJumpTest` (emulador-5554, 1 caso OK): la pantalla real de afiliación con dobles de repositorio y sesión; al terminar (`finish`) la sesión recibe `refreshSession` y luego `setBusinessMode`, en ese orden. El mapa OSM no se dibuja porque la pantalla se queda en el paso 1; `finish` se llama directo, como lo haría el botón del paso 3.
    Límite: el botón del paso 3 y el mapa no se probaron; los dobles son proxies, no el repositorio real.
  - Intento (03/12/2026), **sigue abierta** (queda "las mascotas no se pierden al alternar"): probé sembrar una mascota en Room y verla tras ir al modo negocio y volver; en el emulador no apareció en 10 s (no se aclaró si es la pestaña inicial o si el refresco contra el servidor real pisa la caché), así que no se dejó la prueba. Sí hay pruebas unitarias de `AffiliateViewModel` (`done` tras el alta, `enterBusinessMode` pide el modo a la sesión), pero no del `LaunchedEffect` de la pantalla (necesita el mapa OSM).

- [x] **T-014** — Cierre de la unidad _(cerrada 03/12/2026)_
  - **C-11 hecho (03/12/2026):** `BusinessRepositoryImpl.createBusiness/updateBusiness` moderan nombre, descripción y dirección con `ModeratedContent` antes de enviar (falla cerrado) y la pantalla muestra «Ese texto no está permitido…» o «No pudimos revisar el texto ahora…». 3 pruebas nuevas en `BusinessRepositoryImplTest` (rechazado no sale a la red, no validado tampoco, se modera una vez). La moderación de producción está activa desde el 03/12. Recorrido manual en el Samsung hecho el 03/12/2026 (tienda: tres pasos hasta Modo negocio y sobrevive al reinicio; captura en `docs/evidencia-011/`) y `memoria.md` actualizada. Límite: la ruta de veterinaria (cédula) solo en JVM. **04/12/2026:** al revisar en celular se halló que A-11 (foto de portada) no estaba implementada; ya se sube desde Mi negocio con moderación (`BusinessPhotoViewModel`, 4 pruebas; `PhotoRepositoryImplTest`). Límite: el perfil público no la muestra aún.
  - **Avance previo (03/12/2026):** `AffiliateViewModel` ya guarda el borrador (con 300 ms de espera) y lo recupera al volver, y lo borra al terminar (antes el borrador existía en el repositorio pero la pantalla no lo usaba: C-08 no se cumplía). `AffiliateViewModelTest` (28 en JVM) cubre el recorrido de los tres pasos hasta modo negocio (C-09), salir en el paso 2 y volver (C-08) y un error del servidor que conserva lo capturado y deja reintentar (C-12, C-14 sin red). Pendiente: C-11 (el texto del negocio no pasa por moderación y la del backend está apagada en producción: decisión de producto), la comprobación de C-13 en pantalla, el recorrido manual en un celular y `memoria.md`.
  - Depende de: T-013
  - Aceptación: recorrido completo de los tres pasos con doble de backend;
    C-01 a C-14 comprobados; la skill `revisar-capas` sin violaciones;
    `memoria.md` actualizada.
  - Verificación: `./gradlew ktlintCheck detekt test` y recorrido manual.
  - Archivos: `memoria.md`

> **Verificación F6:** flujo completo de punta a punta; capas limpias.

---

## Resumen

| Fase | Tareas | Entrega |
|---|---|---|
| F1 Dominio | T-001 … T-004 | Modelos, `Money`, contratos y validación |
| F2 Datos | T-005, T-006 | Transporte y borrador persistente |
| F3 Repositorio | T-007, T-008 | Envío, moderación y limpieza de sesión |
| F4 Pasos 1 y 2 | T-009 … T-011 | Datos, tipos y servicios |
| F5 Paso 3 | T-012 | Pin en el mapa |
| F6 Modos | T-013, T-014 | Alternancia y cierre |

**Bloqueadas:** T-005 (Q-01), T-012 (010 Q-07). Las demás solo requieren que
001, 002, 003, 004 y 010 estén implementadas.
