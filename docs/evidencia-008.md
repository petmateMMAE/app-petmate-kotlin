# Evidencia — cierre de la unidad 008 (carnet de salud) · 03/12/2026

Capas (`revisar-capas`, `grep` sobre el árbol): `domain` sin imports de android/androidx/`ui`/`data` (0 archivos). El `grep` no detecta dependencias indirectas.

## T-013 — matriz del carnet (`./gradlew test`)
| Caso | Prueba |
|---|---|
| Modo avión: lo guardado se lee completo | `OfflineFirstPetRepositoryTest` · `sin red, lo guardado se sigue leyendo completo` |
| Cero peticiones al abrir (el doble `mockk` falla si se llama) | `OfflineFirstPetRepositoryTest` · `refrescar guarda…, y leer ya no toca la red` |
| Filtros por tipo y por rango | `HealthTimelineTest` · filtro por tipo / rango inclusivo / sin límite superior |
| Alergias críticas siempre visibles | `HealthTimelineTest` · `la alergia nunca se oculta…`; `HealthRulesTest` · alergias activas, condiciones no críticas |
| Inmutabilidad veterinaria | `HealthRulesTest` · `canModify…` y borrar/editar del negocio no llama al repositorio; `HealthOriginTest` (instrumentada) |
| Peso y eventos ordenados | `HealthTimelineTest` · orden reciente primero, estable por id |
| Escritura offline (Room + cola) | `OfflineFirstPetRepositoryTest` · agregar vacuna/desparasitación sin red encola con padre |

## T-010 — "desde cuándo"
`ConditionSinceTest` (dominio) y `HealthFormsTest` 9/9 en emulador (`al_editar_una_condicion_conserva_su_desde_cuando`).

## Límites
- No hay una única clase `CarnetMatrixTest`: la matriz es la tabla de arriba; cada clase ya corre en su propio job del pipeline.
- Falta T-002 (autorización del esquema) y no se recorre el selector de fecha del sistema.
