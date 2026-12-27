# Plan — El cierre diario se puede hacer y guarda el saldo de ese día (condición 238)

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Predecesor: [corrida 10](../2026-12-25-e15-corrida-10/PLAN.md)
- Resultado observable: Contabilidad cierra un día terminado desde el backoffice, y el saldo sellado de cada cuenta es el que
  tenía en el libro a la medianoche de La Paz de ese día.
- Kill-test: cerrar un día pasado con el JSON real de `aportes`, y comparar el saldo sellado con el libro cortado a medianoche.

## Alcance
- IN: lectores de respuestas entre servicios en modo estricto; corte del saldo diario; orden de los cierres; su contrato y bóveda.
- OUT: mayor, sumas y saldos; reapertura de un día; control diario del libro.
- Ambigüedades registradas:
  - Orden de los cierres: la bóveda pide saldos encadenados y no dice qué pasa con un día salteado. Supuesto: se cierran en orden
    y sin huecos; el primero lo elige Contabilidad. A confirmar con Contabilidad.
  - Margen de 5 minutos después de medianoche antes de poder cerrar. A confirmar con Contabilidad.

## H1 — El cierre diario funciona y dice la verdad
**CA:** Dado un día terminado, cuando Contabilidad lo cierra, entonces queda cerrado y cada saldo sellado es el del libro al fin de ese día.
**DoD:** suites de núcleo y aportes en verde; pruebas nuevas en rojo sin el arreglo.
**Estado:** EN CURSO

### H1.S1 — Leer la respuesta de los otros servicios
**CA:** Un campo que el productor agrega no rompe al consumidor. **DoD:** pruebas dirigidas. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `RecaudoDelDiaPorHttp` lee la respuesta real de `aportes` con el lector estricto | el pacto sale del controlador real y se lee | `contractTest` del núcleo (`RecaudoDelDiaContratoTest`) y `RecaudoDiarioWebTest`, rojo antes | HECHO |
| H1.S1.M2 | Los otros lectores del núcleo sin tolerancia | todos ignoran lo que no conocen | `LectoresDeOtrosServiciosTest`, rojo antes | HECHO |

### H1.S2 — El saldo de ese día
**CA:** El saldo sellado coincide con el libro cortado a medianoche de La Paz. **DoD:** pruebas dirigidas. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Saldo y retenido al fin del día, por cuenta | un movimiento de las 23:59:59 entra y uno de las 00:00:00 no | `CU51SaldoDelDiaTest`, rojo antes | HECHO |
| H1.S2.M2 | Orden de los cierres | uno salteado o anterior al último se rechaza con AP-CU51-09 | `CU51OrdenDeCierresTest` | HECHO |
| H1.S2.M3 | Dos cierres a la vez | un solo cierre y los dos reciben el mismo | `CU51OrdenDeCierresTest` | HECHO |
| H1.S2.M4 | El extracto acepta el cierre nuevo | no lo marca como descuadrado | `*CU15*` | HECHO |
| H1.S2.M5 | Asientos sin confirmar, por el día de La Paz | un borrador de las 21:00 cuenta en su día | `CU51OrdenDeCierresTest` | HECHO |

### H1.S3 — Contrato, bóveda y operación
**CA:** Lo escrito dice lo que hace. **DoD:** verificadores en verde. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | CU-51, contrato y texto del backoffice con AP-CU51-09 | el código está en los tres | `verificar_boveda.py`, `verificar_criterios.py` | HECHO |
| H1.S3.M2 | Cómo cerrar los días atrasados | pasos, rol, orden y comprobación | documento en `docs/operacion` | HECHO |

## Hallazgo fuera de alcance
CU-50 pide que el día esté cerrado y CU-51 pide la custodia conciliada para cuadrar: ningún cierre real puede quedar cuadrado. Y
CU-50 compara contra el dinero electrónico de ahora, no el de ese día. Es decisión de Contabilidad; no traba el cierre ni el extracto.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un cierre viejo guardó el saldo del momento | Extracto trabado | El extracto sigue aceptando esa forma |
| Una transacción larga que empezó antes de medianoche | Falta un movimiento en la foto | Margen antes de poder cerrar |
