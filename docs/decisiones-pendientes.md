# Decisiones pendientes — estado real al 01/12/2026

Barrido de **todas** las preguntas que bloquean alguna tarea abierta, cruzadas contra el contrato
del backend (`backend-petmate-sdd-aspnetcore/openapi/openapi.json`, 76 rutas y 132 esquemas) y
contra las respuestas ya escritas en cada `spec.md`.

**Resultado: de 72 tareas marcadas como bloqueadas, 23 no lo están y 16 preguntas más las contesta
el contrato.**

> **Actualizado el 01/12/2026, segunda vuelta.** Adrián contestó las 7 que llevaban recomendación
> (sección C) y quedaron escritas en los `spec.md`. Se agregó el borrado de cuenta (017/Q-01
> corregida y Q-03) con un encargo concreto para la sesión de `ui/`, abajo.
>
> **Ya no queda ninguna pregunta de producto esperando a Adrián.** Lo que falta es: el número de
> versión de la app para la evaluación, quién guarda la copia de la llave, y dos URLs de Eduardo.

| Sección | Qué es | Tareas |
|---|---|---|
| A | Ya respondidas; solo falta quitar la marca | **23** |
| B | Las contesta el contrato del backend | **~18** |
| C | Necesitaban a Adrián | **0** — las 7 contestadas el 01/12 |
| D | Necesitan leer el código del backend | **2** (de 5; tres ya se leyeron) |
| E | De specs que no se están trabajando (018, 019) | 11 |

---

## ⚠️ Lo que hay que hacer hoy · borrado de cuenta

**Hallazgo del 01/12/2026.** `AccountScreens.kt` línea 128 dice, textual:

> "El backend todavia no tiene el endpoint de borrado, asi que al confirmar se explica como pedirlo
> (petmate.mx/eliminar-cuenta) en lugar de fingir que se borro."

Esa premisa es falsa: el backend tiene tres rutas de borrado (ver 017/Q-01 en la sección B). El
resultado es que al picar "Eliminar mi cuenta para siempre" la app no borra nada, muestra
`delete_pending` y manda al usuario a **una página que no existe**, porque el dominio `petmate.mx`
nunca se compró. El botón más delicado de la app miente dos veces.

Es el mismo patrón que causó el día perdido del 27/11: una tarea se declaró bloqueada por una
suposición sobre el backend, sin abrir el contrato que estaba en la carpeta de al lado.

### Ya está hecho (data/ y domain/)

| Archivo | Qué es |
|---|---|
| `data/remote/dto/AccountDto.kt` | `DeleteAccountRequestDto(password)` |
| `data/remote/AccountApiService.kt` | `DELETE users/me/delete`. Va con `@HTTP`, no `@DELETE`: Retrofit no acepta cuerpo en `@DELETE` |
| `data/repository/AccountRepositoryImpl.kt` | solo habla con el servidor: no borra nada local ni cierra la sesión |
| `domain/usecase/DeleteAccountUseCase.kt` | **el que manda el orden**: servidor → limpieza local → cerrar sesión |
| `di/AccountModule.kt` | el cableado de Hilt |
| `test/.../AccountRepositoryImplTest.kt` | 4 pruebas: manda la contraseña, 403, 429, contraseña vacía |
| `test/.../DeleteAccountUseCaseTest.kt` | 4 pruebas: orden correcto, 403, fallo del servidor, sin red |
| `.github/workflows/pipeline.yml` | jobs `baja-de-cuenta` y `orden-baja-de-cuenta` en la matriz |
| `values/strings.xml` (al final) | `delete_error_password`, `delete_error_throttled`, `delete_error_network`, `delete_done` |

### Falta, y es de la sesión de `ui/`

`AccountScreens.kt`, `DeleteAccountScreen`. Hoy el botón hace `showPending = true`. Debe:

1. Inyectar un ViewModel que llame **`DeleteAccountUseCase(password)`** — no el repositorio
   directo: el caso de uso es el que borra lo local y cierra la sesión en el orden correcto.
2. Repartir el resultado:
   - `Success` → mostrar `delete_done` y navegar a la bienvenida. La limpieza y el cierre de sesión
     ya los hizo el caso de uso; no hay que repetirlos.
   - `AppError.Server(403)` → `delete_error_password`. **No cerrar sesión**: la contraseña está mal,
     la sesión está bien.
   - `AppError.Server(429)` → `delete_error_throttled`.
   - `AppError.Network` / `Timeout` → `delete_error_network`.
   - `AppError.Validation` → marcar el campo vacío, sin llamar al servidor.
3. Borrar el bloque de `showPending` y dejar de usar la cadena `delete_pending`.
4. Borrar el comentario de las líneas 127-131, que es el que afirma lo que no es.

### Tres cadenas que apuntan a un dominio que no existe

`petmate.mx` **no resuelve** (no tiene DNS). La landing real es `petmatemx.netlify.app`, y **no
tiene páginas legales**: `/legal`, `/privacidad` y `/eliminar-cuenta` dan 404, y en el footer
"Privacidad · Términos · Cookies" son texto sin enlace. O sea que tampoco hay a dónde apuntar.

Necesitan **autorización de Adrián para editarse**, porque la regla en pie es solo agregar al final
de `strings.xml`, no reescribir. Con el borrado funcionando, ninguna de las tres necesita una URL:

| Línea | Cadena | Dice hoy | Propuesta |
|---|---|---|---|
| 192 | `legal_tip` | "también está en petmate.mx/legal para leerla sin la app" | "Última actualización: diciembre de 2026." El contenido legal ya está completo dentro de la app; la frase sobra |
| 200 | `legal_delete_body` | "…o pedirlo en petmate.mx/eliminar-cuenta. Borramos todo en un máximo de 30 días." | "Puedes borrarla desde Perfil → Eliminar mi cuenta. Se borra de inmediato y no se puede recuperar." |
| 214 | `delete_pending` | "El borrado desde la app todavía no está disponible…" | queda sin uso: se puede dejar la línea quieta y simplemente no referenciarla |

Ojo con el "máximo de 30 días": el backend borra **al instante** (017/Q-03). Prometer 30 días es
inexacto en los dos sentidos.

### Suelto, de menor urgencia

`app/build.gradle.kts:154` tiene `https://api.petmate.mx/api/v1/` como respaldo de
`BASE_URL_RELEASE` — un host que no existe. En la máquina de Adrián `local.properties` apunta a
Azure, así que compila bien; el respaldo solo muerde en un clon nuevo o en CI sin la variable, y lo
hace **en silencio**: sale un APK que no habla con nada y nada avisa. Valdría la pena que el build
falle en lugar de caer al respaldo, pero eso rompería builds a media sesión: mejor después de la
revisión.

---

## A · Tareas que ya no están bloqueadas

La pregunta tiene respuesta escrita en su propio `spec.md`. **Nadie quitó el "Bloqueada por".**
No hace falta preguntar nada: abrir la tarea y trabajarla.

| Spec / pregunta | Libera |
|---|---|
| 002/Q-02 | 002/T-012 |
| 002/Q-04 | 002/T-014 |
| 002/Q-09 | 002/T-012 |
| 002/Q-10 | 002/T-014 |
| 004/Q-01 | 004/T-002 |
| 009/Q-07 | 009/T-004 |
| 010/Q-03 | 010/T-008 |
| 010/Q-04 | 010/T-009 |
| 010/Q-05 | 010/T-004 |
| 012/Q-01 | 012/T-005 |
| 013/Q-04 | 013/T-009 |
| 014/Q-03 | 014/T-002, T-013 |
| 014/Q-04 | 014/T-005, T-013 |
| 015/Q-01 | 015/T-006 |
| 016/Q-02 | 016/T-004 |
| 017/Q-01 | 017/T-004, T-010 |
| 017/Q-02 | 017/T-007 |
| 017/Q-04 | 017/T-003, T-004 |
| 019/Q-01 | 019/T-003 |

---

## B · Respondidas por el contrato del backend

Leídas de `openapi.json` el 01/12/2026. **No hace falta preguntarle a nadie.**

### 008 — Carnet de salud

**Q-02 · ¿Catálogo de vacunas y desparasitantes, o texto libre?**
**Texto libre.** `VaccineResponse` tiene `name`, `batch`, `appliedBy`, `nextDoseOn`: ningún
identificador de catálogo. Igual en desparasitación.

**Q-03 · ¿En qué unidad se guarda el peso?**
**Kilogramos, y no hay otra.** El campo es `kilograms`, y la consulta lo recibe como `weightKg`.
*(La segunda mitad —gráfica o lista— es decisión de interfaz, va en la sección C.)*

**Q-05 · ¿Qué tipos de condición existen y se combinan?**
`AllergyResponse` trae `kind` y `status`. Una sola `kind` por registro, así que **no se combinan**
en un mismo renglón; una mascota sí puede tener varios registros. La app ya modela
`AllergyKind { Allergy, Condition }`, que coincide.

**Q-06 · ¿La dosis de la vacuna es texto libre o número con unidad?**
**La pregunta no aplica: el campo dosis no existe.** `VaccineResponse` tiene `id`, `petId`,
`appliedOn`, `name`, `batch`, `appliedBy`, `nextDoseOn`, `origin`, `createdAt`. No hay dónde
guardar una dosis. Mismo caso que 007/Q-06 (esterilizado): si la maqueta la pinta, es un desacuerdo
maqueta-contrato. **El formulario no debe ofrecerla.**

**Q-08 · ¿La próxima dosis se calcula o la escribe el usuario?**
**La escribe el usuario, y es opcional.** `nextDoseOn` llega en la petición y es nullable; el
servidor no la calcula.

**Q-10 · ¿Se puede registrar una vacuna sin veterinario o lugar?**
**Sí.** `appliedBy` es nullable.

### 009 — Compartir historial

**Q-04 · ¿Se puede revocar un QR antes de que expire?**
**No. No existe endpoint de revocación.** Las rutas de acceso son `access-grants/create`,
`pets/get-qr/{id}`, `pets/regenerate-qr/{id}`, `scans/resolve` y `scans/get-attended`: no hay
`revoke` ni `delete` de un permiso. El único recurso es **regenerar el QR de la mascota**.
⚠️ Esto cambia lo que la pantalla puede ofrecer: no prometas "revocar acceso" si no existe.

**Q-06 · ¿Cuántos QR vigentes puede tener una mascota?**
**Uno.** El QR es permanente por mascota (`get-qr/{id}`, en singular) y se reemplaza al regenerar.
Lo que sí puede haber en plural son los **permisos de acceso** (`access-grants`), cada uno con su
`expiresAt`. Son cosas distintas y conviene no confundirlas en la interfaz.

**Q-08 · ¿"Cualquier veterinaria" es cualquier negocio o solo veterinarias?**
**Cualquier negocio que escanee.** `AccessGrantResponse.businessId` es nullable, y ese nulo
significa justamente "sin negocio concreto". El backend no filtra por tipo al resolver el escaneo.
Si se quisiera solo veterinarias, es cambio de backend.

### 013 — Escáner QR

**Q-02 · ¿El backend filtra por tipo de negocio o devuelve todo?**
**Filtra el backend.** `businesses/get-nearby` acepta `latitude`, `longitude`, `radiusKm`,
**`types`**, `search`, `page` y `pageSize`. La pregunta decía "si devuelve todo, hay que
cambiarlo": no hay nada que cambiar.

### 014 — Consulta veterinaria

**Q-02 · ¿Crear un servicio durante la consulta usa otro endpoint?**
**El mismo.** Solo existe `services/create`.

**Q-05 · ¿La receta tiene catálogo de medicamentos?**
**Texto libre.** `MedicationRequest` es `name`, `dose`, `frequency`, `duration`, `instructions`,
todos texto.

### 015 — Seguimiento

**Q-03 · ¿La fecha de próxima revisión es obligatoria?**
**Puede quedar vacía.** `CreateFollowupRequest.nextReviewInDays` es nullable.

### 016 — Chat

**Q-04 · ¿Hay límite de tamaño o cantidad de fotos por mensaje?**
**Una foto por mensaje, máximo 1 MB.** El endpoint es `messages/send-photo`, en singular, y
`ImageRules` del backend fija 1 MB para la foto de chat (la de mascota es 2 MB y la de negocio
1 MB). Formatos: JPEG, PNG y WebP, reconocidos por bytes mágicos.

### 017 — Cuenta y privacidad

**Q-01 · ¿Cuál es la ruta de borrado y qué borra en cascada?**
**`DELETE /api/v1/users/me/delete` con `{ password }`.** La pregunta decía "espera a Miguel"; la
respuesta estaba en el contrato desde antes. Hay además un camino de dos pasos para la web, sin
sesión: `account-deletion/request` con `{ email }` y `account-deletion/confirm` con `{ token }`.

Códigos, documentados en `UsersController.DeleteMine`:

| Código | Qué significa | Qué debe hacer la app |
|---|---|---|
| 200 | borró la cuenta y todo lo que cuelga de ella | cerrar la sesión local y volver a la bienvenida |
| 400 | contraseña vacía, o campos de sobra en el cuerpo | no debería llegar: validar antes |
| 401 | el access token venció | `AuthorizedCaller` lo renueva y reintenta una vez |
| 403 | **contraseña incorrecta; no borró nada** | "esa no es tu contraseña", sesión intacta |
| 429 | bloqueo temporal, 5 intentos cada 15 min | "demasiados intentos, espera" |

El 403 es a propósito y está explicado en el código del backend: *"403 (no 401, para que la app no
lo confunda con una sesión vencida)"*. Si alguien lo mapea a 401, la app cierra la sesión del
usuario por escribir mal su contraseña.

Lo que borra en cascada lo demuestra una prueba de contrato del backend
(`AccountDeletionEndpointsTests`): se va la cuenta con todo lo suyo, y **no toca las cuentas de los
demás**. El intento se cuenta **antes** de verificar la contraseña, a propósito, para que una sesión
robada no pueda adivinarla desde este endpoint.

---

## C · Las que faltaban de Adrián — **CONTESTADAS el 01/12/2026**

Adrián dio el "va" a las siete que llevaban recomendación. Quedan escritas en el `spec.md` de cada
unidad, en su sección de preguntas resueltas, marcadas como **DECISIÓN DEL EQUIPO** para que no se
confundan con hallazgos del contrato. Las tareas que solo dependían de ellas están desmarcadas.

| # | Decisión | Escrita en |
|---|---|---|
| **001/Q-07** | **Una matriz por repositorio.** El requisito 11 pide aplicarla en cada repo, no un documento único, y las dos ya existen por separado. Un documento compartido lo actualizaría quien libere primero y se desincroniza. | `001/spec.md` ✅ |
| **006/Q-07** | **Esquema propio `petmate://<sección>/<id>`,** no enlaces HTTPS. El QR no contiene ninguna URL (`PetQr` es token + código de 8 letras), y los App Links piden un `assetlinks.json` en un dominio verificado que no se compró. Si algún día hay dominio, los App Links se agregan sin quitar el esquema. | `006/spec.md` ✅ |
| **012/Q-02** | **Fijo en 14 días,** el mismo umbral que 010. No configurable: dos umbrales para la misma idea obligan a sostener dos constantes y alguien cambia solo una. | `012/spec.md` ✅ |
| **012/Q-05** | **Lo calcula el backend.** `FollowupResponse` ya trae `isOverdue`. Recalcularlo en el teléfono son dos criterios que pueden no coincidir: basta un reloj corrido para que el panel y el aviso digan cosas distintas del mismo seguimiento. | `012/spec.md` ✅ |
| **017/Q-07** | **Se quita el contador de visitas.** No hay endpoint ni nada equivalente; lo único que el backend registra son escaneos de QR, que es otra cosa. Un número inventado en una app de datos de salud es peor que un hueco. | `017/spec.md` ✅ |
| **008/Q-03** (2ª mitad) | **Lista, no gráfica.** Con dos o tres pesos una gráfica no dice nada. | ⚠️ **falta: spec de Eduardo** |
| **013/Q-05** | **Un tipo por negocio, se queda así.** El contrato da un solo `type` por negocio, así que el caso de varios tipos no existe hoy. | ⚠️ **falta: spec de Eduardo** |

**Las dos últimas no las escribí yo**: 008 y 013 son de Eduardo y no entro a sus specs. Que las
copie él a su sección de resueltas y desmarque sus tareas, o que me dé permiso de entrar.

### Lo que sigue faltando, y es solo de Adrián

| # | Pregunta | Nota |
|---|---|---|
| **001/Q-07** (cola) | La matriz del backend declara que `1.0.0` es la versión de la evaluación del 2 de diciembre. La app va en `0.2.0`, versionCode 3. ¿Sube la app también a `1.0.0`? | Una línea en `app/build.gradle.kts`. Es el número que se ve en la evaluación. |
| **001/Q-09** | ¿Qué cuenta de Play Console, track y service account? | Ya contestada por Eduardo el 01/12; escrita en `001/spec.md`. |
| **020/Q-04** | ¿La landing estará publicada con la política de privacidad? | **Contestada por Eduardo el 01/12:** ya está publicada en `petmatemx.netlify.app` y Play la aceptó. Pero ojo: esa landing **no tiene página de privacidad** — el footer dice "Privacidad · Términos · Cookies" y las tres son texto sin enlace. Falta la URL exacta que Eduardo declaró en Play. |
| **020/Q-06** | ¿Quién resguarda la copia de la llave de firma? | **Medio contestada:** la llave existe desde el 05/11 (`petmate-upload.jks`, alias `upload`). Con Play App Signing, perder la de subida es recuperable. Falta decidir **quién guarda la copia**. |
| **020/Q-07** | ¿Producción abierta o limitada a México? | **Contestada por Eduardo el 01/12: limitada a México** para la primera publicación. |

**Nota sobre 002/Q-07 y 017/Q-02 (URL del aviso de privacidad):** son la misma pregunta en dos
specs. 017/Q-02 ya está respondida; conviene copiar esa respuesta a 002/Q-07 en vez de contestarla
otra vez.

---

## D · Necesitan leer el código del backend, no el contrato

El `openapi.json` describe la forma de los datos, no el comportamiento. Estas se contestan abriendo
el código en `backend-petmate-sdd-aspnetcore/src/`:

**Tres ya se resolvieron** leyendo el código el 01/12/2026:

- **017/Q-03 RESUELTA — no hay periodo de gracia: el borrado es inmediato.**
  `DeleteAccountHandler` llama `await eraser.Erase(user.Id)` y devuelve éxito; no programa nada ni
  marca la cuenta para después. Una prueba de contrato del backend lo confirma: después del 200, el
  perfil, el refresh token y el login responden 401. **Consecuencia para la app:** las cadenas que
  prometen "borramos todo en un máximo de 30 días" ya no son ciertas. Es instantáneo, lo cual es
  mejor, pero hay que decirlo bien.

- **009/Q-05 RESUELTA — el QR anterior muere de inmediato.** `Qr = PetQr.Generate()` **reemplaza**
  el valor; no conviven dos. Junto con Q-04 (no hay revocación), esto deja una sola forma de cortar
  un acceso: regenerar el QR, que invalida todo de golpe. La pantalla debe decirlo con esas
  palabras, porque no es "revocar a este negocio", es "invalidar para todos".
- **002/Q-08 RESUELTA — es por token, no por código de 6 dígitos.** `ResetPasswordRequest` es
  `{ token, newPassword }`, y **cambia la contraseña**, no solo restablece la sesión. Una pantalla
  de "escribe los 6 dígitos" no aplica: el token llega por enlace.

Quedan dos:

| # | Pregunta | Dónde buscar |
|---|---|---|
| 002/Q-03 | Duración del token, intentos y reenvío | el handler de `auth/forgot-password` |
| 015/Q-02 | ¿La alerta la dispara el backend al cambiar el estado? | el handler de `followups/update` |

---

## E · De specs que no se están trabajando

11 tareas bloqueadas en **018 (ML de raza)** y **019 (IA generativa)**. Adrián indicó el 27/11 no
trabajar esas specs. No se analizaron.

---

## Cómo se hizo esto, por si hay que repetirlo

1. Recorrer cada `task.md`, juntar las tareas `- [ ]` con `Bloqueada por: **Q-XX**`.
2. Para cada una, buscar en su `spec.md` si ya hay una línea que diga "resuelta".
   ⚠️ **Cada spec lo escribe distinto**: `**Q-02 RESUELTA**`, `Q-02 **Resuelta:**`,
   `Q-04 RESUELTA 27/11/2026`. Una búsqueda que solo acepte un formato cuenta de menos —
   la primera versión de este barrido se perdió 4 tareas por eso.
3. Lo que quede sin respuesta, buscarlo en `openapi.json` **antes** de dárselo a Adrián.
