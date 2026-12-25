# Plan — Las pruebas que leen el repositorio lo declaran como entrada (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: hallazgo de R6 · Revisa: R6
- Rama: `claude/t1-permisos-reales-20261225`
- Resultado observable: quien cambia un servicio, un pacto, el SQL o una semilla y corre las pruebas ve correr las que
  leen ese archivo; Gradle no contesta «al día» con el resultado de antes.
- Kill-test: correr `:plataforma:comun-pruebas:contractTest`, cambiar un controlador y volver a correrla. Si dice
  `UP-TO-DATE`, el defecto sigue vivo.

## Alcance
- IN: `buildSrc/src/main/kotlin/aportaya.base.gradle.kts`, `plataforma/comun-pruebas/build.gradle.kts`, una prueba del
  comportamiento en `scripts/` y su paso de CI.
- OUT: el contenido de los barridos, la base de jOOQ (`generateJooq` no declara entradas: se anota) y todo servicio.
- Ambigüedades registradas: ninguna de negocio.

## H1 — Ninguna prueba queda «al día» si cambió lo que lee
**CA:** Dado un verde anterior, cuando cambia un archivo que la prueba lee, entonces la prueba vuelve a correr.
**DoD:** `python3 scripts/test_entradas_de_pruebas.py` en verde y rojo sin el arreglo. **Estado:** HECHO

### H1.S1 — Saber qué se lee y si ya engañó
**CA:** la lista sale de lecturas medidas, no supuestas. **DoD:** evidencia pegada. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Revisar si CI tomó alguna prueba de caché | Se sabe corrida por corrida | registros de los jobs → conteo de `FROM-CACHE` | HECHO |
| H1.S1.M2 | Correr todo forzado sobre dev y medir las lecturas | Lista de archivos leídos por tarea y rojos, si hay | `./gradlew … --no-build-cache` con registro de lecturas → listado | HECHO |

### H1.S2 — Declararlo y que no se pierda
**CA:** toda tarea de prueba declara lo que lee. **DoD:** la prueba de comportamiento. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Declarar las entradas en la convención y en comun-pruebas | Cambiar lo leído vuelve a correr la tarea | `python3 scripts/test_entradas_de_pruebas.py` → 0 | HECHO |
| H1.S2.M2 | La prueba de comportamiento, en CI | Falla sin el arreglo | la misma, sin el arreglo → 1 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Declarar de más y que todo servicio corra siempre | Pruebas locales lentas | Cada servicio declara lo compartido; solo comun-pruebas declara todos los servicios |
