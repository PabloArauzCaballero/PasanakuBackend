// Escribe los documentos que se descargan (extractos, libros, tableros) en CSV y en PDF. SIN Spring y SIN almacen: recibe
// columnas y filas ya resueltas y escribe en la salida que le dan.
//
// Va aparte de `comun-archivos` a proposito: a ese lo usan los servicios que RECIBEN archivos de la gente, y no tienen por
// que llevar encima una libreria que sabe leer PDF. `implementation` y no `api`: nadie de afuera compila contra PDFBox.
plugins { id("aportaya.libreria") }

dependencies {
    implementation(libs.pdfbox)

    testImplementation(libs.bundles.pruebas)
    testRuntimeOnly(libs.junit.platform.launcher)
}
