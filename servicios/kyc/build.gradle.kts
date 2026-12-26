// kyc — plantilla de scripts/nuevo_servicio.py (H4.S3.M2, esqueleto)
// Las versiones salen del catalogo (gradle/libs.versions.toml): una dependencia
// nueva es un micro-PR al troncal, nunca un cambio en una rama de carril.
plugins {
    id("aportaya.servicio")          // convencion: toolchain 21, spotless, test, docker
    id("aportaya.jooq")              // H4.S3.M4: genera SOLO el esquema `kyc` (expediente, verificacion, borrador)
    id("aportaya.openapi")           // interfaz de servidor + clientes
}

aportaya {
    esquema.set("kyc")
    rol.set("svc_kyc")
}

dependencies {
    implementation(project(":plataforma:comun-dominio"))
    implementation(project(":plataforma:comun-datos"))
    // El puerto de archivos: las fotos del expediente van al servidor de archivos, no al
    // disco del contenedor (ADR-034). Mismo bucket y mismas claves que tenia identidad.
    implementation(project(":plataforma:comun-archivos"))
    implementation(project(":plataforma:comun-web"))
    implementation(project(":plataforma:comun-mensajeria"))

    implementation(libs.spring.boot.web)
    implementation(libs.spring.boot.actuator)
    implementation(libs.spring.boot.validation)
    // H4.S3.M4 (AMB-F4): kyc VALIDA el token de alta que firma identidad con el decodificador comun
    // (JwtDecoder); no firma nada. Igual que entregas con la evidencia step-up.
    implementation(libs.spring.boot.oauth2)
    implementation(libs.jooq)
    implementation(libs.kafka)
    implementation(libs.shedlock)
    implementation(libs.resilience4j)
    implementation(libs.micrometer)

    testImplementation(project(":plataforma:comun-pruebas"))
    testImplementation(testFixtures(project(":plataforma:comun-web")))
    testImplementation(libs.spring.boot.jdbc)
    testImplementation(libs.bundles.pruebas)   // JUnit 5, AssertJ, Testcontainers, ArchUnit
}

// JPA esta PROHIBIDO (ADR-016): compite con sql/ por la propiedad del esquema y
// su dirty checking es incompatible con append-only. La convencion falla el build
// si alguien lo agrega, pero dejarlo escrito acá ahorra la discusion.

// El modo barrido de las pruebas de caso de uso (B-04), igual que identidad: con
// -Paportaya.pruebas.rol=svc_kyc cada transaccion corre con el rol real del servicio.
tasks.named<Test>("integrationTest") {
    providers.gradleProperty("aportaya.pruebas.rol").orNull?.let { systemProperty("aportaya.pruebas.rol", it) }
}
