# Reporte — Quien se retira deja de deber las cuotas que no habían vencido (E11)

> **AVANCE: 9 / 9 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h9` (sobre #1048)
- Peldaño de evidencia alcanzado: `VERIFIED` en `aportes`, con servicios reales y un banco simulado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Se anulan las que vencen desde el día del retiro; las vencidas antes se siguen debiendo; ninguna anulada entra en mora | `integrationTest --tests '*CU21CuotasDelRetirado*'` | PASS, 5/0 |
| H1.S1.M2 | Con una parte pagada, la cuota queda en lo que se pagó y esa plata sigue en el recaudo | ídem | PASS |
| H1.S1.M3 | Si solo faltaba esa cuota, sale un único aviso de período recaudado | ídem | PASS |
| H1.S1.M4 | Si la apertura del período se procesa después del retiro, la cuota nace anulada | ídem | PASS |
| H1.S1.M5 | Pacto y lectura; sin clave, cabecera o fecha válida se rechaza | `test --tests '*PactoParticipanteRetirado*'` | PASS, 2/0 |
| H1.S2.M1 | Con servicios reales, se va debiendo la cuota en curso: ANULADO, sin mora, y el turno siguiente se entrega con Bs 200 | `ciclo_central_recorrido.py --con-retiro` | PASS, `evidencia/recorrido.txt` |
| H1.S1.M6 | Una cuota con un pago esperando el débito no se toca; cuando el pago se resuelve, un trabajo cada diez minutos la anula o la deja pagada | `integrationTest --tests '*CU21CuotasDelRetirado*'` | PASS |
| H1.S2.M2 | Regresión de `aportes` y `grupos` y controles del repositorio | suites completas | PASS, 0 fallos, `evidencia/regresion.txt` |
| H1.S2.M3 | El recorrido lee el resultado del pago cuando el saldo ya se debitó | `ciclo_central_recorrido.py --con-retiro` | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Seguridad y dinero
- No mueve plata ni toca el mayor: cambia lo que se debe. Cada cambio deja una fila en `comun.bitacora_evento`, sin importes.
- Amenaza: borrar una deuda real. Control: solo cuotas con vencimiento desde el día del retiro, con la condición en la escritura y la
  cuota bloqueada en el mismo orden que un pago. Prueba: la cuota vencida queda viva y pasa a mora.
- Idempotencia: el mismo aviso dos veces, y otro aviso de la misma persona, no cambian nada.

## Para desplegar
- Después de #1048 y de #1052 (la cuota se confirma con el débito), o junto con ellos. El tema `aportaya.grupos.participante_retirado` ya existe.
- El oyente lee el tema desde el principio, así que también anula las cuotas de quienes ya se habían ido. Antes, mirar la
  consulta 8 de `docs/trabajo/2026-12-25-e11-ciclo-termina/evidencia/antes-de-desplegar.sql`.

## Evidencia
- `evidencia/recorrido.txt`, `evidencia/regresion.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Un retiro procesado con mucho atraso, cuando la cuota ya pasó a mora: la cuota se anula igual, pero el expediente que
  `garantia` abrió no se cierra solo. La consulta 8 cuenta esos casos.
- TEST, un banco real y la app en pantalla.

## Desvíos del plan
- El código se escribió antes que el plan, mientras corría el recorrido del PR 1.
- El primer recorrido con retiro pasó sin ejercitar esto: la persona ya había pagado y no había nada que anular. Se cambió para que se
  vaya debiendo.

- El recorrido falló tres veces antes de pasar, siempre en la cuota del período 1 y por el propio recorrido: leía la cuota sin esperar el
  débito, que con #1052 dejó de ser inmediato, y después buscaba el estado del pago en la columna y no en su historial. El producto
  estaba bien en las tres.

## Riesgos residuales
- La bolsa del turno siguiente sale con una cuota menos. Esa diferencia se completa en el tercer PR, con lo que se junta en el turno de
  quien se fue: 3 personas y Bs 100 dan 700 que entran, 500 que salen, 100 para completar y 100 para devolver.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | Quién lo confirma |
|---|---|---|
| La cuota que vence el mismo día del retiro | Se anula | El usuario |
| Lo pagado en parte | No se devuelve ahora; cuenta como aportado | El usuario |
