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
    // H2.S2: SegundoFactorStepUp valida el JWT de evidencia step-up con el mismo
    // JwtDecoder (Nimbus) que usa comun-web para el token de acceso (ADR-024). Ya
    // esta en el catalogo (comun-web la trae como `implementation`, no transitiva) —
    // no es un troncal nuevo, es usar acá lo que ya existe en libs.versions.toml.
    implementation(libs.spring.boot.oauth2)

    testImplementation(project(":plataforma:comun-pruebas"))
    testImplementation(libs.bundles.pruebas)   // JUnit 5, AssertJ, Testcontainers, ArchUnit
    testImplementation(libs.spring.boot.jdbc)  // DriverManagerDataSource, DataSourceTransactionManager
}

// Los contextos completos que la suite deja abiertos (ArranqueTest y otros) comparten la base con las demas pruebas, y su
// consulta automatica de recargas corre cada 10 s: si toma la orden de otra prueba (FOR UPDATE SKIP LOCKED), esa prueba
// ve cero ordenes. Aca no se dispara sola; las pruebas de CU-10 llaman a la consulta ellas mismas.
tasks.withType<Test>().configureEach {
    systemProperty("aportaya.recarga.consulta.cadencia-ms", "86400000")
}

// JPA esta PROHIBIDO (ADR-016): compite con sql/ por la propiedad del esquema y
// su dirty checking es incompatible con append-only. La convencion falla el build
// si alguien lo agrega, pero dejarlo escrito acá ahorra la discusion.
