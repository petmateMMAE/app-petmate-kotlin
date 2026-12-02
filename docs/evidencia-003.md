# Evidencia — Unidad 003 · Permisos

> Fecha: 17/11/2026 · Estado: **escrita, pendiente de verificar en dispositivo**

## 1. Decisiones tomadas en las preguntas abiertas

| Pregunta | Decisión | Por qué |
|---|---|---|
| Q-01 ¿Precisa o aproximada? | Se piden las dos; con la aproximada basta | El sistema deja elegir al usuario desde API 31 y ordenar por cercanía funciona con cualquiera |
| Q-02 Formato del código manual | 8 caracteres alfanuméricos | Es el que ya valida `ScanViewModel.resolve` |
| Q-03 ¿Cuándo se piden notificaciones? | Solo al activarlas en 006 o 017 | R-01; queda listo `NotificationFallback` para esas pantallas |
| Q-05 ¿Selector de fotos o permiso clásico? | Selector de fotos del sistema en todas las versiones | En API 24–29 llega por Google Play Services; no se declara `READ_MEDIA_IMAGES` ni `READ_EXTERNAL_STORAGE` (R-14) |
| Q-04 y Q-06 | **Abiertas** | Los textos están en `strings.xml` para que el equipo o el profesor los aprueben; no se registra nada en analítica |

## 2. Criterios de éxito

| Criterio | Cómo se cumple | Prueba |
|---|---|---|
| C-01 Nada se pide al arrancar | El mapa llama `requestLocation(false)` al entrar; los permisos solo se piden al tocar un botón | Revisión de `MapScreen` y `ScannerScreen` |
| C-02 Explicación antes del sistema | `rememberPermissionRequest` siempre pasa por `PermissionRationale` | `PermissionRationaleTest` |
| C-03 Sin ubicación | El mapa abre en el centro por defecto; `LocationFallback` | `PermissionMatrixTest` |
| C-04 Sin cámara | Aviso `CameraFallback` sobre la captura manual del código | `PermissionMatrixTest` |
| C-05 Sin fotos | `PhotoFallback` con iniciales y reintento | `PermissionMatrixTest`, `PhotoFallbackInitialsTest` |
| C-06 Sin notificaciones | `NotificationFallback` dentro de la app | `PermissionMatrixTest` |
| C-07 Segunda negativa → ajustes | `PermissionFlow.MAX_SYSTEM_DIALOGS = 2` | `PermissionFlowTest` |
| C-08 Volver de ajustes | `LifecycleResumeEffect` relee y activa sin reiniciar | `PermissionFlowTest` (lógica) y `AppSettingsLauncherTest` (el intent, en emulador) |
| C-09 Rotación | El estado del flujo se guarda con `rememberSaveable` | `PermissionRationaleTest` (`StateRestorationTester`) |
| C-10 Sin literales en `ui/` | `grep -rn 'Manifest.permission' app/src/main/java/mx/petmate/app/ui` no encuentra nada | `grep` |

## 3. Manifiesto (R-14)

| Permiso | Origen | Lo usa |
|---|---|---|
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | `AndroidManifest.xml` | Mapa, afiliación, mi negocio |
| `CAMERA` | `AndroidManifest.xml`, con `uses-feature required="false"` | Escáner de QR |
| `POST_NOTIFICATIONS` | `AndroidManifest.xml` | Ajustes y 006 |

Los dos últimos se corrigieron el 27/11/2026 (T-002): `POST_NOTIFICATIONS` no estaba declarado, así
que en Android 13+ se negaba en silencio y **encender notificaciones no podía funcionar**; `CAMERA`
solo llegaba por una dependencia transitiva. `INTERNET` y `ACCESS_NETWORK_STATE` siguen en el
manifiesto y no en el catálogo, y es correcto: son permisos normales, no de ejecución.

**Las fotos no están en el manifiesto a propósito.** `PermissionCatalog` declara `Photos` con
`needsSystemDialog = false` y `AndroidPermissionGateway.systemPermissions` devuelve lista vacía: el
Photo Picker moderno no pide permiso. Declarar `READ_MEDIA_IMAGES` sería pedir acceso a toda la
galería para no usarlo.

## 4. Verificación ejecutada (30/11/2026)

Las instrumentadas se corrieron en el emulador `Medium_Phone` con
`adb shell am instrument`, no con `connectedAndroidTest` (revienta por memoria con varias
sesiones compilando).

| Clase | Pruebas | Resultado |
|---|---|---|
| `PermissionRationaleTest` | 3 | OK |
| `LocationFallbackTest` | 4 | OK |
| `CameraPhotoFallbackTest` | 4 | OK |
| `NotificationFallbackTest` | 4 | OK |
| `PermissionFlowRotationTest` | 4 | OK |
| `PermissionMatrixTest` | 6 | OK |
| `AppSettingsLauncherTest` | 4 | OK |
| `AndroidPermissionGatewayTest` | — | OK (27/11/2026) |

**29 pruebas instrumentadas en verde.** `lintDebug` sin errores y la suite JVM completa en verde.

## 5. Lo que falta

- Aprobación de los textos (Q-04) y decisión de analítica (Q-06): son del equipo, no de código.
- La **negativa permanente en API 30+** no se ejercita automáticamente: el diálogo del sistema no
  se puede simular desde una prueba de interfaz. La lógica está cubierta en
  `PermissionFlowTest` (`camino permanente ofrece ajustes desde la primera negativa`), pero el
  comportamiento real del diálogo sigue pidiendo una pasada a mano en un teléfono.
- Abrir la pantalla de ajustes de verdad tampoco se automatiza: deja los ajustes del sistema
  encima de la app y la siguiente prueba empieza contra una pantalla ajena. Se comprueba que el
  intent es el correcto y que el sistema lo resuelve, que es lo que decide el resultado.
