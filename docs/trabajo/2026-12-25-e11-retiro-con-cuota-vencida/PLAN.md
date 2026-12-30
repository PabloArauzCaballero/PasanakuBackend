# Plan — Con una cuota vencida nadie sale del grupo sin pagarla (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: el reparto al terminar el grupo (-h12)
- Rama: `claude/e11-libro-asientos-20261225-h14`. Decisión de la orquestadora para TEST; el descuento completo queda para producción.
- Resultado observable: quien pide retirarse con una cuota vencida recibe un rechazo que dice cuánto debe, y sigue en el grupo.
- Kill-test: hoy una cuota vencida que todavía está en gracia no cuenta como deuda. La persona se va, la cuota no se anula y el grupo no
  termina nunca.

## Hallazgos
- Los únicos caminos que sacan a alguien son el retiro (CU-65) y el traspaso (CU-64). Expulsión y reemplazo no existen en `grupos`. Cerrar
  la billetera o la cuenta se rechaza mientras la persona siga en un grupo.
- Si `aportes` no responde, `grupos` recibía «debe 0, aportó 0» y el retiro pasaba.

## Alcance
- IN: servidor (`aportes` informa lo vencido por fecha; `grupos` lo exige en los dos caminos).
- OUT: la app y el aviso a soporte (rama siguiente); el descuento y `garantia` (producción, con E4).

## H1 — No se sale debiendo una cuota vencida
**CA:** Dada una persona con una cuota vencida, cuando pide irse por cualquier camino, entonces se rechaza con el importe y sigue adentro.
**DoD:** pruebas con PostgreSQL y rol real. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Servidor
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `aportes` informa lo vencido por fecha, también en gracia | Vence hoy: no; venció ayer: sí | `*CU21CuotasDelRetirado*` | HECHO |
| H1.S1.M2 | El retiro se rechaza con AP-CU65-06 y el importe | Sigue activo y con su cupo; al pagarla, puede irse | `*CU65RetiroConCuotaVencida*` | HECHO |
| H1.S1.M3 | Si `aportes` no responde, no se retira a nadie | 503 AP-CU65-07 | `*GruposRetiroWebTest*` | HECHO |
| H1.S1.M4 | El traspaso tampoco la saltea | Rechazo de CU-64 por mora | `*TraspasoKycDelEntranteWebTest*` | HECHO |
| H1.S1.M5 | Un camino nuevo que saque a alguien hace fallar una prueba | Lista cerrada de quienes escriben una salida | `test --tests '*SalidasDelGrupo*'` | HECHO |
| H1.S1.M7 | Antes de pedirlo, la persona ve cuánto se le devolvería y desde cuándo (pedido de la orquestadora) | La misma cuenta que el pedido; no escribe; nadie ve la ajena | `*CU65RetiroConCuotaVencida*`, `*GruposRetiroWebTest*` | HECHO |
| H1.S1.M6 | Regresión, controles y PR | 0 fallos | suites y URL | HECHO (2026-12-30, plata-hecha): PR #1162 fusionado, `9ab76f4d8c` en `dev` (ancestro de `origin/dev`, comprobado con git). Regresión de hoy: backend completo, `verificar_*.py` en verde. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |

## H2 — Cada cuota se devuelve una sola vez (P1 de R1)
**CA:** Dada una cuota de quien se fue, cuando se reembolsa, se reversa y termina el grupo, en cualquier orden o a la vez, entonces la
persona recibe a lo sumo lo que aportó. **DoD:** pruebas con PostgreSQL y rol real, regla en la base. **Estado:** HECHO (2026-12-30, plata-hecha)
### H2.S1 — Núcleo y aportes
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | La base no admite una segunda devolución de un aporte cerrado (R-BIL-51) | Reembolso, cierre y reverso rechazados | `*CU215UnaSolaDevolucion*` | HECHO |
| H2.S1.M2 | El cierre descuenta lo reembolsado antes y el reembolso posterior se rechaza para siempre | Nunca más de lo aportado; diez vueltas a la vez | la misma | HECHO |
| H2.S1.M3 | `aportes` deshace el reembolso que el libro no hizo, y no deja pedir otro | Cuota pagada otra vez, una sola vez | `*CU19CierreDelGrupo*` | HECHO |
| H2.S1.M4 | Los reembolsos anteriores quedan atados a su aporte | Aplicado dos veces, una fila | `*CU215UnaSolaDevolucion*` | HECHO |
| H2.S1.M5 | Si la cuenta que vio la persona cambió, no se retira y la ve de nuevo | AP-CU65-08 | `*CU65RetiroConCuotaVencida*` | HECHO |

## H3 — Al cerrar el grupo, todo cuadra o se ve (P1 de R2 y R1, condición 135)
**CA:** Dado cualquier orden de pagos, débitos, retiros, reembolsos, reversos y cierre, también a la vez, cuando el grupo termina,
entonces cada persona recibe lo que le toca, el grupo queda en cero y lo que no cuadre lo ve Tesorería.
**DoD:** historias al azar contra PostgreSQL y rol real. **Estado:** HECHO (2026-12-30, plata-hecha)
### H3.S1 — Un solo lugar para lo devuelto y un cierre que se retoma
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Lo devuelto de un movimiento, por todas las vías juntas, no supera su importe (R-BIL-51, para cualquier movimiento) | Cada par de vías, en los dos órdenes y a la vez, y en partes | `*CU14UnaSolaDevolucion*`, `*CU215UnaSolaDevolucion*` | HECHO |
| H3.S1.M2 | No se sale con un pago sin acreditar | AP-CU65-05 en la consulta previa y en el pedido | `*CU65RetiroConCuotaVencida*`, `*CU21EstadoDelParticipante*` | HECHO |
| H3.S1.M3 | El cierre descuenta la deuda, no un tope viejo, y nombra a todo retirado que no cobró | El aviso lleva `deuda`, también de quien se fue en cero | `*CU65RepartoDelCierre*`, `*ConsumidorDeReparto*` | HECHO |
| H3.S1.M4 | El cierre se guarda y se retoma; lo tardío se devuelve; la plata sin dueño queda a la vista de Tesorería (R-BIL-52) | Lista con motivo e importe; 401 y 403 | `*CU215RepartoDelCierre*`, `*RepartosPorRevisarWeb*` | HECHO |
| H3.S1.M5 | La invariante con historias al azar | 25 en serie y 25 a la vez; sin el control fallan | `*CU215InvarianteDelCierre*` | HECHO |
| H3.S1.M6 | Consulta de solo lectura con lo ya devuelto de más, para el despliegue | Corre sobre el esquema de TEST | `evidencia/antes-de-desplegar.sql` | HECHO |
| H3.S1.M7 | El mismo control, para una alarma (ALR-35, la regla la escribe E6) | Da 0; con un caso forzado da 1 | `*CU14UnaSolaDevolucion*` | HECHO |
| H3.S1.M8 | El reintento del retiro, ya afuera, recibe el mismo 201 (T2) | Misma clave, mismo retiro; la de otra persona, nada | `*GruposRetiroWeb*`, `*CU65RetiroConCuotaVencida*` | HECHO |
| H3.S1.M9 | La cuota reembolsada de quien ya se fue no se le vuelve a cobrar (T2) | Queda anulada; si el libro no hizo el reembolso, como estaba | `*CU19CierreDelGrupo*` | HECHO |
| H3.S1.M10 | Lo aportado se mira por participación: quien se fue, volvió y cobró no figura como quien no cobró (P1 de R2) | Reingreso, dos salidas y aportes de antes; también en las historias al azar | `*CU215CierreQueSeRetoma*`, `*CU215InvarianteDelCierre*` | HECHO |

## H4 — Un reembolso solo pedido no frena la reversa (condición 172)
**CA:** Dado un pago con un reembolso, cuando un operador reversa ese pago en cualquier orden o a la vez, entonces la plata vuelve una sola
vez, la cuota queda pendiente si volvió, y nadie pierde por un reembolso que solo estaba pedido.
**DoD:** pruebas con PostgreSQL, en los dos servicios, que fallan sin el arreglo. **Estado:** HECHO (2026-12-30, plata-hecha)
### H4.S1 — Solo cuenta como devuelto lo que se devolvió
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Con un reembolso pedido, la reversa se aplica y el pedido se cierra «atendido por la reversa» con su aviso | Cuota PENDIENTE, pedido RECHAZADO, no se puede aprobar después | `*CU19ReversaDelPago*` | HECHO |
| H4.S1.M2 | Con un reembolso aprobado que el libro no hizo, la cuota termina igual lleguen como lleguen los dos avisos | Los dos órdenes, repetidos y a la vez: PENDIENTE y una sola devolución | la misma | HECHO |
| H4.S1.M3 | El reverso dice qué pago devolvió, para no tocar otro del mismo importe | Dos pagos iguales: cambia el reversado | `*CU14PactoConAportes*` y la misma | HECHO |
| H4.S1.M4 | La cuota reversada de quien ya se fue no se le vuelve a cobrar | Queda anulada | la misma | HECHO |
| H4.S1.M5 | Consulta de solo lectura con los casos que ya pasaron | Da 1 con el caso viejo y 0 sin él | `evidencia/cuotas-pagadas-con-la-plata-devuelta.sql` | HECHO |
| H4.S1.M7 | Si se reversa el reembolso mismo, la cuota vuelve a figurar pagada (aparecio al revisar la regla) | Pagada una vez, y se puede devolver de nuevo | la misma | HECHO |
| H4.S1.M6 | Regresión de `aportes` y `nucleo-financiero` | 0 fallos | suites completas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La medianoche entre preguntar y escribir | Una cuota vence en el medio | Si cambió el día, se pide de nuevo |
