// Escribe los documentos que se descargan (extractos, libros, tableros). SIN Spring y SIN almacen: recibe columnas y filas ya
// resueltas y escribe en la salida que le dan.
plugins { id("aportaya.libreria") }

dependencies {
    testImplementation(libs.bundles.pruebas)
    testRuntimeOnly(libs.junit.platform.launcher)
}
