> **AVANCE: 28 / 29 — 96,6 %.**

# Reporte — Con una cuota vencida nadie sale del grupo sin pagarla (E11)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h14` (sobre -h12, el reparto del cierre)
- Peldaño de evidencia alcanzado: `VERIFIED` en `grupos` y `aportes`, con los 17 servicios reales, Kafka y un banco simulado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `aportes` informa lo vencido por fecha de La Paz: lo de ayer sí, aunque esté en gracia; lo de hoy no | `*CU21CuotasDelRetirado*` | PASS |
| H1.S1.M2 | El retiro se rechaza con AP-CU65-06 y el importe. La persona sigue en el grupo con su cupo; al pagar, puede irse | `*CU65RetiroConCuotaVencida*` | PASS |
| H1.S1.M3 | Si `aportes` no responde, no se retira a nadie (503, AP-CU65-07) | `*GruposRetiroWebTest*` | PASS |
| H1.S1.M4 | El traspaso tampoco la saltea, ni siquiera en gracia | `*TraspasoKycDelEntranteWebTest*` | PASS |
| H1.S1.M5 | Si alguien agrega otro camino que saque a una persona, una prueba falla | `*SalidasDelGrupo*` | PASS |
| H1.S1.M7 | Antes de pedirlo, la persona ve cuánto se le devolvería y desde cuándo, con la misma cuenta que el pedido; no escribe y nadie ve la ajena | `*CU65RetiroConCuotaVencida*`, `*GruposRetiroWebTest*`, recorrido | PASS |
| H2.S1.M1 y M2 | Una cuota se devuelve una sola vez, por reembolso, por reverso o al terminar el grupo, en cualquier orden y a la vez; lo impone la base | `*CU215UnaSolaDevolucion*` | PASS |
| H2.S1.M3 | Si el libro no hizo un reembolso aprobado, `aportes` lo pasa a RECHAZADO y la cuota recupera lo pagado | `*CU19CierreDelGrupo*` | PASS |
| H2.S1.M4 | Los reembolsos de antes de la regla quedan atados a su aporte al aplicar el esquema | `*CU215UnaSolaDevolucion*` | PASS |
| H2.S1.M5 | Si la cuenta cambió desde que la persona la vio, no se retira y la ve de nuevo (AP-CU65-08) | `*CU65RetiroConCuotaVencida*` | PASS |
| H3.S1.M1 | Lo devuelto de un movimiento, por reembolso, reverso y cierre juntos, no supera su importe. Vale para cuotas, compras, cobros por QR y transferencias; lo impone la base | `*CU14UnaSolaDevolucion*`, `*CU215UnaSolaDevolucion*` | PASS |
| H3.S1.M2 | Con un pago sin acreditar no se sale: AP-CU65-05 | `*CU65RetiroConCuotaVencida*` | PASS |
| H3.S1.M3 | El aviso del cierre lleva lo que debía cada uno y nombra a todo retirado que no cobró | `*CU65RepartoDelCierre*` | PASS |
| H3.S1.M4 | El cierre se guarda y se retoma solo; lo que se debita tarde se devuelve; la plata sin dueño la ve Tesorería | `*CU215RepartoDelCierre*` | PASS |
| H3.S1.M5 | 50 historias al azar, la mitad con todo a la vez: nadie recibe de más y el grupo queda en cero | `*CU215InvarianteDelCierre*` | PASS |
| H3.S1.M6 | Consulta de solo lectura que cuenta lo ya devuelto de más, por moneda | `evidencia/antes-de-desplegar.sql` | PASS sobre el esquema de TEST |
| H3.S1.M7 | `fn_ops_devoluciones_de_mas()`: cuántos movimientos volvieron de más, sin decir cuáles ni cuánto; se calcula al consultarla | `*CU14UnaSolaDevolucion*` | PASS |
| H3.S1.M8 | Repetir el retiro con la misma clave después de irse devuelve el mismo 201; antes daba 403 | `*GruposRetiroWeb*` | PASS |
| H3.S1.M9 | La cuota reembolsada de quien ya se fue queda anulada; antes volvía a deberse y podía ir a mora | `*CU19CierreDelGrupo*` | PASS |
| H3.S1.M10 | Quien se va de un grupo y vuelve tiene dos participaciones, y cada una va por separado: no se le devuelve lo que puso con la que cobró | `*CU215CierreQueSeRetoma*`, `*CU215InvarianteDelCierre*` | PASS |
| H4.S1.M1 | Con un reembolso solo pedido, la reversa se aplica: la cuota queda pendiente, el pedido se cierra como atendido por la reversa, sale su aviso y ya no se puede aprobar | `*CU19ReversaDelPago*` | PASS |
| H4.S1.M2 | Con un reembolso aprobado que el libro no hizo, la cuota termina pendiente en los dos órdenes, repetido y a la vez | `*CU19ReversaDelPago*` | PASS |
| H4.S1.M3 | El aviso del reverso dice qué pago devolvió: con dos pagos iguales cambia el que corresponde | `*CU14PactoConAportes*`, `*CU19ReversaDelPago*` | PASS |
| H4.S1.M4 | La cuota reversada de quien ya se fue queda anulada; antes volvía a deberse | `*CU19ReversaDelPago*` | PASS |
| H4.S1.M5 | Consulta de solo lectura con las cuotas que figuran pagadas y cuya plata ya volvió | `evidencia/cuotas-pagadas-con-la-plata-devuelta.sql` | PASS sobre el esquema de TEST y el de ahora |
| H4.S1.M7 | Si se reversa el reembolso mismo, la cuota vuelve a figurar pagada, una sola vez | `*CU19ReversaDelPago*` | PASS |
| H4.S1.M6 | Regresión de los dos servicios que cambian | suites completas | PASS: 712 y 1424, 0 fallos |

## A medias
### H1.S1.M6 — Regresión, controles y PR
- Qué anda: `grupos` 857, `aportes` 712, `nucleo-financiero` 1424 y `entregas` 514 pruebas, 0 fallos y 0 salteadas; los controles de documentación, seguridad y roles.
- Qué no anda: no hay PR.
- Qué falta exactamente: que F1 dé el turno y confirme las versiones de contrato (`aportes` 3.1.0, `nucleo-financiero` 3.19.0, `grupos` 3.5.0), y abrir el PR.
- Dónde quedó: rama subida, compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| La app: ver cuánto debe, pagar y hablar con soporte | Rama siguiente | Nada; depende de la pantalla de tickets de #983 |
| Descontar la cuota del reparto en vez de exigirla | PRODUCCIÓN | El contrato de `garantia`, con E4 |

## Evidencia
- `evidencia/recorrido.txt`: alguien intenta irse con la cuota vencida en gracia y no puede; después se va, el grupo termina, cobra y el
  grupo queda en cero.
- `evidencia/regresion.txt`: conteos y tres mutaciones, cada una detectada por su prueba.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El recorrido con los servicios juntos lo corrió T2 sobre `da2b271b9`, antes de unir con la rama de integración: pedido y reversa, a la
  vez, con `aportes` apagado y contra el cierre del grupo, todo PASA. Sobre esta unión no se repitió todavía.
- En el recorrido, `transparencia` no pudo leer el mayor para sellar el período y su aviso quedó en la cola de fallidos. Pasa en todas las
  corridas de hoy en este entorno, también en las anteriores a H3. No se investigó la causa.
- En el recorrido no se combinaron reembolso y reverso: eso está probado con PostgreSQL y los roles reales, no con todos los servicios.
- El alta completa de quien vuelve a entrar al grupo: el reingreso está probado en `nucleo-financiero`, no recorriendo las pantallas.
- En el recorrido, el paso «paga la cuota y entonces puede irse»: ahí la fecha se mueve con un doble. Está probado con PostgreSQL.
- La medianoche exacta: si cambió el día entre la consulta y la escritura se pide de nuevo (AP-CU65-05). Un período que abre en ese mismo
  instante lo cubre el control que ya existía de cuotas sin confirmar.

## Desvíos del plan
- H4 no estaba en el plan: T2 encontró que un reembolso solo pedido frenaba la reversa en `aportes` cuando el libro ya la había hecho. Las
  pruebas que fijaban ese comportamiento se cambiaron por el requisito nuevo.
- H2 no estaba en el plan: R1 encontró que una cuota podía devolverse por el cierre y por un reembolso (300 de 200).
- H3 tampoco: R2 encontró que una cuota debitada tarde podía quedar en el grupo sin dueño, y R1 que un reembolso y un reverso no se
  descontaban entre sí. La regla pasó de «una vez por aporte» a un único registro por movimiento original.
- Se sumó la consulta previa (H1.S1.M7) y R-BIL-41 pasó a R-BIL-50, a pedido de la orquestadora.
- El plan pedía revisar expulsión, cierre de cuenta y bloqueo. Expulsión y reemplazo no existen en `grupos`. El cierre de la billetera y el
  de la cuenta ya se rechazan mientras la persona siga en un grupo. El bloqueo no la saca del grupo. Por eso el control es una lista cerrada.

## Lo que ya existía cuando se aplica la regla
- **Reembolsos hechos antes:** el esquema los ata a su aporte por el pago que nombra su movimiento, así que el cierre los descuenta. Uno
  cuyo pago no se pudiera leer quedaría sin fila: `evidencia/antes-de-desplegar.sql` los cuenta y tiene que dar cero.
- **Grupos ya terminados:** todavía no se les repartió nada, porque el reparto nace en este paquete. Se cierran cuando se reparten.
- **Reversos hechos antes:** también se anotan. Si algo ya se devolvió de más, queda registrado como fue y la consulta lo cuenta: es
  plata a revisar por una persona, no se corrige sola.
- **Quien no se fue:** reembolsarle una cuota le vuelve a generar la deuda, como hoy.

## Riesgos residuales
- **Reversar un reverso** devuelve la plata al grupo, y `aportes` no se entera: la cuota sigue pendiente. Viene de antes y no se cambió.
- **Entre que se aprueba un reembolso y el libro lo recibe** una reversa todavía puede ganar. En ese caso vale la reversa y el reembolso se
  cierra solo. Una vez que el libro lo hizo, la reversa se rechaza y dice por qué. Nunca salen los dos.
- **Las cuotas que ya quedaron mal** no se corrigen solas: la consulta las lista y las resuelve Tesorería.
- **El aviso a la persona** ya se publica, pero `notificaciones` todavía no lo consume (lo hace E12). Mientras tanto le llega el de la cuota
  que volvió a estar pendiente, no el del reembolso cerrado.
- **Aportes anteriores a esta versión** no dicen con qué participación se hicieron. Si esa persona tuvo una sola en el grupo, se le
  atribuyen; si tuvo dos, no se adivina: la plata queda a la vista de Tesorería.
- **Reverso sin saldo:** cuando la billetera de donde sale no alcanza, queda una obligación de restitución y no se mueve plata. Un reembolso
  posterior de esa cuota sí paga. Si además alguien salda la obligación a mano, la persona cobra dos veces: va en la guía de Tesorería.
- Pedir un reembolso responde 201 y el contrato de `aportes` dice 200. Viene de antes y no se cambió acá.
- Un reverso no se hace por lo que queda: si ya se reembolsó una parte, se rechaza entero. Lo que falte se devuelve con otro reembolso.
- El rescate de una inversión no pasa por este registro: devuelve capital y ganancia, y lo cuida R-BIL-39.
- `aportes` tiene que desplegarse antes que `grupos`. Con un `aportes` anterior, `grupos` toma la mora como vencido y no ve lo que está en
  gracia ni los pagos sin acreditar.

## Decisiones y ambigüedades
- Quien ya cobró sigue recibiendo AP-CU65-02, con todo lo que le falta aportar: es más que la cuota vencida, y ningún código cambia de
  significado.
- Regla provisoria para TEST, decidida por la orquestadora. La definitiva se confirma antes de producción.
