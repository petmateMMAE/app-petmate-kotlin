# Auditoría QA — App móvil PetMate (Android)

> Respuestas a la sección 2 y 3 del documento **Prompts de evaluación v2 (18/nov/2026)**.
> Medido el 03/12/2026 sobre la rama `integra-pr` (CI verde en `d721f1c`; el de los commits posteriores se confirma en GitHub Actions). La parte del backend está en `docs/quality/auditoria-qa-backend.md` del repositorio del backend.
> Donde el dato es una estimación o no se comprobó, se dice.

## 1. Seguridad

| Pregunta | Respuesta |
|---|---|
| Porcentaje de seguridad (DevSecOps) | **Estimación: 80–85 %.** Es un juicio, no una medición. Sube por pipeline con secretos, SAST, dependencias, SBOM y Trivy bloqueantes; baja por lo que sigue abajo |
| OWASP Top 10 / Mobile Top 10 | **Cumple en lo revisado, sin certificación.** Auditoría de seguridad del 03/12/2026: **0 críticos, 0 altos**, 1 media, 1 media/baja y 4 bajas (ver abajo) |
| Vulnerabilidades críticas | **Ninguna abierta.** Sin secretos en el historial (212 commits, todas las ramas; gitleaks en CI). **Cerrados el 03/12/2026:** el job `release-build` ya no recibe los secretos de firma en pull requests; las 4 versiones literales del catálogo pasaron a `version.ref`. **Abiertos:** cuenta demo con correo y contraseña literales dentro del APK de release (media; la pantalla que la ofrece está apagada por defecto en release con `SHOW_DEMO_ACCOUNT=false`, pero las constantes siguen en el código; pendiente decidir si se mueve a `src/debug`); acciones de CI fijadas por etiqueta y no por SHA; `security-crypto` en alfa; esquema `petmate://` sin verificar (mitigado por validación estricta) |
| ¿Nivel banca / fintech? | **No.** Sin certificación, sin certificate pinning (decisión documentada), sin detección de root, sin segundo factor, sin auditoría externa de penetración |
| Herramientas en CI | gitleaks, CodeQL, mobsfscan (SAST móvil), análisis de dependencias, SBOM, Trivy, ktlint, detekt, Kover (cobertura por capa), `check-quality-gate`, `check-test-matrix`; un job de pruebas por clase (158 jobs en la corrida de referencia) |
| Herramientas en CD | Compilación `release` minificada (`isMinifyEnabled`, `isShrinkResources`, sin depuración), verificación con apkanalyzer, firma con secretos del repositorio, entrega a GitHub Release, prueba de humo. **Subida a Google Play: pendiente** (falta la llave de subida) |

Controles en la app: `EncryptedSharedPreferences` (AES256-GCM) para la sesión; `usesCleartextTraffic=false` (solo HTTPS); `allowBackup=false` con reglas de extracción vacías; `FileProvider` limitado a `cache/photos/`; componentes no exportados salvo el lanzador; `PendingIntent` inmutables; sin `Log.*` en producción; sin WebView.

## 2. Endpoints, pruebas y trazabilidad

| Pregunta | Respuesta |
|---|---|
| Endpoints consumidos | **75** declarados en los `*ApiService` (Retrofit). Incluyen auth, usuarios, mascotas, carnet, negocios, servicios, mapa, mensajes, consultas, asistente de IA, consentimiento del asistente y moderación |
| Agentes de IA | **5** en `.opencode/agents/`: arquitecto, dev-android, seguridad, spec-writer, tester |
| Skills | **4** en `.agents/skills/`: agregar-dependencia, crear-spec, nueva-pantalla, revisar-capas |
| MCP | **Ninguno** en el repositorio (no hay `.mcp.json`) |
| ¿Memoria.md? | **Sí**: `memoria.md` (decisiones y cierres por spec), más `constitution.md`, `docs/evidencia-*.md` y 20 specs en `specs/` con `task.md` |
| Pruebas unitarias | **1 236** métodos `@Test` en JVM (`app/src/test`); la última corrida completa de CI quedó en verde |
| Pruebas de seguridad | **21** métodos JVM en `security/` (manifiesto, respaldo, sin llaves de nube, sin secretos embebidos), más las de sesión cifrada y moderación fail-closed repartidas por capa |
| Pruebas de integración / instrumentadas | **408** métodos `@Test` en `androidTest` (Compose + Hilt + ActivityScenario); además `MockWebServer` en los repositorios y recorridos de punta a punta (`IdentityEndToEndTest`) |
| Otras pruebas | Arquitectura por capas (`ArchitectureLayersTest`), cobertura por capa con umbral (ViewModels 100 %), pruebas de navegación y deep links, accesibilidad en pantallas, precisión del clasificador (64 fotos, top-1 64 %, top-3 78 %), corrida manual en Samsung SM-S911U (03/12/2026) |

**Dónde faltan pruebas (honesto):**

| Flujo | Falta |
|---|---|
| Verificación de correo contra el backend real | Integración real: producción aún no tiene `pm-178` |
| Logout con baja de push en servidor (`PushRegistrar.unregister`) | Prueba con Firebase real; solo hay doble |
| Moderación de texto del negocio (011/T-014, C-11) | Ya hay moderación en producción, pero la app aún no la aplica a ese texto (diferido) |
| Datos de Room sin conexión | Con modo avión la sesión y el perfil persisten (probado en el Samsung); no se probó una lista de mascotas porque la cuenta demo no tiene |
| Correo real a un buzón | No probado de punta a punta |

## 3. Funciones de la app

| Pregunta | Respuesta |
|---|---|
| ¿Se valida la carga de imágenes? | **Sí.** Fotos de mascota y adjuntos del chat pasan por el flujo único `moderated(...)` (`domain/moderation`); **falla cerrado**: error, red caída o video dan "no validado" y no se publica. Usa la moderación del backend (Azure AI Content Safety), **activada en producción el 03/12/2026** (`MODERATION_API_URL`/`KEY` en la Container App, clave como secreto). Probado contra producción: texto normal aprobado, texto violento rechazado (Violence 4 de 4), foto normal aprobada. **No se probó el rechazo de una imagen inapropiada real** |
| ¿Se valida el texto? | **Sí** en chat y mascotas; **no** en el texto del negocio (diferido). Umbral: se rechaza desde severidad media (4 de 4); un insulto de severidad 2 pasa |
| ¿Eliminación de cuenta? | **Sí.** `DELETE users/me/delete` con la contraseña; el backend borra también los códigos de verificación |
| Permisos | `INTERNET`, `ACCESS_NETWORK_STATE`, ubicación (aproximada y precisa), `CAMERA`, `POST_NOTIFICATIONS`. Se piden al usar la función, no al arrancar; la app sigue funcionando en modo degradado si se niegan |
| ¿Persiste la sesión? | **Sí.** Probado con `IdentityEndToEndTest` (reinicio) y en el Samsung: la app reabre con sesión |
| Machine Learning | **Clasificador de razas en el teléfono**: EfficientNet-Lite0 int8 preentrenado (ImageNet) con LiteRT 1.4.2, sin enviar la foto a ningún servidor. **No se entrenó** en este proyecto |
| IA generativa | **Asistente de IA** (`assistant/ask`) en el backend, con consentimiento previo (`assistant-consent`) y aviso de privacidad. La app no ejecuta ningún modelo generativo local |
| ¿Logout consume un endpoint? | **Sí**: `POST auth/logout`; sin red borra lo local y deja la baja pendiente |
| Notificaciones push | **Sí**, Firebase Cloud Messaging. El token se registra tras el login y se borra al cerrar sesión; los avisos abren pantallas por enlace (`petmate://pet`, `chat`, `followup`, `map`). Probado con doble; no con Firebase real |

## 4. Pruebas de automatización con dispositivo físico (sección 3 del documento)

Con el teléfono conectado (`adb devices` debe mostrar el equipo), desde PowerShell en la raíz del proyecto:

```powershell
# Suite JVM (sin dispositivo)
./gradlew ktlintCheck detekt test :app:verificarCoberturaPorCapa

# Suite instrumentada en el dispositivo físico (NO usar connectedDebugAndroidTest: se queda sin memoria)
./gradlew :app:installDebug :app:installDebugAndroidTest
adb -s <SERIAL> shell am instrument --user 0 -w -r mx.petmate.app.test/mx.petmate.app.HiltTestRunner
```

Con más de un dispositivo hay que pasar `-s <SERIAL>`; `--user 0` hace falta en teléfonos con Carpeta Segura (Samsung). Detalle y motivo en `docs/COMO-ESCRIBIR-PRUEBAS.md`.
**Resultado (03/12/2026, Samsung SM-S911U, Android 16):** la suite instrumentada completa corrió de una sola vez: **OK (407 tests)**, 0 fallas. Antes de los arreglos de esa jornada fallaban 2 (un doble de prueba incompleto y una espera de escritura asíncrona) y un cierre de proceso cortaba la corrida en la prueba 139. La suite JVM y el CI corren aparte.
