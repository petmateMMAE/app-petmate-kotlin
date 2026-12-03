# Evidencia — cierre de las unidades 004 (moderación) y 006 (notificaciones) · 03/12/2026

Capas (`revisar-capas`, tres `grep` sobre el árbol integrado): `domain` sin imports de android/room/retrofit/okhttp/compose (0), `ui` sin imports de `data` (0), `domain` sin imports de `data`/`ui` (0). El `grep` no detecta dependencias indirectas.

## 004
- Cliente: texto (`moderation/check-text`) e imagen (`moderation/check-image`, multipart, hasta 4 MB) con `MockWebServer` en `RemoteModerationGatewayTest`: aprobado, rechazado sin categoría, 503/400/vacío → `NotValidated`, imagen rechazada o sin servicio no se aprueba, más de 4 MB no se manda. **Video**: fuera de alcance (T-007) y devuelve `NotValidated` (fail-closed). La app no contiene llaves de Azure.
- Sin contenido en registros: `ModerationAuditLogger` solo escribe tipo, resultado y duración con un id opaco (`ModerationAuditLoggerTest`). Mensaje único: `ModerationVerdict` (T-003).
- Producción (backend): rechaza groserías en español antes de Azure; verificado en vivo el 03/12.

## 006
- `PushMatrixTest` (nuevo): cada categoría encendida se muestra con su id; cada una apagada se calla salvo seguridad; payloads inválidos (sin categoría, vacía, desconocida, intento de inyección) nunca se muestran; duplicados por `eventKey` se ignoran; enlaces `petmate://` a su pantalla y lo raro al mapa.
- Ningún payload lleva datos clínicos: `NotificationPresenterTest` (el texto sale de `strings.xml`, el esquema solo permite tres claves técnicas, las clínicas no).
- El token se registra y se borra con la sesión: `PushRegistrarTest`, `SessionPushObserverTest`.
- Permiso denegado: `NotificationFallbackTest` (instrumentada, pasó 384/384 en el Samsung el 03/12).
- **Límite:** la entrega real de un push por FCM a un teléfono no se probó (solo el doble de datos); los deep links se probaron abriendo `petmate://` con `adb` en el Samsung.
