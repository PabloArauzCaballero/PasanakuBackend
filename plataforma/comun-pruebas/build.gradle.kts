// Testcontainers, fixtures y los barridos. Se expone con `api` a proposito: un
// servicio no vuelve a declarar como se levanta una PostgreSQL de prueba.
plugins { id("aportaya.libreria") }

dependencies {
    api(project(":plataforma:comun-dominio"))
    api(libs.bundles.pruebas)
    api(libs.testcontainers.kafka)
    api(libs.jqwik)
    api(libs.datafaker)
    api(libs.junit.jupiter)
    api(libs.snakeyaml)
    implementation(libs.spring.boot.jdbc)
    // `EventoPrevio` publica en el broker real; en ejecucion la pone el servicio que se prueba.
    compileOnly(libs.kafka)
    // API de `LauncherSessionListener` (MockitoAlAbrirLaSesion); Gradle ya la carga al correr las pruebas.
    implementation(libs.junit.platform.launcher)
    runtimeOnly(libs.postgresql)

    // La regla de la transaccion se prueba sobre codigo que usa `Datos` de verdad.
    testImplementation(project(":plataforma:comun-datos"))
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Las pruebas de este modulo son las reglas de TODO el monorepo: recorren el codigo de los servicios, no sus clases.
// Sin declararlo, `contractTest` quedaba UP-TO-DATE con una ruta recien agregada sin permiso. Lo comun a cualquier
// modulo (sql, contratos, semillas) ya lo declara `aportaya.base`. Los modelos generados que tambien se miran salen de
// los OpenAPI y de buildSrc, que estan aca: no se declara `build/`, que es de otras tareas.
tasks.withType<Test>().configureEach {
    val raiz = rootProject.layout.projectDirectory
    listOf("servicios", "plataforma").forEach { carpeta ->
        inputs.files(raiz.dir(carpeta).asFileTree.matching { include("*/src/**", "*/README.md", "*/build.gradle.kts") })
            .withPropertyName("codigoDe_$carpeta")
            .withPathSensitivity(PathSensitivity.RELATIVE)
    }
    inputs.files(raiz.dir("buildSrc").asFileTree.matching { include("*.kts", "src/**", "plantillas-openapi/**") })
        .withPropertyName("convencionesDeGradle")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    listOf("scripts", "despliegue", "docs/operacion").forEach { carpeta ->
        inputs.files(raiz.dir(carpeta).asFileTree.matching { exclude("**/__pycache__/**") })
            .withPropertyName("guionesY_" + carpeta.replace('/', '_'))
            .withPathSensitivity(PathSensitivity.RELATIVE)
    }
}

// Piso de cobertura — TRINQUETE, fijado con evidencia (ADR-026, ADR-043).
// Medido con `./gradlew test webTest integrationTest && ./gradlew jacocoTestReport`,
// redondeado hacia abajo y con dos puntos de margen: no puede bajar, y un
// refactor legitimo no tumba el build. Para subirlo: `python3 scripts/cobertura.py`.
extra["pisoDeCobertura"] = 0.64
extra["pisoDeRamas"] = 0.64

// Estas pruebas leen las fuentes y contratos de TODOS los servicios y la semilla de roles. Sin declararlos como entrada,
// Gradle las da por hechas (UP-TO-DATE o cache) aunque cambie una ruta, y el control no controla.
tasks.named<Test>("contractTest") {
    inputs.files(fileTree(rootDir.resolve("servicios")) { include("*/src/main/**") })
        .withPropertyName("fuentesDeLosServicios")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(fileTree(rootDir.resolve("infra/seeders")))
        .withPropertyName("semillas")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
