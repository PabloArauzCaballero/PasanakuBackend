// nucleo-financiero — generado por scripts/nuevo_servicio.py
// Las versiones salen del catalogo (gradle/libs.versions.toml): una dependencia
// nueva es un micro-PR al troncal, nunca un cambio en una rama de carril.
plugins {
    id("aportaya.servicio")          // convencion: toolchain 21, spotless, test, docker
    id("aportaya.jooq")              // genera SOLO el esquema de este servicio
    id("aportaya.openapi")           // interfaz de servidor + clientes
}

// Piso de cobertura — TRINQUETE, fijado con evidencia (ADR-026, ADR-043).
// Medido con `./gradlew test webTest integrationTest && ./gradlew jacocoTestReport`,
// redondeado hacia abajo y con dos puntos de margen: no puede bajar, y un
// refactor legitimo no tumba el build. Para subirlo: `python3 scripts/cobertura.py`.
extra["pisoDeCobertura"] = 0.85
extra["pisoDeRamas"] = 0.74
extra["pisoDelDominio"] = 0.75   // lineas Y ramas de dominio/

aportaya {
    esquema.set("nucleo_financiero")
    rol.set("svc_nucleo_financiero")
}

dependencies {
    implementation(project(":plataforma:comun-dominio"))
    implementation(project(":plataforma:comun-datos"))
    implementation(project(":plataforma:comun-web"))
    implementation(project(":plataforma:comun-mensajeria"))
    implementation(project(":plataforma:comun-documentos"))

    implementation(libs.spring.boot.web)
    implementation(libs.spring.boot.actuator)
    implementation(libs.spring.boot.validation)
    implementation(libs.jooq)
    implementation(libs.kafka)
    implementation(libs.shedlock)
    implementation(libs.resilience4j)
    // H4.S2.M4: sin esto, @Retry/@CircuitBreaker de CotizadorPorHttp no hacen nada —
    // ver el comentario en gradle/libs.versions.toml.
    implementation(libs.spring.boot.aop)
    implementation(libs.micrometer)
    // El QR con que se comprueba un extracto (ADR-097). Solo `core`: dibuja, no lee camaras ni archivos ajenos.
    implementation(libs.zxing.core)
    // H2.S2: SegundoFactorStepUp valida el JWT de evidencia step-up con el mismo
    // JwtDecoder (Nimbus) que usa comun-web para el token de acceso (ADR-024). Ya
    // esta en el catalogo (comun-web la trae como `implementation`, no transitiva) —
    // no es un troncal nuevo, es usar acá lo que ya existe en libs.versions.toml.
    implementation(libs.spring.boot.oauth2)

    testImplementation(project(":plataforma:comun-pruebas"))
    testImplementation(libs.bundles.pruebas)   // JUnit 5, AssertJ, Testcontainers, ArchUnit
    testImplementation(libs.spring.boot.jdbc)  // DriverManagerDataSource, DataSourceTransactionManager
    // CU02DiligenciasElevadasKafkaTest y CUAtrasadosKafkaTest arrancan un KafkaContainer. Mismo motivo y misma linea que en notificaciones (EJEC-12): sin
    // commons-codec el broker no arranca. Solo en pruebas; la version la administra el BOM de Spring Boot.
    testRuntimeOnly("commons-codec:commons-codec")
}

// JPA esta PROHIBIDO (ADR-016): compite con sql/ por la propiedad del esquema y
// su dirty checking es incompatible con append-only. La convencion falla el build
// si alguien lo agrega, pero dejarlo escrito acá ahorra la discusion.

// *ContraTarifasRealTest levanta el jar REAL de `tarifas` sobre la PostgreSQL de la prueba (regla 98.8), igual que garantia
// con `grupos`: no depende de su codigo, solo de su artefacto desplegable.
tasks.named<Test>("integrationTest") {
    // Cada configuracion distinta de Spring queda cargada hasta el final de la corrida: con los 512 MB que Gradle da por
    // defecto, la suite (1.584 pruebas) se quedo sin memoria en la CI el 2026-12-30.
    maxHeapSize = "1g"
    dependsOn(":servicios:tarifas:bootJar")
    systemProperty(
        "aportaya.pruebas.tarifas-jar-dir",
        rootProject.layout.projectDirectory.dir("servicios/tarifas/build/libs").asFile.absolutePath,
    )
}
