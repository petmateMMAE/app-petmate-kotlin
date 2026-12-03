# Evidencia 002 — verificación de correo (T-003, T-013) y estado de T-018

Fecha: 03/12/2026. Backend: pm-178 (`POST users/me/resend-verification`, `POST users/me/verify-email`), PR abierto en el repositorio del backend.

## Qué se probó

| Prueba | Dónde | Resultado |
|---|---|---|
| `VerificationTest` (11) | JVM: repositorio con servidor simulado (ruta, token, cuerpo `{code}`, 400, 429), casos de uso (código mal formado no sale a la red) y ViewModel | 11/11 |
| `VerificationScreenTest` (3) | Emulador (Medium_Phone, API 27): código correcto → «verificado»; incorrecto/vencido → error y sigue usable; reenviar → aviso y límite 429 | 3/3 |
| `IdentityEndToEndTest` (1) | JVM: alta → reenvío y verificación → logout → login → reinicio, con los repositorios reales y servidor simulado | 1/1 |
| ktlint, detekt, cobertura por capa | `./gradlew ktlintCheck detekt :app:verificarCoberturaPorCapa` | verde (ViewModels 100 %) |

## Decisiones y límites (honestos)

- **La verificación no condiciona la sesión.** El backend (pm-178) devuelve 200 y consume el código, pero no guarda una marca «verificado» ni bloquea el login. La pantalla está en Perfil → «Verificar mi correo»; el alta abre sesión directamente. Por eso C-02 («el alta no abre sesión todavía») y la parte de C-04 «el código correcto activa la sesión» **no se cumplen tal como están escritos**: el código incorrecto no cambia nada y el correcto solo muestra el estado.
- **Sin temporizador.** El servidor no devuelve tiempos (Q-03); la app muestra el aviso cuando llega el 429 y no inventa una cuenta regresiva.
- La entrega real del correo a un buzón no se ha probado de punta a punta; en modo `USE_FAKE_BACKEND` solo sirve el código 123456.
- No se midió contra el backend desplegado: el PR pm-178 sigue abierto.

## T-018

Cerrada el 03/12/2026 con límites (tabla en `memoria.md`). Quedaban:  la tabla C-01…C-17 en `memoria.md`, la prueba de que ni contraseñas ni tokens aparecen en los registros de una sesión completa (C-13) y la decisión del usuario sobre C-02/C-04 (verificación opcional o bloqueante, lo que exigiría que el backend guarde la marca).

## Corrida en celular real (03/12/2026, Samsung SM-S911U, build debug contra el backend de producción)
- Login con cuenta demo real: entra y muestra Mascotas (vacío), Mapa con teselas, Avisos y Perfil.
- Modo oscuro ↔ claro desde Perfil: ambos se ven correctos (001 C-14).
- Perfil → «Verificar mi correo» abre la pantalla; «Enviarme otro código» contra producción muestra «No pudimos verificar el correo. Inténtalo de nuevo.» y la pantalla sigue usable. Esperado: producción aún no tiene pm-178.
- Modo avión (`cmd connectivity airplane-mode enable`, icono visible en la barra): la app reabre con sesión y muestra el mapa con las teselas ya guardadas, sin cerrarse (001 C-12). Con la lista de mascotas vacía no se pudo ver un dato guardado de Room.
- **Logcat de una sesión completa (002 C-13):** con el logcat limpio se hizo inicio → login con la cuenta demo → Mascotas → Perfil. En las 8 732 líneas capturadas no aparece ningún `Bearer`/`Authorization`, ningún JWT (`eyJ`) ni `refreshToken`; la única aparición de la contraseña es el propio `adbd` registrando mi comando `input text`, no la app.
- **Sesión sin red (001 C-12, 002 C-15):** con modo avión y la app cerrada por completo, al reabrir entra directo con sesión (mapa) y Perfil muestra «Usuario Demo / demo@petmate.mx» desde el almacenamiento local. Sigue sin probarse un dato de Room (la cuenta demo no tiene mascotas y no se creó una para no ensuciar producción).
