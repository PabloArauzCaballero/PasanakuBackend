// Atomos puros: Dinero, Periodo, PlazoHabil. SIN Spring y SIN jOOQ, a proposito —
// es lo que permite probarlos en milisegundos y lo que ArchUnit verifica arriba.
plugins { id("aportaya.libreria") }

// Los atomos que tocan dinero y plazos: 95 % de lineas y ramas. Es el ambito mas alto
// del proyecto porque es el que usan los catorce servicios sin volver a probarlo.

dependencies {
    testImplementation(libs.bundles.pruebas)
    testImplementation(libs.jqwik)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// PlazosDeSubidaTest compara contra estos dos: si cambian, la prueba tiene que volver a correr.
tasks.withType<Test>().configureEach {
    inputs.files(
        rootProject.file("apps/movil/lib/dominio/cliente.dart"),
        rootProject.file("scripts/generar_gateway.py"),
    )
}

// Piso de cobertura — TRINQUETE, fijado con evidencia (ADR-026, ADR-043).
// Medido con `./gradlew test webTest integrationTest && ./gradlew jacocoTestReport`,
// redondeado hacia abajo y con dos puntos de margen: no puede bajar, y un
// refactor legitimo no tumba el build. Para subirlo: `python3 scripts/cobertura.py`.
extra["pisoDeCobertura"] = 0.97
extra["pisoDeRamas"] = 0.96
