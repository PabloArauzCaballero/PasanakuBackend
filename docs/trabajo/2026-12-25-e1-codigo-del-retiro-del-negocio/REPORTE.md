> **AVANCE: 6 / 6 — 100 %.**

# Reporte — El código del retiro del negocio vale solo para ese retiro

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h25` (sobre #1085)
- Peldaño: `TESTED` con PostgreSQL real y firma verificada. **La condición 108 no se cierra solo con esto: el portal tiene que pedir el código con `ligadura`.**

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Un código para 100 no sirve para 900, ni para otra cuenta bancaria, otra billetera u otra clave: AP-CU11-07 y nada retenido | `*CU149RetiroConfirmado*` | PASS |
| H1.S1.M2 | Se gasta con la orden. Si el retiro se rechaza, el mismo código sirve después; usado, no sirve para otro; dos envíos a la vez dan la misma orden | `*CU149RetiroConfirmado*` | PASS |
| H1.S1.M3 | Apagada la exigencia, vale uno sin ligar, nunca uno de otro retiro. Fuera de un perfil de prueba no arranca | `*CU149RetiroConfirmado*`, `*ArranqueSimulaciones*` | PASS |
| H1.S1.M4 | El contrato dice con qué se arma la `ligadura` | `verificar_criterios.py` y los demás | rc=0 |
| H1.S1.M6 | Los envíos de la misma clave a la vez, unos con el código bueno y otros con uno malo, ya no se traban. Sin el arreglo, en persona alguno recibía AP-BD-05 y en negocio la base cortaba la transacción ([evidencia/rojo-la-traba.txt](./evidencia/rojo-la-traba.txt)) | `*CU149RetiroConfirmado*`, `*CU11RetiroSimultaneo*` | PASS |
| H1.S1.M5 | Regresión de `nucleo-financiero` y barrido del repo | cinco corredores, `testBarrido` | 0 fallas |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: el portal (E9), y después `SOCIOS_RETIRO_EXIGIR_LIGADO=true` en TEST.

## Seguridad (regla 90.6)
| Punto | Respuesta |
|---|---|
| Amenaza | Quien consigue un código de retiro lo usa por otro importe, o cambia antes la cuenta bancaria |
| Control | `ConfirmacionDeRetiroDeSocio`: el servidor arma la ligadura con lo que va a ejecutar. Si la cuenta cambia en el medio, el código no vale |
| Prueba | Siete rechazos y el cambio de cuenta entre la confirmación y la orden |
| Riesgo residual | Mientras el interruptor esté en `false` en TEST, un código sin ligar sigue valiendo para cualquier importe |

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos | No cambian: esto decide si el retiro se admite |
| Idempotencia | Repetir la clave devuelve la misma orden, sin pedir otro código ni retener dos veces |
| Cuadre y reversa | No cambian |
| Redondeo | No hay divisiones |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- El recorrido por HTTP con `identidad` real y el portal. El emisor de las pruebas es un doble que firma de verdad.

## Desvíos del plan
- M6 salió de la revisión de R5: se tomaba la clave antes que la billetera, al revés que CU-11. Alcanzaba también al retiro de una persona, que ya estaba en `dev`.
- La rama trae #1095, a pedido de F1, para correr un solo CI.
- La guardia de producción mira también el interruptor equivalente del retiro de una persona (`aportaya.retiro.exigir-step-up-ligado`), que existía sin control.

## Riesgos residuales y deuda
- El alta de la cuenta bancaria del negocio sigue usando un código que no dice qué cuenta. No sirve para retirar una vez usado, pero convendría ligarlo.

## Decisiones y ambigüedades
- El interruptor de la convivencia es propio del negocio, para no aflojar el retiro de las personas mientras llega el portal.
- Ambigüedades: ninguna.
