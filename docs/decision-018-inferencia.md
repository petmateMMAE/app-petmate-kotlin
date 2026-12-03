# Decisión 018/T-003 — tecnología de inferencia para la raza por foto

> Fecha: 02/12/2026 · Aprobada por el responsable (Adrián) el mismo día: **TensorFlow Lite en el dispositivo**.

## Opciones evaluadas

| | TensorFlow Lite (LiteRT) con modelo propio | ML Kit Image Labeling |
|---|---|---|
| Corre sin red (D-02) | Sí, el modelo va en la app | Sí con el modelo incluido; el modelo "base" puede bajarse por Google Play Services |
| Servicios de Google | No los exige (librería `org.tensorflow:tensorflow-lite`, Apache 2.0) | Sí, se apoya en Play Services en la variante sin empaquetar |
| Razas de perro y gato | Sí, si el modelo se entrena con ellas | **No**: sus etiquetas son genéricas ("perro"), no razas |
| Tamaño | Librería ~1–3 MB + modelo (MobileNet cuantizado ~3–10 MB) | Modelo base ~5 MB, sin razas |
| Licencia | Apache 2.0 (librería); **la del modelo depende del origen** | Términos de ML Kit |

## Decisión

TensorFlow Lite en el dispositivo, porque ML Kit no distingue razas y TFLite no obliga a depender de Play Services ni a enviar la foto a ningún servidor (privacidad, D-02).

## Riesgo que queda abierto (honesto)

La tarea T-004 necesita **un archivo de modelo de razas con licencia que permita incluirlo**. Hoy no hay uno en el repositorio. Quien implemente T-004 debe: (1) buscar un modelo ya entrenado con licencia permisiva (por ejemplo, entrenado con Oxford-IIIT Pet o Stanford Dogs) y registrar su licencia y origen, o (2) entrenar uno. Si no aparece un modelo utilizable, T-004 y T-005 quedan abiertas aunque T-003 esté cerrada. El límite de tamaño de la app (Q-03) se fija en 15 MB extra como tope de partida; si se excede, descarga bajo demanda (D-07).

## Qué se autoriza

Agregar `org.tensorflow:tensorflow-lite` (y `tensorflow-lite-support` solo si hace falta) a `gradle/libs.versions.toml`, siguiendo la skill `agregar-dependencia` y actualizando `gradle.lockfile`.

## Modelo incluido (03/12/2026, descarga aprobada por el responsable)

| Dato | Valor |
|---|---|
| Modelo | EfficientNet-Lite0 int8, `app/src/main/assets/ml/efficientnet_lite0_int8.tflite` (5 434 517 bytes) |
| Origen | https://huggingface.co/litert-community/MediaPipe-ImageClassifier-EfficientNet-Lite0 (enlazado desde la guía de MediaPipe Image Classifier) |
| SHA-256 | `bc2ffe19c1118de0c0c2a9088992da5589722656e0fba81421385300a4a34b16` |
| Licencia declarada | Apache 2.0 (ficha del modelo) |
| Entrenamiento | ImageNet-1K. **Riesgo abierto:** las condiciones de acceso a ImageNet son de investigación no comercial; validar antes de un uso comercial |
| Razas | 118 de perro y 3 de gato (persa, siamés, mau egipcio). Con otros gatos el resultado esperado es "no identificada" |
| Etiquetas | `labels.txt` del mismo repositorio, traducidas en `res/values/breeds.xml` (traducción propia, sin revisar) |
| Librería | `com.google.ai.edge.litert:litert:1.4.2` (Apache 2.0) |

**Cambio de librería (03/12/2026, autorizado por el responsable):** `org.tensorflow:tensorflow-lite:2.16.1` traía
la librería nativa alineada a 4 KB y Play exige 16 KB. Con LiteRT 1.4.2, su sucesora, las librerías de arm64-v8a
y x86_64 del APK release quedan alineadas a 16 KB. La API sigue siendo `org.tensorflow.lite`; no cambió el código.
