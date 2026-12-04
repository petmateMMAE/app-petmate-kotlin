# Revisión de seguridad de la unidad 013 (escáner QR) — 03/12/2026

Agente `security`, solo lectura. **0 críticos, 0 altos**, 1 media, 3 bajas, 3 informativas.

| # | Hallazgo | Severidad | Estado |
|---|---|---|---|
| 1 | La ficha clínica no tenía `FLAG_SECURE` (captura y miniatura de «Recientes») | media | **Corregido**: `SecureWindow()` en `FichaScreen` |
| 2 | Ficha y token quedan en memoria mientras la app está en segundo plano | baja | Abierto (solo memoria) |
| 3 | Si falla el refresco por permiso vencido (403/404), la ficha vieja seguía visible | baja | **Corregido** y probado (`ScanViewModelTest`) |
| 4 | `dashboard_attended` (Room) guarda nombre de mascota y hora; no se vació al cerrar sesión | baja | Abierto: confirmar que el logout usa `clearAllTables` |
| 5–7 | `isVet` en cliente (la defensa real es el servidor); 403 no distingue expirado/revocado; `rememberSaveable` solo guarda enums e ids | info | Sin acción |

Comprobado por lectura: C-04, C-06, C-07, C-08, C-12 (código), C-13 (código), C-15, entrada manual y cámara.
No comprobado: inspección real del almacenamiento en un dispositivo (C-12), búsqueda en logcat de un escaneo completo (C-13), C-01, C-02, C-03, C-05, C-11, C-14. No se revisaron dependencias.
