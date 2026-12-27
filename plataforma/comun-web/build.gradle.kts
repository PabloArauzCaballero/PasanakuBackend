// Manejador global de errores, idempotencia, guardia por omision y traza. Lo que
// hace que un endpoint nuevo nazca cerrado y devuelva AP-CU<NN>-<nn>, no un stack.
// `java-test-fixtures` y no un modulo nuevo: el arnes de la capa web necesita las
// clases de ESTE modulo (la guardia, el manejador de errores, la cadena de
// seguridad), y un modulo aparte que dependiera de comun-web no podria a su vez ser
// usado por las pruebas de comun-web sin cerrar un ciclo. Los fixtures viven del lado
// correcto de esa flecha.
plugins {
    id("aportaya.libreria")
    `java-test-fixtures`
}

// Piso de cobertura — TRINQUETE, fijado con evidencia (ADR-026, ADR-043).
// Medido con `./gradlew test webTest integrationTest && ./gradlew jacocoTestReport`,
// redondeado hacia abajo y con dos puntos de margen: no puede bajar, y un
// refactor legitimo no tumba el build. Para subirlo: `python3 scripts/cobertura.py`.
extra["pisoDeCobertura"] = 0.57
extra["pisoDeRamas"] = 0.47

dependencies {
    api(project(":plataforma:comun-dominio"))
    api(project(":plataforma:comun-datos"))
    api(project(":plataforma:comun-mensajeria"))  // el outbox se cablea aca: es donde vive el cableado
    api(libs.resilience4j)   // F1.L2.M13: el cliente con circuito es uno solo, aca
    implementation(libs.spring.boot.web)
    implementation(libs.spring.boot.actuator)
    implementation(libs.spring.boot.jdbc)   // DataAccessException: la traduccion de restricciones
    implementation(libs.spring.boot.validation)
    api(libs.spring.boot.security)
    implementation(libs.spring.boot.oauth2)
    implementation(libs.micrometer.tracing)
    implementation(libs.otel.exportador)
    implementation(libs.micrometer.otlp)
    // GU-15 (ADR-030): cada servicio lee el tema compactado de revocaciones con un consumidor sin grupo.
    implementation(libs.kafka)

    // El arnes de la capa web: se publica para los catorce servicios, asi que sus
    // dependencias son `api` — un servicio no vuelve a declarar como se arma un corte
    // MVC ni con que se fabrica una sesion.
    // Estos dos son `implementation` en el modulo, asi que no llegan solos: el arnes
    // expone `RequestMappingHandlerMapping` y `Jwt` en su propia firma, y por eso los
    // declara como `api` y no como detalle interno.
    testFixturesApi(libs.spring.boot.web)
    testFixturesApi(libs.spring.boot.oauth2)
    testFixturesApi(libs.spring.boot.test)
    testFixturesApi(libs.spring.security.test)
    testFixturesApi(libs.junit.jupiter)
    testFixturesApi(libs.assertj)
    testFixturesApi(libs.mockito)
    testFixturesApi(libs.mockito.junit)
    testFixturesApi(libs.spring.boot.jdbc)
    testFixturesApi(project(":plataforma:comun-pruebas"))   // la base real de la prueba de idempotencia por servicio
    // API de `LauncherSessionListener` (LoComunAlAbrirLaSesion); Gradle ya la carga al correr las pruebas.
    testFixturesImplementation(libs.junit.platform.launcher)

    testImplementation(project(":plataforma:comun-pruebas"))
    testImplementation(libs.bundles.pruebas)
    testImplementation(testFixtures(project(":plataforma:comun-web")))
    testImplementation(libs.junit.platform.launcher)
}

// erroresCatalogo — nombre de restriccion -> R-XXX-nn, generado desde sql/.
// Se genera en build/ y NO se versiona: el gate es que se pueda regenerar, no un
// diff que alguien tiene que acordarse de actualizar.
val catalogoDeErrores = layout.buildDirectory.dir("generated/recursos")

val erroresCatalogo = tasks.register<Exec>("erroresCatalogo") {
    group = "generadores"
    description = "Catalogo de errores: constraint_name -> R-XXX-nn, desde sql/"
    workingDir = rootDir
    // "python3" no resuelve en Windows sin el launcher de la Microsoft Store: el alias
    // de ejecucion de apps intercepta el nombre y no ejecuta nada (exit 9009), incluso
    // con Python real instalado y en el PATH como "python". Se vio en el baseline de
    // H1.S1.M1: TODO comun-web quedaba rojo antes de compilar una sola clase, porque
    // erroresCatalogo bloquea processResources. En Linux/macOS "python3" si existe.
    executable = if (org.gradle.internal.os.OperatingSystem.current().isWindows) "python" else "python3"
    val salida = catalogoDeErrores.map { it.file("errores-restricciones.properties") }
    outputs.file(salida)
    inputs.files(
        rootProject.layout.projectDirectory.file("sql/50_verificacion/prueba_humo.sql"),
        rootProject.layout.projectDirectory.file("sql/40_reglas/restricciones.sql"),
    )
    argumentProviders.add(
        CommandLineArgumentProvider {
            listOf("scripts/generar_errores.py", salida.get().asFile.absolutePath)
        },
    )
}

sourceSets["main"].resources.srcDir(catalogoDeErrores)
tasks.named("processResources") { dependsOn(erroresCatalogo) }
