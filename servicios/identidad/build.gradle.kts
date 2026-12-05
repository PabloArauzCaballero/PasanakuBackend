// identidad — generado por scripts/nuevo_servicio.py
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
extra["pisoDeCobertura"] = 0.79
extra["pisoDeRamas"] = 0.63

aportaya {
    esquema.set("identidad")
    rol.set("svc_identidad")
}

dependencies {
    implementation(project(":plataforma:comun-dominio"))
    implementation(project(":plataforma:comun-datos"))
    // El puerto de archivos: la cedula y la selfie van al servidor de archivos,
    // no al disco del contenedor (ADR-034).
    implementation(project(":plataforma:comun-archivos"))
    implementation(project(":plataforma:comun-web"))
    implementation(libs.spring.boot.oauth2)  // identidad FIRMA: necesita nimbus-jose, no solo verificar
    implementation(project(":plataforma:comun-mensajeria"))

    implementation(libs.spring.boot.web)
    implementation(libs.spring.boot.actuator)
    implementation(libs.spring.boot.validation)
    implementation(libs.jooq)
    implementation(libs.kafka)
    implementation(libs.shedlock)
    implementation(libs.resilience4j)
    implementation(libs.micrometer)
    implementation(libs.argon2)          // credenciales: hash lento con pimienta
    implementation(libs.spring.boot.security)

    testImplementation(project(":plataforma:comun-pruebas"))
    testImplementation(libs.spring.boot.jdbc)
    testImplementation(libs.bundles.pruebas)   // JUnit 5, AssertJ, Testcontainers, ArchUnit
}

// JPA esta PROHIBIDO (ADR-016): compite con sql/ por la propiedad del esquema y
// su dirty checking es incompatible con append-only. La convencion falla el build
// si alguien lo agrega, pero dejarlo escrito acá ahorra la discusion.

// H4.S3.M4 (AMB-F5, AMB-F12) · CONVIVENCIA DEL CLIENTE DART. Las operaciones del expediente se mudaron a kyc.yaml con la
// misma ruta publica (Kong manda la subruta a kyc), pero la app las consume con el cliente Dart de IDENTIDAD
// (`DefaultApi.consultarEstadoDeVerificacion`, `guardarBorradorOnboarding`, ...). Para no tocar la app, ese cliente se
// genera desde identidad.yaml MAS las operaciones de kyc.yaml marcadas `x-cliente-dart: identidad` (y los schemas que
// nombran). El servidor de identidad no las ve: solo el cliente. Se retira con la app migrada (fecha en kyc.yaml).
val contratoDelClienteDart = layout.buildDirectory.file("contrato-cliente-dart/identidad.yaml")
val prepararContratoDelClienteDart = tasks.register("prepararContratoDelClienteDart") {
    group = "build"
    description = "identidad.yaml + las operaciones de kyc.yaml que el cliente Dart de identidad sigue trayendo"
    val propio = layout.projectDirectory.file("src/main/resources/openapi/identidad.yaml")
    val deKyc = rootProject.layout.projectDirectory.file("servicios/kyc/src/main/resources/openapi/kyc.yaml")
    inputs.files(propio, deKyc)
    outputs.file(contratoDelClienteDart)
    doLast {
        val opciones = io.swagger.v3.parser.core.models.ParseOptions().apply { isResolve = false }
        val leer = { f: File ->
            io.swagger.v3.parser.OpenAPIV3Parser().readContents(f.readText(), null, opciones).openAPI
                ?: throw GradleException("No se pudo leer ${f.name}")
        }
        val base = leer(propio.asFile)
        val kyc = leer(deKyc.asFile)
        val pedidos = mutableSetOf<String>()
        kyc.paths.forEach { (camino, item) ->
            val copia = io.swagger.v3.oas.models.PathItem().apply { parameters = item.parameters }
            item.readOperationsMap().forEach { (metodo, op) ->
                if (op.extensions?.get("x-cliente-dart") == "identidad") {
                    copia.operation(metodo, op)
                }
            }
            if (copia.readOperations().isNotEmpty()) {
                if (base.paths.containsKey(camino)) throw GradleException("$camino ya esta en identidad.yaml")
                base.paths.addPathItem(camino, copia)
                pedidos += Regex("#/components/schemas/(\\w+)").findAll(io.swagger.v3.core.util.Yaml31.pretty(copia))
                    .map { it.groupValues[1] }
            }
        }
        val pendientes = ArrayDeque(pedidos)
        while (pendientes.isNotEmpty()) {
            val nombre = pendientes.removeFirst()
            if (base.components.schemas.containsKey(nombre)) continue
            val schema = kyc.components.schemas[nombre] ?: throw GradleException("kyc.yaml no define $nombre")
            base.components.addSchemas(nombre, schema)
            Regex("#/components/schemas/(\\w+)").findAll(io.swagger.v3.core.util.Yaml31.pretty(schema))
                .forEach { pendientes.add(it.groupValues[1]) }
        }
        val salida = contratoDelClienteDart.get().asFile
        salida.parentFile.mkdirs()
        salida.writeText(io.swagger.v3.core.util.Yaml31.pretty(base))
    }
}
tasks.named<org.openapitools.generator.gradle.plugin.tasks.GenerateTask>("generarClienteDart") {
    dependsOn(prepararContratoDelClienteDart)
    inputSpec.set(contratoDelClienteDart.map { it.asFile.toURI().toString() })
}

// B-04 (2026-12-01): modo barrido. `-Paportaya.pruebas.rol=svc_identidad` corre cada transaccion de las pruebas de
// integracion con el rol real del servicio (RLS forzada) en vez del superusuario. Ver TransaccionesDePrueba.
tasks.named<Test>("integrationTest") {
    providers.gradleProperty("aportaya.pruebas.rol").orNull?.let { systemProperty("aportaya.pruebas.rol", it) }
}
