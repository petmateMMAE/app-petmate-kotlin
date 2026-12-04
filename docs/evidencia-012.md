# Evidencia — cierre de la unidad 012 (panel del afiliado) · 03/12/2026

- **Sin conexión (C-11):** `DashboardRepositoryImplTest` · `un error de red no borra lo guardado y se reporta`; el panel se lee de Room (`sin datos locales y con red exitosa el panel queda guardado`).
- **Servidor lento (C-12):** `DashboardRepositoryImplTest` · `con el servidor colgado el panel guardado se lee al instante` (el refresco queda suspendido y la lectura local no avanza el reloj virtual). Límite: es tiempo virtual, no se midió 1 s en el teléfono.
- **Botón central al escáner (C-14):** `ModeNavigationHiltTest` · `el_boton_central_del_panel_abre_el_escaner` (3/3 en emulador, actividad real con Hilt).
- **Capas:** `grep` sobre el árbol: `domain` sin android/ui/data (0), `ui` sin `data` (0).
- **Aviso de "pueden estar desactualizados":** `DashboardFreshnessViewModelTest` y `StaleNoticeTest` (emulador 2/2).
