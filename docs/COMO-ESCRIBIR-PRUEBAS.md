# Cómo escribir pruebas aquí (y rápido)

Léelo antes de escribir una prueba. Está hecho con lo que costó tiempo el 30/11/2026.

## La regla de oro: 3 o 4 pruebas por tarea

El criterio de aceptación de una tarea no pide ocho casos, pide que se cumpla. La mediana del
proyecto es 8 por clase y 141 líneas; casi siempre sobran. Cuatro buenas valen más que ocho
que repiten lo mismo.

Cubre, en este orden:

1. El camino feliz.
2. El error principal.
3. El aislamiento por cuenta (`ownerId`), si la tarea toca datos.
4. Un caso de la regla que la tarea protege (ver "Qué probar").

## 1. Elige la prueba más barata que demuestre el criterio

| Tipo | Dónde | Tarda | Cuándo |
|---|---|---|---|
| **JVM** | `src/test` | ~45 s | Dominio, repositorios con dobles, reglas de arquitectura |
| **Instrumentada** | `src/androidTest` | ~5 min | Solo lo que exige Android real: Room en disco, cifrado, Compose, permisos |

Si el criterio dice `connectedAndroidTest` **pero lo que importa es una regla de código**, pregúntate
si se puede comprobar leyendo archivos. Ejemplo real: "ningún permiso se pide al arrancar" se
comprueba con `NoPermissionsAtStartupTest` (JVM, lee `MainActivity.kt`) y además **es mejor
prueba**: una instrumentada demostraría que hoy no se pidió nada; la de JVM impide que mañana
alguien lo agregue.

## 2. Usa el kit que ya existe (`src/test/.../util/`)

Antes de escribir un doble o un dato falso, mira aquí. Al 30/11 cuatro de estos archivos tenían
**cero** usos porque nadie sabía que existían.

| Ayudante | Para qué |
|---|---|
| `mascotaFalsa(...)`, `vacunaFalsa`, `desparasitacionFalsa`, `pesoFalso`, `alergiaFalsa`, `qrFalso`, `carnetFalso` | Datos de dominio con valores por omisión; solo pasas lo que cambia |
| `FakeDataVet.kt` | Lo mismo para consultas y recetas |
| `MockWebServer.encolarSobre(codigo, datos)` / `encolarError(codigo, mensaje)` / `encolarJson` | Respuestas del backend con su envoltura `{ statusCode, message, data }` |
| `jsonDePrueba` | El `Json` con la misma configuración que producción |
| `MainDispatcherRule` / `testDispatcherProvider()` | Corrutinas sin dormir de verdad |
| `RecordingLogger` | Capturar el registro y comprobar con `noRegistro("secreto")` que no se filtró nada |
| `AuthRepositoryFalso`, `BusinessRepositoryFalso`, `PetRepositoryFalso`, `VeterinaryRepositoryFalso` | Repositorios completos en memoria |

Ejemplo de repositorio contra el backend, sin inventar nada:

```kotlin
server.encolarSobre(200, """{"items":[...],"page":1,"pageSize":20,"totalCount":1,"totalPages":1}""")
val resultado = repository.getAll()
```

## 3. Dónde se atoran las pruebas (y cómo no)

- **Nombres con `:`** no compilan en Kotlin: `` fun `ciclo completo: x` `` falla. Usa coma.
- **`Flow.first()` sobre un flujo vacío lanza.** Usa `firstOrNull()`. Pasó dos veces.
- **El flujo vacío no es `null`.** Room emite `[]`, no nada. Para aislamiento entre cuentas
  verifica `isEmpty()`, no `assertNull`.
- **`java.time`** no existe con `minSdk 24`. Guarda fechas como texto ISO-8601.
- **No abras la visibilidad de producción para probar.** Si algo es `private`, usa una constante
  local en la prueba, no cambies el código.
- **Un `@Suppress` rompe la regla 5** de `ArchitectureLayersTest`. Arregla la causa.
- **Nombra cada prueba como su criterio** (`C-04`, no "plan ordena por nivel"): cuando el pipeline
  se pone rojo de noche, nadie tiene contexto.

## 4. Qué probar (y qué no)

Una prueba que **no puede fallar** es peor que no tenerla.

- **No** compares una constante de Kotlin contra sí misma, ni el tamaño de una lista que tú mismo
  escribiste. Habría pasado igual si borras media suite.
- **Sí** lee el archivo real, el esquema real (`PRAGMA table_info`), el manifiesto real, o usa
  reflexión para recorrer todos los casos. Así una regresión futura falla sola.
- **Comprueba que tu prueba muerde**: rompe el código a propósito y mira que falle. Así se
  verificó gitleaks (se plantó una llave falsa y la cazó).
- Si borras algo, comprueba **todo lo que queda guardado**, no solo que "desapareció".

## 5. Instrumentadas: patrón listo para copiar

**DAO en memoria** (copia `ConsultationDraftDaoTest.kt`):

```kotlin
database = Room.inMemoryDatabaseBuilder(context, PetMateDatabase::class.java).build()
```

**Sobrevive al cierre de la app** (el único caso que no se prueba en memoria):

```kotlin
val antes = Room.databaseBuilder(context, PetMateDatabase::class.java, DISK_DB).build()
antes.algunDao().upsert(...); antes.close()
val despues = Room.databaseBuilder(context, PetMateDatabase::class.java, DISK_DB).build()
// leer de `despues`; al final context.deleteDatabase(DISK_DB)
```

**Sin texto clínico/secreto en disco**: abre el archivo (`shared_prefs/<nombre>.xml`, o
`PRAGMA table_info`) y busca el valor. Ver `SessionStoreTest.kt` y `DashboardDaoTest.kt`.

## 6. Correrlas

**JVM:**
```
./gradlew :app:testDebugUnitTest --tests "mx.petmate.app.<paquete>.<Clase>"
bash scripts/ci/check-test-run-complete.sh     # cuenta clases contra resultados
```
Un `BUILD SUCCESSFUL` puede haber omitido clases en silencio tras caerse el demonio de Kotlin
(pasó: 61 de 89). **Cuenta las clases antes de creerle al verde.**

**Instrumentadas — NO uses `connectedDebugAndroidTest`** (revienta por memoria con el emulador
vivo). Usa:
1. Emulador cerrado → `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest`
2. Lanza el emulador
3. `adb install -r -t` los dos APK
4. `adb shell am instrument -w -r -e class <clase> mx.petmate.app.test/androidx.test.runner.AndroidJUnitRunner`

Corre cada clase en su propia invocación, o el teclado abierto de una arrastra falsos fallos a la
siguiente.

## 7. Cuando somos varios en la misma carpeta

- Avisa antes de compilar; `app/build/` es compartido y Gradle se pisa.
- Errores KSP tipo `X_GeneratedInjector.java no encontrado` **no son de tu código**: `--rerun-tasks`.
- Registra tu clase en la matriz de `.github/workflows/pipeline.yml`; el guardián
  (`scripts/ci/check-test-matrix.sh`) falla si falta.
- Antes de escribir una prueba, mira si otra sesión ya la escribió (`find app/src -name "<X>Test.kt"`).
  El 30/11 dos sesiones hicieron la misma prueba de gitleaks en paralelo.
