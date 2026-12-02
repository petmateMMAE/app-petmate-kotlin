# Pruebas instrumentadas pendientes: estado real y cómo escribir cada una

Hecho el 30/11/2026 con el emulador encendido. Complementa `docs/COMO-ESCRIBIR-PRUEBAS.md`.

**Lección principal del día: antes de escribir una prueba de interfaz, comprueba tres cosas.**
De las 20 tareas que "solo necesitaban emulador", **menos de la mitad** tenía algo que probar.

1. **¿Existe el componente?** (`find app/src/main -name "<Nombre>.kt"`). La spec nombra archivos que no existen.
2. **¿Tiene algún llamador?** (`grep -rn "<Pantalla>(" app/src/main`). Una pantalla sin llamador no es alcanzable.
3. **¿El criterio coincide con lo que hace el código?** Cuando no, la decisión es de producto, no de prueba.

## Estado de las 20

### Probadas y cerradas
| Tarea | Prueba | Resultado |
|---|---|---|
| 001/T-014 | `SessionStoreTest` | 8/8, incluye el fallo del cifrado (G-08) |
| 001/T-034 | permisos (13 instrumentadas) + `NoPermissionsAtStartupTest` (JVM) | verde |
| 015/T-007 | `FollowUpDaoTest` | 10/10 |

### Probadas, pero la tarea sigue abierta (falta código o una decisión)
| Tarea | Prueba | Qué falta |
|---|---|---|
| 015/T-010 | `StatusTimelineTest` 6/6 | Mostrar el **autor** (el backend no lo guarda) y "dar de alta" deshabilita controles |
| 001/T-021 | `BaseComponentsTest` 5/5 | Componentes de **carga, vacío y error con reintento**: no existen |
| 017/T-008 | `SettingsScreenTest` 4/4 | `SettingsScreen` **no está en la navegación** (sin llamador) |
| 011/T-010 | `BusinessDataFormTest` 6/6 | Textos aún escritos a mano (no en `strings.xml`); criterio dice "varios tipos" y es uno |

### No se puede escribir prueba todavía: falta el código
| Tarea | Qué pasa |
|---|---|
| **012/T-010** | `BusinessHeader` **no existe**. En `ui/panel/` solo hay `AlertList`. Hay que escribir el componente |
| **015/T-009** | No existe `canEdit` ni vista de seguimiento para el dueño |
| **017/T-011** | `DeleteAccountScreen` es **maqueta**: no llama a `account-deletion/request` ni `/confirm` |
| **016/T-008, T-009, T-010, T-012** | No existe `ui/chat/`. Solo hay `ChatRepositoryImpl` |
| **018/T-004, T-007** | No hay `BreedClassifierImpl`; falta decidir la tecnología (018/T-003) |
| **019/T-007, T-008, T-009** | Solo existe la capa de datos de texto generado |

### Esperan una decisión
| Tarea | Decisión |
|---|---|
| **001/T-022** | La spec pide "un solo NavHost" y "rutas tipadas". Hay **tres** NavHost y rutas de texto. ¿Se cambia el criterio o se refactoriza? |
| **011/T-011, T-013** | `ServicesStep` es privado y depende de un ViewModel; "ModeSwitcher" no existe como archivo. La sesión de `ui/` los está separando |
| **014/T-011** | La sección clínica vive dentro de `ConsultationFormScreen`, ligada a su ViewModel |

## Plantillas (todas verificadas hoy en emulador)

### A. Composable sin estado (formulario, tarjeta, lista)
La más barata: recibe datos y devuelve eventos. Copia `BusinessDataFormTest.kt`.

```kotlin
@get:Rule val compose = createComposeRule()
private var form by mutableStateOf(BusinessForm())

compose.setContent {
    PetMateEdelTheme {
        BusinessDataForm(form = form, onForm = { cambio -> form = cambio(form) }, ...)
    }
}
compose.onAllNodes(hasSetTextAction())[0].performTextInput("Veterinaria Luna")
assertEquals("Veterinaria Luna", form.name)
```

La propia prueba guarda el estado y aplica los cambios: no hace falta ViewModel.

### B. Pantalla con ViewModel, sin Hilt
Cuando la pantalla tiene `viewModel: X = hiltViewModel()` como **parámetro con valor por omisión**, se
le pasa uno armado a mano. Copia `SettingsScreenTest.kt`.

```kotlin
val vm = SettingsViewModel(FakeSettings(), LogoutUseCase(FakeAuth(resultado), FakeDevices()))
compose.setContent { PetMateEdelTheme { SettingsScreen(..., viewModel = vm) } }
```

- Usa el **ViewModel y el caso de uso reales** y dobles solo en los repositorios: así la prueba pasa por
  el código de verdad.
- Los dobles van **dentro de la prueba**: `src/androidTest` no ve `src/test/.../util` y no hay mockk.
- Un doble con `error("no se usa")` en lo que la prueba no toca es suficiente y se escribe en una línea.
- Para comprobar **orden** (baja del dispositivo antes del logout), registra eventos en una lista.

### C. DAO / base de datos
Copia `ConsultationDraftDaoTest.kt`: en memoria para casi todo, y **una** en disco para "sobrevive al
cierre de la app". Incluye siempre aislamiento entre cuentas y, si hay datos sensibles, `PRAGMA table_info`.

### D. Regla de arquitectura (JVM, sin emulador)
Si el criterio es "esto no debe existir en el código", léelo del código. Copia `NoPermissionsAtStartupTest.kt`.
46 s en vez de 5 min, y además impide que la regresión vuelva.

### E. Cifrado o archivo en disco
Copia `SessionStoreTest.kt`: abre el archivo (`shared_prefs/<nombre>.xml`) y busca el valor dentro. Y una
segunda prueba que exija que el archivo no esté vacío, para que la primera no pase por la razón equivocada.

## Trampas de Compose que costaron tiempo hoy

| Síntoma | Causa | Arreglo |
|---|---|---|
| `Expected at most 1 node but found 2` | `onNodeWithText("Correo")` como subcadena casa con la etiqueta **y** con el error "Correo inválido" | Coincidencia exacta, o `substring = true` con un texto que solo esté en uno |
| `could not find any node` en un campo obligatorio | La etiqueta lleva un asterisco, la coincidencia exacta no la halla | `substring = true`. Y revisa la comprobación `assertDoesNotExist` previa: pasaba por la razón equivocada |
| `Cannot call setContent twice` | Dos `setContent` en una prueba | Pinta todo junto en un `Column` y cuenta con `assertCountEquals`, o separa en dos pruebas |
| `assertTextContains` falla en un `Column` con etiqueta | Los textos hijos no se fusionan en el nodo etiquetado | Compara posiciones con `getUnclippedBoundsInRoot().top` para el orden |
| `performScrollTo` falla en un nodo que no existe aún | El nodo aparece tras un clic | Comprueba que existe **después** del clic, no antes |
| Un keyset corrupto no dispara el fallo del cifrado | Tink lo regenera en silencio | Fuerza el fallo con un `ContextWrapper` cuyo `getSharedPreferences` lance (y sobreescribe `getApplicationContext()` para que devuelva el propio wrapper) |

## Correrlas

```
# 1. Emulador CERRADO
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew --stop
# 2. Lanzar el emulador (Medium_Phone) y esperar sys.boot_completed
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class mx.petmate.app.<paquete>.<Clase> \
    mx.petmate.app.test/androidx.test.runner.AndroidJUnitRunner
```

Una clase por invocación. Si el emulador sigue encendido mientras recompilas, Gradle y el emulador
compiten por la RAM: compila primero, lanza después.
