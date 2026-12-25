// El unico archivo compartido por los catorce carriles, y por eso el unico que
// NADIE vuelve a editar: los servicios se descubren por barrido de directorio.
// Agregar un servicio es crear una carpeta con su build.gradle.kts.
pluginManagement {
    repositories {
        // Espejo de Maven Central en Google: los runners de CI reciben 429 de repo.maven.apache.org.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    // Resuelve el toolchain 21 sin que cada maquina del parque instale el mismo JDK
    // a mano: si no esta, Gradle lo baja. Es lo que hace que el gate de la Fase 0
    // corra igual en macOS arm64 y en WSL2.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Espejo primero (ver pluginManagement); mavenCentral queda de respaldo.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

rootProject.name = "aportaya"

// infra/bd/ — las tareas de base de datos (levantar, aplicar, semillas, reset).
// Es un proyecto sin codigo: existe para que `./gradlew bd:reset` sea el mismo
// comando en las cinco maquinas. Vive en infra/bd/ pero conserva el nombre `:bd`
// (solo cambia el directorio): los comandos `bd:<tarea>` no cambian.
include(":bd")
project(":bd").projectDir = file("infra/bd")

// plataforma/ — Ola 0. Lista explicita a proposito: no crece por carril, y una
// carpeta nueva aca es una decision troncal, no un descubrimiento.
listOf(
    "comun-dominio",
    "comun-datos",
    "comun-web",
    "comun-mensajeria",
    // El puerto de archivos y su adaptador. Es troncal y no de un carril: trece
    // tablas del modelo guardan un archivo (ADR-034), y si cada servicio lo resuelve
    // aparte, dos de ellos van a poner una URL publica en la columna.
    "comun-archivos",
    // Escribir lo que se descarga (ADR-098). Aparte del de arriba, que es de quien RECIBE
    // archivos: uno no necesita las librerias del otro.
    "comun-documentos",
    "comun-pruebas",
).forEach { include(":plataforma:$it") }

// servicios/ — BARRIDO. Un directorio con build.gradle.kts es un servicio.
file("servicios").listFiles()
    ?.filter { it.isDirectory && File(it, "build.gradle.kts").isFile }
    ?.sortedBy { it.name }
    ?.forEach { include(":servicios:${it.name}") }
