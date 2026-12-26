# Reporte — El cierre diario se puede hacer y guarda el saldo de ese día (condición 238)

> **AVANCE: 9 / 9 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: última unión (corrida 10)
- Peldaño de evidencia alcanzado: `TESTED`. Falta repetirlo por pantalla con los servicios reales (lo hace E4).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El núcleo lee la respuesta real de `aportes`; antes la rechazaba siempre | `:servicios:nucleo-financiero:contractTest`, `:servicios:aportes:webTest --tests '*RecaudoDiario*'` | PASS, rojo antes |
| H1.S1.M2 | Los otros tres lectores del núcleo sin tolerancia (actividad en grupos, nombre del titular, representante) | `--tests '*Lectores*'` | PASS, rojo antes. Hoy no fallaban: el otro servicio manda justo esos campos |
| H1.S2.M1–M5 | Saldo y retenido al fin del día, orden, dos a la vez, extracto y asientos por el día de La Paz | `:servicios:nucleo-financiero:integrationTest --tests '*CU51*' --tests '*CU15*'` | PASS, rojo antes |
| H1.S3.M1 | Bóveda, contrato y texto del backoffice con `AP-CU51-09` | `verificar_boveda.py`, `verificar_criterios.py`, `verificar_seguridad.py` | PASS |
| H1.S3.M2 | [Cómo ponerse al día](../../operacion/cierre-diario-atrasado.md) | las tres consultas, contra la base de prueba | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- [Rojo y verde](./evidencia/01-rojo-y-verde.txt)
- Artifact de capturas: ninguno: sin cambio visual (solo dos textos de error).

## Dinero (regla 91.6)
- **Asientos:** el cierre no genera ninguno; guarda una foto por cuenta.
- **Idempotencia:** cerrar dos veces devuelve el mismo cierre y no cambia la foto, aunque se haya movido plata en el medio.
- **Cuadre:** en cinco días seguidos, cada saldo guardado es igual al del libro de ese día y la suma de todos también.
- **Reversa:** un reverso es un movimiento del día en que se registra; no cambia un día cerrado.
- **Redondeo:** no hay divisiones.

## No cubierto
- El recorrido por pantalla con los servicios reales, y los días atrasados de TEST.
- Un movimiento que empezó antes de medianoche y tarda más de cinco minutos en guardarse no entraría en la foto. No hay prueba.

## Desvíos del plan
- `asiento sin confirmar` se buscaba por el día en hora universal: uno de las 21:00 no frenaba su día. Se corrigió acá.

## Riesgos residuales
- **Ningún cierre real puede quedar «cuadrado»:** CU-50 pide el día cerrado y CU-51 pide la custodia conciliada. Además CU-50 compara
  contra el dinero electrónico de ahora. No traba el cierre ni el extracto; hay que decidir el orden.
- Los cierres de antes guardaron el saldo del momento. Están sellados y no se corrigen.

## Decisiones y ambigüedades
- Los días se cierran en orden y sin saltear; el primero lo elige Contabilidad. A confirmar con Contabilidad.
- Se puede cerrar desde las 00:05. A confirmar con Contabilidad.
