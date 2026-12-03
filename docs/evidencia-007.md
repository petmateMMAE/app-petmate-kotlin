# Evidencia — cierre de la unidad 007 (mis mascotas) · 03/12/2026

- **Capas** (`grep` sobre el árbol): `domain` sin imports de android/androidx/`ui`/`data` (0); `ui` sin imports de `data` (0) ni de room/retrofit/okhttp (0). No detecta dependencias indirectas.
- **Sin pantalla de verificación:** no existe ningún archivo de `app/src` con "verific" en la ruta.
- **Coil:** `coil-compose` 2.7.0 está en `gradle/libs.versions.toml`; la autorización (bajada de Coil 3.6.3 a 2.7.0 por compatibilidad con Compose) está registrada en `memoria.md`.
- **Pruebas de la unidad:** `PetsViewModelTest`, `PetFormViewModelTest`, `PetPhotoViewModelTest`, `PetHistoryViewModelTest`, `OfflineFirstPetRepositoryTest` (JVM) y `HealthFormsTest` (emulador 9/9); la alta de mascota con foto se verificó a mano en el Samsung.
- **Límite:** `ktlintCheck detekt test` se corre en el pipeline; aquí no se repitió el `revisar-capas` como skill, solo sus `grep`.
