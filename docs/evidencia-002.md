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

Sigue abierta: faltan la tabla C-01…C-17 en `memoria.md`, la prueba de que ni contraseñas ni tokens aparecen en los registros de una sesión completa (C-13) y la decisión del usuario sobre C-02/C-04 (verificación opcional o bloqueante, lo que exigiría que el backend guarde la marca).
