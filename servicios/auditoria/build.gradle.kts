// auditoria — generado por scripts/nuevo_servicio.py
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
extra["pisoDeCobertura"] = 0.89
extra["pisoDeRamas"] = 0.70

aportaya {
    esquema.set("auditoria")
    rol.set("svc_auditoria")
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
    implementation(libs.micrometer)

    // El broker real de las pruebas (Testcontainers) usa org.apache.commons.codec.Charsets y no lo trae; igual que notificaciones.
    testRuntimeOnly("commons-codec:commons-codec")
    testImplementation(project(":plataforma:comun-pruebas"))
    testImplementation(libs.bundles.pruebas)   // JUnit 5, AssertJ, Testcontainers, ArchUnit
    // KafkaContainer copia un archivo con commons-compress 1.26.0, que usa commons-codec sin traerlo (EJEC-12, ver
    // notificaciones). Solo en pruebas; la version la administra el BOM de Spring Boot.
    testRuntimeOnly("commons-codec:commons-codec")
    // Las pruebas de integracion arman el DataSource y la transaccion a mano, sin
    // levantar Spring: es lo que las hace correr en segundos en vez de en minutos.
    testImplementation(libs.spring.boot.jdbc)
    // Kafka real en las pruebas: commons-compress 1.26.0 (fijado en buildSrc) usa commons-codec sin traerlo. Igual que en
    // notificaciones.
    testRuntimeOnly("commons-codec:commons-codec")
}

// JPA esta PROHIBIDO (ADR-016): compite con sql/ por la propiedad del esquema y
// su dirty checking es incompatible con append-only. La convencion falla el build
// si alguien lo agrega, pero dejarlo escrito acá ahorra la discusion.
