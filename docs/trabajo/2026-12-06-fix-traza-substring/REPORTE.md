# Reporte — TEST_BUG TrazaWebTest R5-12

> **AVANCE: 2 / 2 — 100,0 %.**

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/fix-traza-substring`
- Peldaño: TESTED (tests dirigidos del módulo en verde; la CI del PR lo confirma).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.M1 | `$.traza` del cuerpo se compara por igualdad exacta con la cabecera y con el id del cliente | `./gradlew :plataforma:comun-web:webTest :plataforma:comun-web:check --rerun-tasks` | exit 0 · webTest 69 tests, 0 fallos · test 52, 0 fallos |
| H1.M2 | Test determinista `laComparacionEsPorValorYNoPorSubcadena` con la traza real de la falla | mismo comando | `TrazaWebTest` 11 casos en verde |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
- Falla original (CI de #637, corrida 47611869479): `Expecting actual: "{"traza":"6bb25f48-ba56-4abc-966b-ceb3a5a930cb"}" not to contain: "abc"` en `TrazaWebTest.java:55`.
- Causa: la traza nueva es `UUID.randomUUID()`; con el id «abc» la subcadena aparece por azar (orden de 0,7 % por corrida). Los otros valores parametrizados no pueden aparecer en un UUID (llevan `g`, `Z`, `<`, `>`, guiones o largos imposibles).
- Clasificación: TEST_BUG. No se tocó código de producción.

## No cubierto
- No se corrió la suite completa del repo: solo `comun-web`. La CI del PR corre el resto.

## Desvíos del plan
Ninguno. Una sesión de nube hizo el mismo diagnóstico pero no pudo pushear (su cuenta no tiene permiso de escritura); el arreglo se rehízo en la Mac.

## Riesgos residuales
Ninguno conocido.

## Decisiones y ambigüedades
Ninguna.
