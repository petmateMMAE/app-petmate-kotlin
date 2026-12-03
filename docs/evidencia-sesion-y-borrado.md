# Evidencia: registro, cierre de sesión y eliminación de cuenta (Samsung SM-S911U, Android 17, 03/12/2026)

Prueba manual con APK debug, cuenta temporal creada en la app y borrada al final.

| Paso | Resultado |
|---|---|
| Crear cuenta desde «Crear cuenta gratis» (nombre, correo, contraseña, aceptar términos) | Entra al mapa con sesión |
| Perfil → Cerrar sesión → confirmar | Vuelve a la bienvenida; tras matar y reabrir la app sigue sin sesión |
| Entrar de nuevo con el correo y la contraseña | Entra al mapa |
| Perfil → Eliminar mi cuenta, contraseña incorrecta + confirmar | «Esa no es tu contraseña», no borra |
| Contraseña correcta + «Sí, eliminar para siempre» | Vuelve a la bienvenida |
| Servidor: `POST /api/v1/auth/login` con esa cuenta | 401 «Credenciales inválidas» |

Cubre 002/T-010 (logout local-first) y la pantalla de borrado de 017. Límites: no se midió el borrado en cascada de mascotas y QR (la cuenta no tenía datos); no se probó con cuenta de negocio; el 401 confirma que la cuenta no existe, no que cada colección quedó vacía.

Nota: la bienvenida real muestra «Probar sin cuenta»; es deliberado (decisión del 03/12/2026) y 002/T-011 queda cerrada con el criterio ajustado.
