// kyc — plantilla de scripts/nuevo_servicio.py (H4.S3.M2, esqueleto)
// Las versiones salen del catalogo (gradle/libs.versions.toml): una dependencia
// nueva es un micro-PR al troncal, nunca un cambio en una rama de carril.
plugins {
    id("aportaya.servicio")          // convencion: toolchain 21, spotless, test, docker
    // Sin `aportaya.jooq` ni `aportaya.openapi` en el esqueleto, a proposito:
    //  - jOOQ introspecciona el esquema `kyc` de la base viva, y hoy ese esquema solo
    //    tiene la infraestructura de mensajeria (ADR-027), que el servicio usa por
    //    comun-mensajeria y no por clases generadas. Las tablas del expediente llegan en
    //    H4.S3.M3, y con ellas el plugin.
    //  - El contrato `openapi/kyc.yaml` llega con H4.S3.M4 (la API del backoffice y el
    //    expediente). El esqueleto no expone ruta de negocio: solo health y readiness.
    // Los dos se agregan en la microtarea que trae su insumo, igual que en los otros catorce.
}

aportaya {
    esquema.set("kyc")
    rol.set("svc_kyc")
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
    implementation(libs.micrometer)

    testImplementation(project(":plataforma:comun-pruebas"))
    testImplementation(libs.bundles.pruebas)   // JUnit 5, AssertJ, Testcontainers, ArchUnit
}

// JPA esta PROHIBIDO (ADR-016): compite con sql/ por la propiedad del esquema y
// su dirty checking es incompatible con append-only. La convencion falla el build
// si alguien lo agrega, pero dejarlo escrito acá ahorra la discusion.
