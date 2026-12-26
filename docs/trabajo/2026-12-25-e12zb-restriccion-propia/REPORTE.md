# Reporte — Cada persona consulta su propia restricción (condición 253)

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h30` · Destino: PRODUCCIÓN
- Peldaño de evidencia alcanzado: `VERIFIED` para el pedido de ingreso por el enlace del grupo; `TESTED` para el resto.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `consultarRestriccion` contesta solo a la propia persona; 403 a cinco combinaciones de rol y permiso, 401 sin sesión, sin leer nada | `CobranzaControllerWebTest` | PASS |
| H1.S1.M2 | El pacto con `grupos` no cambia | `RestriccionVigenteProductorContratoTest`, `HechosRestriccionGarantiaContratoTest` | PASS |
| H1.S1.M3 | garantia 5.5.0, con el 403 documentado | `scripts/regenerar.sh`, `verificar_*` | 0 |
| H1.S2.M1 | Con `garantia` sin responder nadie entra y la respuesta es 503 `AP-CU68-21` con `Retry-After`; repetir un pedido ya hecho devuelve el mismo. grupos 3.13.0 | `:servicios:grupos:build`, `integrationTest`, `contractTest`, `testBarrido` | PASS |
| H1.S2.M2 | `grupos` y `garantia` reales por HTTP: 201 sin restricción, 422 con restricción, 503 con `garantia` caída y 201 al reintentar | [evidencia](./evidencia/admision-con-los-dos-servicios.txt) | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
$ ./gradlew spotlessCheck testBarrido contractTest :servicios:garantia:build :servicios:garantia:integrationTest :servicios:grupos:test :servicios:grupos:webTest
garantia: 576 pruebas, 0 fallos, 0 errores, 0 salteadas
grupos: 880 pruebas, 0 fallos, 0 errores, 0 salteadas
$ los 21 pasos de «La boveda y el esquema no divergen»
rojos 0
```

## No cubierto
- Aceptar una invitación personal y postular directo con `garantia` caída, con los servicios reales: cubierto por pruebas. En el recorrido, `transparencia`, `identidad` y `aportes` fueron dobles.

## Desvíos del plan
- Las pruebas de la forma de la respuesta consultaban a otra persona con `GRUPO_ADMINISTRAR`; ahora consultan la propia.

## Riesgos residuales
- Cuando es `identidad` quien no responde, `grupos` sigue diciendo que falta nivel de verificación (`AP-CU68-02`). Es previo y queda fuera de este alcance.

## Decisiones y ambigüedades
- El personal no usa esta ruta: ve la restricción en el expediente.
