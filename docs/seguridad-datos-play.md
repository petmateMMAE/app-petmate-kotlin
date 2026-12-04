# Formulario de seguridad de datos de Google Play — PetMate (020/T-005)

> Borrador para responder el formulario «Seguridad de los datos» de Play Console. Redactado el 03/12/2026 a partir del código de la app (`AndroidManifest.xml`, `*ApiService`) y del backend (`PetAssistantContext`, moderación). Revisión cruzada contra las specs **002, 007, 008, 014 y 019** (y 003, 006, 010, 016, 017 donde tocan datos).
> Una declaración incompleta sobre datos de salud puede suspender la cuenta (G-04). Si algo cambia en el código, este documento se actualiza **antes** de enviar.

## Respuestas generales

| Pregunta de Play | Respuesta |
|---|---|
| ¿La app recopila o comparte datos de usuario requeridos? | **Sí** |
| ¿Todos los datos se cifran en tránsito? | **Sí** (HTTPS; `usesCleartextTraffic=false`) |
| ¿Ofreces una forma de solicitar que se eliminen los datos? | **Sí**: «Eliminar cuenta» dentro de la app (`DELETE users/me/delete`, pide la contraseña). Los carnets de mascotas compartidas con otros no se borran (spec 017) |
| ¿Sigues las políticas de Familias? | No aplica (no está dirigida a niños) |
| URL de política de privacidad | https://petmatemx.netlify.app/legal/aviso-privacidad-simplificado |

## Datos que recopila la app

«Compartido» en Play significa enviado a un **tercero**. Los procesadores que actúan por cuenta del responsable (Azure, MongoDB Atlas, Firebase) **no cuentan como compartir** si solo procesan para PetMate; aun así se anotan abajo para que quien envíe el formulario decida con la guía de Play.

| Categoría de Play | Dato | Spec | Obligatorio | Finalidad | ¿Se comparte? |
|---|---|---|---|---|---|
| Información personal | **Nombre** | 002 | Sí | Funcionalidad de la app, cuenta | No |
| Información personal | **Dirección de correo** | 002 | Sí | Cuenta, verificación y recuperación de contraseña | No |
| Información personal | **Contraseña** | 002 | Sí | Autenticación (en el servidor solo se guarda un hash Argon2id) | No |
| Información personal | **Número de teléfono** (solo negocios) | 011 | Solo si se afilia | Mostrarlo en el perfil público del negocio | **Sí, a otros usuarios** (es público por diseño) |
| Información personal | **Dirección** (solo negocios) | 011 | Solo si se afilia | Perfil público del negocio y mapa | **Sí, a otros usuarios** (público) |
| Ubicación | **Ubicación aproximada y precisa** | 003, 010 | **No** (opcional; la app funciona sin ella) | Mostrar negocios cercanos. La consulta usa la posición; no se guarda un historial de ubicaciones del usuario | No |
| Ubicación | Ubicación del **negocio** (coordenadas) | 011 | Solo si se afilia | Pin en el mapa público | Sí, a otros usuarios (público) |
| Salud y estado físico | **Datos de salud de la mascota**: vacunas, desparasitaciones, peso, alergias y condiciones, consultas y seguimientos | 008, 014, 015 | Sí para usar el carnet | Funcionalidad de la app | **Con quien el dueño decide** (veterinaria por QR, historial compartido; 009, 013) y con el **proveedor de IA** si el dueño da consentimiento (ver abajo) |
| Fotos y videos | **Fotos** (mascota, adjuntos del chat, foto del negocio) | 007, 016, 011 | No | Funcionalidad de la app. Se revisan con un servicio de moderación antes de publicarse | La foto de mascota es **privada**; la del negocio es pública |
| Mensajes | **Mensajes dentro de la app** (chat con la veterinaria) | 016 | No | Funcionalidad de la app; el texto se modera antes de enviarse | Con el otro participante del chat |
| Actividad en la app | Consultas y registros que crea el usuario | 014 | — | Funcionalidad | Según arriba |
| Identificadores | **Token de notificaciones (FCM)** | 006 | Sí, si activa avisos | Notificaciones. Se registra al iniciar sesión y se borra al cerrar sesión | Firebase Cloud Messaging (Google) como procesador |
| Información y rendimiento de la app | Registros de fallos o rendimiento | — | — | **La app no incluye SDK de fallos ni analítica** (Q-06, analítica sin decidir). Si se agrega, actualizar este formulario | — |

### Datos que **no** se recopilan

Contactos, calendario, archivos y documentos, audio, historial de navegación, identificadores publicitarios, información financiera, SMS o llamadas, datos de salud **del usuario** (los de salud son de la mascota). No hay anuncios ni compras.

## Envío de información a terceros (019, D-04)

| Qué pasa | Detalle |
|---|---|
| **Asistente de IA** | Solo con **consentimiento previo** del dueño (`assistant-consent`). Cuando pregunta, el **backend** (no la app) arma un contexto de **esa mascota** con alergias y condiciones, vacunas, desparasitaciones, pesos y consultas, y la pregunta del usuario, y lo envía al proveedor del modelo (Azure OpenAI, `gpt-4.1-mini`, región Francia Central). La app **no** tiene llave del proveedor ni lo llama directo (019 R-07/R-08). El contexto se limita a 12 000 caracteres |
| **Moderación de contenido** | El texto (mensajes, textos de negocio y mascota) y las imágenes se envían a **Azure AI Content Safety** para decidir si se pueden publicar. No se guardan en el servicio de moderación según la política del backend; el backend registra solo códigos de estado |
| **Correo** | Azure Communication Services envía los códigos de verificación y recuperación al correo del usuario |
| **Base de datos** | MongoDB Atlas (clúster compartido) y Azure Blob Storage guardan los datos y las fotos |
| **ML de raza** | El clasificador corre **en el teléfono** (LiteRT); la foto no sale del dispositivo por esa función |

## Cómo responder «¿recopilado, compartido o ambos?» por cada tipo (sugerencia)

| Tipo de dato | Recopilado | Compartido |
|---|---|---|
| Nombre, correo | Sí | No |
| Teléfono y dirección del negocio | Sí | Sí (público por diseño) |
| Ubicación aproximada/precisa | Sí (opcional) | No |
| Datos de salud de la mascota | Sí | **Sí** (veterinaria que el dueño autoriza; proveedor de IA con consentimiento) — **declararlo así por prudencia**, dado el riesgo G-04 |
| Fotos | Sí | Sí para la foto del negocio; no para las de mascota |
| Mensajes | Sí | Sí (con el otro participante) |
| Token FCM | Sí | No |

## Revisión cruzada contra las specs (aceptación C-06)

| Spec | Dato revisado | Cubierto arriba |
|---|---|---|
| 002 identidad y sesión | nombre, correo, contraseña, tokens de sesión (cifrados en el teléfono) | Sí |
| 007 mis mascotas | datos y foto de la mascota | Sí |
| 008 carnet de salud | vacunas, desparasitaciones, peso, alergias | Sí |
| 014 consulta veterinaria | consultas, medicación | Sí |
| 019 IA generativa | contexto de la mascota enviado al proveedor, consentimiento | Sí |

## Límites (honestos)

- Lo revisé contra el código y las specs; **no pude ver el formulario en Play Console** ni validar cada pregunta con su texto vigente. Quien lo envíe debe comparar este borrador con las preguntas reales.
- El texto de privacidad de la app y el de la landing (T-006, 0.1.2) deben decir lo mismo que este documento; no lo comparé palabra por palabra.
- La retención en MongoDB Atlas, Azure OpenAI y Content Safety depende de la configuración de cada proveedor; aquí solo afirmo lo que el código hace.
