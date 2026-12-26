> **AVANCE: 4 / 5 — 80 %.**

# Reporte — Que una restitución pendiente se vea

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h9`
- Peldaño: servidor `REGRESSION_VERIFIED`; pantalla `TESTED` con respuestas simuladas y mirada en seis combinaciones.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Un reverso que no se pudo hacer sale como `PENDIENTE_DE_RESTITUCION`, sin fecha de ejecución, y no entre los ejecutados | `CU14ReversosTest`, base real | PASS |
| H1.S1.M2 | Contrato 2.2.0 y lo que se genera de él | guardias | PASS |
| H1.S1.M3 | La pantalla de reversos lo muestra con palabras, hace cuánto espera y con filtro propio | `listado-de-reversos.spec.ts` (174 pruebas de Operación en verde) y capturas | PASS |
| H1.S1.M5 | «Saldo cargado», «retirado» y los demás totales del tablero ya no restan un reverso que no movió plata | `CUIndicadoresFinancierosTest`: antes daba 700 en vez de 1000 | PASS |

## A medias
### H1.S1.M4 — Alarma por antigüedad (ALR-19)
- Qué anda: el pendiente ya se ve y se filtra en la pantalla.
- Qué no anda: nadie recibe un aviso si se queda esperando.
- Qué falta exactamente: la regla, su función de conteo y su procedimiento.
- Dónde quedó: va en la rama `-h10`, porque necesita las alarmas de #1026, que todavía no está en `dev`.

## Pendiente
ninguna

## Evidencia
[Pruebas con base real](./evidencia/pruebas.txt). Suite de `nucleo-financiero` con cobertura:
```text
BUILD SUCCESSFUL in 5m 22s
```
- Capturas: tres anchos y dos temas, con filas inventadas, sin errores de consola y sin desborde horizontal. No están publicadas en un artifact de CI.

### Seguridad (90.6)
- Amenaza: que el dato lo vea quien no debe. Control: el mismo permiso de siempre, `AUDITORIA_LEER`, que tiene Tesorería. No se agregan campos.
- Resultado: `ContabilidadControllerWebTest` en verde (dentro de la suite). Riesgo residual: ninguno nuevo.

### Dinero (91.6)
Solo lectura: no hay asientos, claves de idempotencia, reversas ni redondeos nuevos. El importe viaja con su moneda, como antes.

## No cubierto
- La pantalla contra el servidor real.

## Desvíos del plan
- Se había pedido un consumidor del evento. No hizo falta: el pendiente ya está guardado por `nucleo-financiero` en la misma transacción que lo emite.

## Riesgos residuales
- Los indicadores ya publicados de días anteriores no se recalculan: si hubo un caso así, ese día quedó con un total menor.
- El valor nuevo del estado rompe a un cliente que tenga la lista cerrada. El único es el backoffice, que cambia en este mismo PR.
- La pantalla dice «sin moneda» junto al importe aunque el servidor ya la manda. Es de antes y no se tocó.

## Decisiones y ambigüedades
- **Para Pablo:** cómo se cierra una restitución (se cobra, se perdona o la asume la empresa). Hasta entonces queda pendiente, no se cobra sola, no marca mora y no afecta a
  la persona. Tampoco se puede volver a intentar el reverso: la base admite uno por transacción (R-BIL-15).
