> **AVANCE: 9 / 9 — 100 %.**

# Reporte — El tope de retiro por día y por mes frena, y todos cambian de día a la medianoche de La Paz

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h23` (sale de `dev` 9046448f5)
- Peldaño: `TESTED` con PostgreSQL real. Falta el recorrido por HTTP con los servicios reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Medido en rojo sobre `dev`: diez retiros de 150 con tope de 1.000 pasaban los diez (1.500). R1 lo midió por su lado: 240 con tope de 100 | `*CU11TopeDelRetiro*` | 2 fallas, [evidencia/rojo-sobre-dev.txt](./evidencia/rojo-sobre-dev.txt) |
| H1.S1.M2 | Ahora entran seis (900) y cuatro se rechazan. Con 600 usados entra 400,00 y no 400,01 | `*CU11TopeDelRetiro*` | PASS |
| H1.S1.M3 | Rechazado o reversado, el cupo vuelve una vez y en su ventana: pedido el último día del mes y rechazado el 1, baja el mes viejo | `*CU11CupoDelRetiroVuelve*` | PASS |
| H1.S1.M4 | Día y mes en hora de La Paz: a las 20:00 sigue siendo el mismo día; a las 00:00 empieza otro | `*CU11CupoDelRetiroVuelve*` | PASS |
| H1.S1.M5 | El retiro del negocio tiene el mismo freno, sobre su propia cuenta | `*CU149TopeDelRetiro*` | PASS |
| H1.S1.M6 | Puesta al día contada; dos veces da lo mismo | `*CU11CupoDelRetiroVuelve*` | PASS |
| H1.S1.M8 | Transferir: 19:59, 20:01 y 23:59 son el mismo día, a las 00:01 empieza otro; el mes termina a las 24:00 del último día. El día del cambio, 700 de la noche anterior y 200 de hoy cuentan una vez cada uno, en su día y en el mes | `*CU40HoraDeLaPaz*` | PASS |
| H1.S1.M9 | De la revisión de R5: el reverso de un retiro pagado se deja escrito; lo pedido justo a las 00:00:00 cuenta en un solo día; ir a otro nivel de diligencia y volver no regala cupo al transferir, recargar ni pagar por QR | `*CU11CupoDelRetiroVuelve*`, `*CU40HoraDeLaPaz*` | PASS |
| H1.S1.M7 | Regresión de `nucleo-financiero` y `auditoria` | cinco corredores | 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos | No cambian: esto decide si el retiro se admite. Un rechazo no retiene ni crea la orden |
| Idempotencia | Repetir la clave devuelve la misma orden y no usa cupo otra vez. Un segundo rechazo no devuelve nada |
| Cuadre | Lo consumido es la suma de las órdenes de la ventana. No hay un contador aparte que pueda separarse de ellas |
| Reversa | Un retiro pagado y reversado (CU-14) devuelve el cupo |
| Redondeo | No hay divisiones |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- El recorrido por HTTP con los servicios reales y el servidor de TEST.
- El arranque con `RETIROS_CUPO_PONER_AL_DIA=true`: se probó lo que ejecuta, no el disparador.

## Desvíos del plan
- Se sumó el cambio de día de los otros movimientos, a pedido de la orquestadora.
- Al acreditar una recarga, el tope se evalúa antes de escribir en el libro y no después. El resultado es el mismo: si no entra, no se escribe nada.
- Corregido antes de la revisión: el primer commit buscaba el límite vigente con la fecha de La Paz, y uno cargado de noche no frenaba hasta la medianoche. Tiene su prueba.

- De la revisión de R5: el reverso de un retiro pagado también se deja escrito en `consumo_limite`, y el fin de la ventana es el último microsegundo del día. Antes, lo pedido justo a las 00:00:00 contaba en los dos días.

## Riesgos residuales y deuda
- **El día del despliegue, quien ya pasó su tope no podrá retirar hasta el día o el mes siguiente.** Se cuenta antes con la consulta de `docs/operacion/cupo-de-retiros.md`.
- Cada movimiento consulta el libro de esa billetera para su día y su mes. No se midió con volumen.
- Al reversar una transferencia, una recarga o un pago por QR el cupo ya vuelve, pero `consumo_limite` lo muestra recién con el próximo movimiento. El freno usa el correcto.

## Decisiones y ambigüedades
- Lo consumido se calcula de las órdenes (retiros) o del libro (lo demás), en vez de sumar y restar un contador: así la devolución no se puede duplicar y los retiros anteriores cuentan solos.
- El importe que cuenta es el pedido, con el costo incluido, que es el que CU-40 ya comparaba.
- Cerrar la billetera no es otra salida: exige saldo cero, así que hay que retirar antes.
- Ambigüedades: ninguna.
