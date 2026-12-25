// publicidad — generado por scripts/nuevo_servicio.py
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
extra["pisoDeCobertura"] = 0.81
extra["pisoDeRamas"] = 0.73

aportaya {
    esquema.set("publicidad")
    rol.set("svc_publicidad")
}

dependencies {
    implementation(project(":plataforma:comun-dominio"))
    implementation(project(":plataforma:comun-datos"))
    implementation(project(":plataforma:comun-web"))
    implementation(project(":plataforma:comun-mensajeria"))
    // Comprueba al arrancar que la cuenta del almacen solo alcance la carpeta de este servicio (condicion 117).
    implementation(project(":plataforma:comun-archivos"))

    implementation(libs.spring.boot.web)
    implementation(libs.spring.boot.actuator)
    implementation(libs.spring.boot.validation)
    implementation(libs.jooq)
    implementation(libs.kafka)
    implementation(libs.shedlock)
    implementation(libs.resilience4j)
    // MKT Ola 2 L1 (L1-B2): el almacen privado de documentos, planillas e imagenes del socio (ADR-034).
    implementation(libs.minio)
    compileOnly(libs.spotbugs.anotaciones) // las anotaciones de MinioClient; sin ellas -Werror corta la compilacion
    implementation(libs.micrometer)

    testImplementation(project(":plataforma:comun-pruebas"))
    testImplementation(libs.bundles.pruebas)
    testImplementation(libs.spring.boot.jdbc)  // las pruebas de CU cablean la transaccion a mano   // JUnit 5, AssertJ, Testcontainers, ArchUnit
}

// CU-167: el servicio no arranca sin este secreto. Uno sintetico para todas las pruebas; la que quiera otro lo declara ella.
tasks.withType<Test>().configureEach {
    environment("PUBLICIDAD_ENTREGA_PEPPER", "sintetico-de-prueba-0123456789abcdef")
}

// JPA esta PROHIBIDO (ADR-016): compite con sql/ por la propiedad del esquema y
// su dirty checking es incompatible con append-only. La convencion falla el build
// si alguien lo agrega, pero dejarlo escrito acá ahorra la discusion.
