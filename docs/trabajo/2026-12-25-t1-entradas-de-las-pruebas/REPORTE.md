> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Las pruebas que leen el repositorio lo declaran como entrada (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225` · Revisa: R6
- Peldaño de evidencia alcanzado: `VERIFIED` (comportamiento de Gradle observado en local). El paso nuevo de CI no corrió
  todavía en CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Ninguna de las corridas revisadas de CI tomó una prueba de caché | registros de 21 jobs | PASS · [ci-sin-cache](evidencia/ci-sin-cache.txt) |
| H1.S1.M2 | Todo corrido forzado sobre dev; lecturas medidas por tarea | `./gradlew --no-build-cache --continue test webTest contractTest testBarrido sagaTest` | Barridos y contratos en verde; un rojo de tiempo en publicidad · [forzado](evidencia/forzado-sobre-dev.txt), [lecturas](evidencia/lecturas-medidas.txt) |
| H1.S2.M1 | Las 94 tareas de prueba declaran lo que leen | `python3 -I scripts/test_entradas_de_pruebas.py` | PASS · [comportamiento](evidencia/comportamiento.txt) |
| H1.S2.M2 | La prueba falla sin el arreglo y está en CI (paso 3c) | la misma, sin el arreglo | 10 casos en rojo, como se esperaba |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
[sin el arreglo] se quita @Permiso de una ruta de tarifas: contractTest UP-TO-DATE · BUILD SUCCESSFUL
[con el arreglo] lo mismo: contractTest FAILED · tarifas POST /comisiones/cotizaciones (cotizarComision) -> NINGUNA
```
El defecto era más ancho que `contractTest`: sin el arreglo, cambiar `sql/` no volvía a correr **ninguna** de las 94
tareas, tampoco `integrationTest`, que arma su base con ese SQL.

Con la caché llena y cambiando solo `sql/40_reglas/restricciones.sql`, en inversiones:
```text
[sin el arreglo] integrationTest FROM-CACHE · contractTest FROM-CACHE · sagaTest FROM-CACHE · BUILD SUCCESSFUL in 2s
[con el arreglo] integrationTest · contractTest · sagaTest corren · BUILD SUCCESSFUL in 2m 57s
```
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- Una ruta armada por partes en una prueba de un servicio, fuera de lo declarado, no se detecta sola.
- **Corrección:** la primera versión de este reporte decía que no había ninguna. Había una, y la encontró R6: una prueba
  de aportes lee `calendario-de-aportes.json` de grupos con `Path.of("..", …)`. La medición descartaba las rutas
  relativas. Reprocesada, era la única; los ejemplos de todos los servicios ya se declaran.
- Las lecturas de `integrationTest` y `e2eTest` se revisaron en el código, no se midieron. `integrationTest` no se corrió
  forzado en este trabajo.
- El registro mide archivos abiertos, no carpetas recorridas.

## Desvíos del plan
ninguno

## Riesgos residuales
- En local, un cambio en `sql`, un pacto, una semilla o un OpenAPI vuelve a correr todas las pruebas que se pidan. Es el
  precio de que el verde sea cierto. En CI no cambia nada: ya corrían siempre.
- El paso 3c suma entre uno y dos minutos y medio, medidos en local.
- `generateJooq` tampoco declara entradas: si cambia la base, puede dejar clases viejas. En CI no pasa, porque arranca
  de cero. Queda anotado, fuera de alcance.
- `AlmacenDelSocioPorMinioTest` (publicidad) usa 3,6 s de sus 5 s estando sola; con la máquina cargada falla. Es de su
  dueña.

## Decisiones y ambigüedades
- Lo común se declara en la convención, para que valga también en un módulo nuevo; solo comun-pruebas declara todos los
  servicios. Un archivo que una prueba nombra entero se declara solo.
- Los modelos generados en `build/` no se declaran: salen de los OpenAPI y de `buildSrc`, que sí están.
