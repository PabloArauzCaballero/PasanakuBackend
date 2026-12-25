> **AVANCE: 5 / 5 — 100 %.**

# Reporte — El rechazo por límite dice cuánto se puede todavía

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h47`, sobre la corrida 5 (#1169)
- Peldaño de evidencia alcanzado: `REGRESSION_VERIFIED` en el servidor, por HTTP y con PostgreSQL real. Sin la app ni TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El menor disponible entre las ventanas; agotado o pasado, 0.00; por cantidad o sin tope, no va | `*EvaluacionDeTope*` | PASS |
| H1.S1.M2 | El 422 de un retiro lo trae como dato, y pedir justo eso entra | `*CU40CuantoQueda*` | PASS |
| H1.S1.M5 | Decimal exacto en cadena con su moneda; es el límite de quien paga, nunca el de quien recibe; ni en la bitácora ni en el evento | `*CU40CuantoQueda*` | PASS |
| H1.S1.M3 | Repetir un retiro con la misma clave y otro código devuelve el mismo, hecho o rechazado, y no gasta el nuevo | `*CU11OtraEvidencia*` | PASS |
| H1.S1.M4 | Regresión de `nucleo-financiero` y barrido | cinco corredores, `testBarrido` | PASS |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: la app (E2).

## Dinero (regla 91.6)
1. **Asientos:** ninguno nuevo ni cambiado.
2. **Idempotencia:** `CU11OtraEvidenciaTest`: cuatro envíos con la misma clave, una orden y un código gastado.
3. **Cuadre:** el rechazo no mueve nada; pedir justo lo que queda entra y después queda 0.00.
4. **Reversa:** no aplica.
5. **Redondeo:** no hay divisiones; el importe sale con dos decimales exactos o la operación falla.

## Seguridad (regla 90.6)
- Amenaza: que el importe de una persona quede en los registros, o que quien paga sepa algo del límite de quien recibe.
- Control: el importe salió del mensaje, que iba a la bitácora y al evento; solo se evalúa el límite de la billetera que paga.
- Prueba: las tres de `CU40CuantoQuedaTest`.
- Riesgo residual: lo que ya estaba escrito en registros de antes de este cambio sigue ahí hasta que venzan.

## Evidencia
- `evidencia/pruebas.txt`.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Con la app, y en TEST.
- `lint` y `test:front` de los dos paquetes de Flutter: no hay `dart` en este contenedor. Los corre el CI.

## Desvíos del plan
- El plan era solo sumar el dato. Al mirar dónde terminaba el texto apareció que el importe iba a la bitácora y al evento, y se sacó de ahí.

## Riesgos residuales
- Una app vieja que muestre `mensaje` ya no dice cuánto queda.

## Decisiones y ambigüedades
- Ambigüedades: ninguna.
