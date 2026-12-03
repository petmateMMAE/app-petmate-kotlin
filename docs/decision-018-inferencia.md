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
