> **AVANCE: 2 / 2 — 100 %.** Quedan dos mejoras anotadas en Pendiente.

# Reporte — La bitácora dice qué regla de la base rechazó una escritura

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h26`, sobre #1193
- Peldaño de evidencia alcanzado: `TESTED`. Falta la CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Queda la regla y el lugar; como error si es de las que cuidan el libro | `gradlew :plataforma:comun-web:check` | PASS |
| H1.S1.M2 | Los 17 recorridos entran a la base con el rol de su servicio | `gradlew integrationTest --tests '*ArranqueYRecorrido*'` | PASS, 17 de 17 |

## A medias
ninguna

## Pendiente
- Anotar también el código de las cuatro reglas que saltan al confirmar, con una prueba que use un disparador diferido real.
- Anotar el código de las reglas que usan su propio `ERRCODE`.

## Evidencia
```text
gradlew :servicios:*:integrationTest --tests '*ArranqueYRecorrido*'    BUILD SUCCESSFUL in 6m 32s · pruebas 17 rojas 0
gradlew :plataforma:comun-web:check, más el recorrido de kyc            BUILD SUCCESSFUL in 56s · pruebas 240 rojas 0
sabotaje, anotar el texto entero    pruebas 5 rojas 5
sabotaje, sin nivel de error        pruebas 5 rojas 2
sabotaje, sin el lugar              pruebas 5 rojas 5
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Después de la corrida de los 17 se agregó la comprobación de que el usuario empieza con `svc_`; con ella se repitió sólo kyc.
- La lista de reglas que se anotan como error está escrita en el código. Una regla nueva del libro hay que sumarla ahí.

## Desvíos del plan
ninguno

## Riesgos residuales
- `R-AUD-01` responde 422 y su código queda en la bitácora.
- `R-AUD-05`, `R-AUD-12`, `R-BIL-01` y `R-REP-03` se comprueban al confirmar la transacción: responden 500, como antes, y la bitácora las anota como error sin decir qué regla fue. Lo encontró la revisión independiente.

## Decisiones y ambigüedades
- Se anotan como error `R-AUD-01`, `R-AUD-05`, `R-AUD-12`, `R-BIL-01` y `R-REP-03`: lo que sólo se agrega y lo que tiene que cuadrar. Lo confirma R4.
