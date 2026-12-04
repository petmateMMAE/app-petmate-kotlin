# Ficha de Google Play — PetMate (020/T-004)

> Borrador listo para pegar en Play Console. Redactado el 03/12/2026. Primera publicación **solo en México** (acuerdo del 01/12/2026).
> Todo lo de esta ficha está listo para pegar en Play Console.

## Identidad

| Campo | Valor |
|---|---|
| Nombre de la app (máx. 30) | **PetMate** |
| Identificador (`applicationId`) | `mx.petmate.app` |
| Idioma predeterminado | Español (México) |
| Tipo | Aplicación |
| Categoría | **Estilo de vida** (alternativa: Mascotas no existe como categoría propia en Play; no usar «Salud») |
| Etiquetas sugeridas | Mascotas, Carnet de vacunación, Veterinarias |
| Precio | Gratis, sin compras dentro de la app, sin anuncios |
| Política de privacidad | https://petmatemx.netlify.app/legal/aviso-privacidad-simplificado |
| Términos y condiciones | https://petmatemx.netlify.app/legal/terminos-condiciones |
| Correo de contacto | adrianadonaigarciajimenez171@gmail.com (lo indicó el responsable el 03/12/2026; Play lo muestra al público en la ficha) |

## Descripción corta (máx. 80)

> El carnet de salud de tu mascota, siempre en tu celular.

(55 caracteres)

## Descripción larga (máx. 4000)

```
PetMate guarda el carnet de salud de tu perro o gato en tu celular, para que nunca pierdas un papel.

QUÉ PUEDES HACER
• Crear el perfil de tu mascota con su especie, raza y fecha de nacimiento.
• Llevar su carnet: vacunas, desparasitaciones, peso y alergias, con la fecha de la próxima dosis.
• Recibir avisos cuando se acerca una vacuna o un tratamiento.
• Mostrar su código QR en la veterinaria para que registren una consulta, y revisar después el historial y el seguimiento del tratamiento.
• Compartir el historial de tu mascota con quien tú decidas.
• Encontrar veterinarias, tiendas y estéticas cercanas en el mapa.
• Hablar con tu veterinaria desde el chat.
• Proponer la raza de tu mascota a partir de una foto: el análisis se hace en tu teléfono y la foto no se envía a ningún servidor para eso.
• Preguntarle al asistente de IA sobre el carnet de tu mascota, solo si das tu consentimiento antes.

¿TIENES UN NEGOCIO PARA MASCOTAS?
Afíliate gratis, aparece en el mapa y atiende a tus clientes: registra vacunas, consultas y seguimientos desde tu panel.

TUS DATOS
• Tú decides qué guardas. Puedes eliminar tu cuenta desde la app.
• Tu sesión se guarda cifrada en el teléfono y la app solo se comunica por conexión segura (HTTPS).
• Las fotos y los textos que subes se revisan automáticamente para evitar contenido inapropiado.
• PetMate no sustituye a un veterinario. La información de la app y del asistente es de apoyo; ante una duda de salud, consulta a un profesional.

Disponible por ahora solo en México.
```

> Antes de publicar, quitar o ajustar cualquier función de la lista que no esté activa en la versión que se suba. El asistente de IA y la moderación dependen de que el backend las tenga encendidas (hoy lo están).

## Gráficos

| Elemento | Requisito de Play | Estado |
|---|---|---|
| Icono de la app | PNG 512×512, máx. 1 MB | **Listo**: `docs/play-assets/icono-512.png` (512×512, 117 KB) |
| Gráfico de funciones | 1024×500 | **Listo**: `docs/play-assets/grafico-funciones-1024x500.png` |
| Capturas de teléfono | Mínimo 2, máx. 8; 16:9 a 9:16, lado menor ≥ 320 px | **Listas (3)**: `docs/play-assets/capturas/` (900×1600): bienvenida, carnet y mapa |
| Capturas de tablet 7"/10" | Solo si la app se declara compatible con tablet | No requeridas para teléfono |

## Revisión contra la aceptación de T-004

- Título, descripción corta y larga: **hechos** (arriba).
- Categoría: **propuesta**; correo de contacto: **definido**.
- Icono, gráfico de funciones y 3 capturas: **entregados** (`docs/play-assets/`). Las capturas son composiciones de diseño con el teléfono dentro, no capturas crudas de pantalla; Play lo acepta si reflejan la app.
- Verificación (C-05, «la ficha no muestra elementos pendientes en la consola»): **solo se comprueba en Play Console**, por quien la envíe.
