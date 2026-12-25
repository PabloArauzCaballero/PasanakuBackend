// Escribe los documentos que se descargan (extractos, libros, tableros) en CSV y en PDF. SIN Spring y SIN almacen: recibe
// columnas y filas ya resueltas y escribe en la salida que le dan.
//
// Va aparte de `comun-archivos` a proposito: a ese lo usan los servicios que RECIBEN archivos de la gente, y no tienen por
// que llevar encima una libreria que sabe leer PDF. `implementation` y no `api`: nadie de afuera compila contra PDFBox.
plugins { id("aportaya.libreria") }

dependencies {
    implementation(libs.pdfbox) {
        // Trae las mismas clases que `spring-jcl`, que ya esta en todos los servicios: con los dos, cual gana depende del
        // orden de los jar. Los avisos de PDFBox salen por el de Spring, al log estructurado.
        exclude(group = "commons-logging")
    }

    testImplementation(libs.bundles.pruebas)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(platform(libs.spring.boot.bom))
    testRuntimeOnly(libs.spring.jcl)
}

// `SoloGeneraTest` lee los guiones de los servicios: sin declararlo, sumar el modulo a uno no la vuelve a correr y queda un
// verde guardado.
tasks.named<Test>("test") {
    inputs.files(fileTree(rootDir.resolve("servicios")) { include("*/build.gradle.kts") })
        .withPropertyName("guionesDeLosServicios")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
