// garantia — generado por scripts/nuevo_servicio.py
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
extra["pisoDeCobertura"] = 0.91
extra["pisoDeRamas"] = 0.69
extra["pisoDelDominio"] = 0.73   // lineas Y ramas de dominio/

aportaya {
    esquema.set("garantia")
    rol.set("svc_garantia")
}

dependencies {
    implementation(project(":plataforma:comun-dominio"))
    implementation(project(":plataforma:comun-datos"))
    implementation(project(":plataforma:comun-web"))
    implementation(project(":plataforma:comun-mensajeria"))

    implementation(libs.spring.boot.web)
    implementation(libs.spring.boot.actuator)
    implementation(libs.spring.boot.oauth2)     // CU-25: leer la evidencia del segundo factor
    implementation(libs.spring.boot.validation)
    implementation(libs.jooq)
    implementation(libs.kafka)
    implementation(libs.shedlock)
    implementation(libs.resilience4j)
    implementation(libs.micrometer)

    testImplementation(project(":plataforma:comun-pruebas"))
    testImplementation(libs.spring.boot.jdbc)
    testImplementation(libs.bundles.pruebas)   // JUnit 5, AssertJ, Testcontainers, ArchUnit
    // KafkaContainer copia un archivo con commons-compress 1.26.0, que usa commons-codec sin traerlo (EJEC-12, ver
    // notificaciones). Solo en pruebas; la version la administra el BOM de Spring Boot.
    testRuntimeOnly("commons-codec:commons-codec")
}

// JPA esta PROHIBIDO (ADR-016): compite con sql/ por la propiedad del esquema y
// su dirty checking es incompatible con append-only. La convencion falla el build
// si alguien lo agrega, pero dejarlo escrito acá ahorra la discusion.

// EJEC-19d (regla 98.8.4): CU25TitularContraGruposRealTest levanta el jar REAL de `grupos` (proceso aparte, sobre la misma
// PostgreSQL de la prueba) y le pregunta el titular con el adaptador real. El jar se construye antes y su carpeta viaja
// como propiedad: `garantia` no depende del codigo de `grupos`, solo de su artefacto desplegable. Lo mismo con `aportes` en
// CU25MoraContraAportesRealTest.
tasks.named<Test>("integrationTest") {
    dependsOn(":servicios:grupos:bootJar", ":servicios:aportes:bootJar")
    systemProperty(
        "aportaya.pruebas.aportes-jar-dir",
        rootProject.layout.projectDirectory.dir("servicios/aportes/build/libs").asFile.absolutePath,
    )
    systemProperty(
        "aportaya.pruebas.grupos-jar-dir",
        rootProject.layout.projectDirectory.dir("servicios/grupos/build/libs").asFile.absolutePath,
    )
}
