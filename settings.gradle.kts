pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
                // KSP (com.google.devtools.ksp) encaja en com.google.* pero NO se publica en Google Maven (da 404): vive en
                // Maven Central y en el Plugin Portal. Sin esta exclusion el filtro lo manda solo a Google y el CI falla de
                // forma intermitente con "Plugin ... ksp was not found". Mismo arreglo que el PR #16.
                excludeGroupByRegex("com\\.google\\.devtools.*")
            }
        }
        // Espejo de Maven Central de Google: Central fallaba de forma intermitente en el CI (hipotesis: demasiadas peticiones a la vez); si el espejo falla, Gradle sigue con Central.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Espejo de Maven Central de Google: Central fallaba de forma intermitente en el CI (hipotesis: demasiadas peticiones a la vez); si el espejo falla, Gradle sigue con Central.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

rootProject.name = "PetMateEdel"
include(":app")
 