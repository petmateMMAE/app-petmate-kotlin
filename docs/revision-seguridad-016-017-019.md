# Revisión de seguridad — chat (016), ajustes/perfil (017) e IA (019) · 03/12/2026

Agente `security`, solo lectura sobre `app/src/main`. **Críticos: 0 · Altos: 0 · Medios: 3 · Bajos: 4.** No se auditaron dependencias contra CVE.

## 019 asistente de IA — sin hallazgos
Sin llaves de proveedor en el repo ni en `BuildConfig` (vigilado por `NoCloudKeysTest`, `NoEmbeddedSecretsTest` y gitleaks); solo llama al backend propio (`AiApiService`); el consentimiento se exige antes de preguntar (`AssistantViewModel.canAsk`, y el backend responde 403 sin él); el aviso de consentimiento declara qué viaja y qué no.

## Medios
1. **Aviso de privacidad in-app sin IA** → corregido: sección "Asistente de IA" en `legal_ai_*` y "Solo tú, salvo lo que decidas compartir".
2. **`FLAG_SECURE` solo en el QR del negocio y en la ficha** → sin cambiar: carnet, perfil, chat y asistente salen en capturas y miniaturas. Queda como decisión de producto.
3. **El chat y el carnet no se borran de Room al cerrar sesión** → sin cambiar, es diseño (offline-first; los datos se filtran por `ownerId`, otra cuenta no los ve, y el aviso de cerrar sesión lo dice). Con root o acceso forense siguen en `petmate.db` sin cifrar.

## Bajos
- `KEY_KNOWN_EMAIL`/`KEY_KNOWN_NAME` sobreviven al borrado de cuenta (cifrados).
- Caché de fotos de chat (Coil) no se limpia al cerrar sesión.
- Reenvío del chat sin `Idempotency-Key`: puede duplicar un mensaje.
- `BASE_URL` de debug en http (solo emulador).
