# Evidencia — cierre de la unidad 019 (IA generativa) · 03/12/2026
- Sin llaves de proveedor ni llamadas directas: ver `docs/revision-seguridad-016-017-019.md` (0 críticos, 0 altos).
- El aviso de privacidad declara el uso de IA y qué viaja: `legal_ai_*` (nuevo) y `assistant_consent_body`.
- Consentimiento antes de preguntar: `AssistantScreenTest` (7, emulador).
- **Límites:** C-09 (inspección del tráfico en vivo) se cubre por lectura de código (`AiApiService` solo usa el Retrofit de `BASE_URL`), no con un proxy; C-05 (que el resumen no invente) depende del proveedor y no se midió; la revisión legal la dio por hecha el responsable (03/12/2026).
