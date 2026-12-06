// conversaciones — generado por scripts/nuevo_servicio.py
// Las versiones salen del catalogo (gradle/libs.versions.toml): una dependencia
// nueva es un micro-PR al troncal, nunca un cambio en una rama de carril.
plugins {
    id("aportaya.servicio")          // convencion: toolchain 21, spotless, test, docker
    id("aportaya.jooq")              // genera SOLO el esquema de este servicio
    id("aportaya.openapi")           // interfaz de servidor + clientes
}

aportaya {
    esquema.set("conversaciones")
    rol.set("svc_conversaciones")
}

dependencies {
    implementation(project(":plataforma:comun-dominio"))
    implementation(project(":plataforma:comun-datos"))
    implementation(project(":plataforma:comun-web"))
    implementation(project(":plataforma:comun-mensajeria"))
    // ADR-034: adjuntos del chat en MinIO por el puerto AlmacenDeArchivos. Se activa solo con
    // aportaya.archivos.url (ConfiguracionDeArchivos es condicional): el esqueleto arranca sin MinIO.
    implementation(project(":plataforma:comun-archivos"))

    implementation(libs.spring.boot.web)
    implementation(libs.spring.boot.websocket)   // ADR-071: el socket /conversaciones/tiempo-real (lote L2)
    implementation(libs.spring.boot.actuator)
    implementation(libs.spring.boot.validation)
    implementation(libs.jooq)
    implementation(libs.kafka)
    implementation(libs.shedlock)
    implementation(libs.resilience4j)
    implementation(libs.micrometer)

    testImplementation(project(":plataforma:comun-pruebas"))
    testImplementation(libs.bundles.pruebas)   // JUnit 5, AssertJ, Testcontainers, ArchUnit
    testImplementation(libs.spring.boot.jdbc)  // las pruebas de CU cablean la transaccion a mano
}

// JPA esta PROHIBIDO (ADR-016): compite con sql/ por la propiedad del esquema y
// su dirty checking es incompatible con append-only. La convencion falla el build
// si alguien lo agrega, pero dejarlo escrito acá ahorra la discusion.
