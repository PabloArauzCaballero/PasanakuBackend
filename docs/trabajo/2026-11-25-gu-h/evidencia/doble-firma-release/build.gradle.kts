// DOBLE (regla 65): arnes que copia VERBATIM de apps/movil/android/app/build.gradle.kts las lineas 21-30 y 79-97 (lectura de variables de firma y tarea verificarFirmaDeRelease) y sustituye al plugin de Android por tareas vacias preReleaseBuild/assembleRelease. NO es el build real de Android.
plugins { base }
tasks.register("preReleaseBuild")
tasks.register("assembleRelease") { dependsOn("preReleaseBuild") }
fun valorDeFirma(nombre: String): String? =
    (System.getenv(nombre) ?: project.findProperty(nombre) as String?)?.takeIf { it.isNotBlank() }

val variablesDeFirma = listOf(
    "APORTAYA_KEYSTORE_FILE",
    "APORTAYA_KEYSTORE_PASSWORD",
    "APORTAYA_KEY_ALIAS",
    "APORTAYA_KEY_PASSWORD",
)
val firmaFaltante = variablesDeFirma.filter { valorDeFirma(it) == null }
val verificarFirmaDeRelease by tasks.registering {
    doLast {
        if (firmaFaltante.isNotEmpty()) {
            throw GradleException(
                "Build de release SIN firma: faltan " + firmaFaltante.joinToString(", ") +
                    ". El release no se firma con la clave de depuracion. Defini esas variables de " +
                    "entorno (o -P<NOMBRE>=...) con la keystore de produccion; ver " +
                    "docs/operacion/firma-android-release.md. Para probar localmente use `flutter run` o `--debug`."
            )
        }
        val ks = file(valorDeFirma("APORTAYA_KEYSTORE_FILE")!!)
        if (!ks.isFile) {
            throw GradleException("Build de release: APORTAYA_KEYSTORE_FILE no apunta a un archivo existente.")
        }
    }
}
tasks.configureEach {
    if (name == "preReleaseBuild") dependsOn(verificarFirmaDeRelease)
}
