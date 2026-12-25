> **AVANCE: 11 / 12 — 91,7 %.**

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

## A medias
### H1.S1.M6 — Regresión, controles y PR
- Qué anda: `grupos` 846, `aportes` 674 y `nucleo-financiero` 1305 pruebas, 0 fallos y 0 salteadas; los controles de documentación, seguridad y roles.
- Qué no anda: no hay PR.
- Qué falta exactamente: que F1 dé el turno y confirme las versiones de contrato (`aportes` 3.1.0, `grupos` 3.5.0), y abrir el PR.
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
- En el recorrido, el paso «paga la cuota y entonces puede irse»: ahí la fecha se mueve con un doble. Está probado con PostgreSQL.
- La medianoche exacta: si cambió el día entre la consulta y la escritura se pide de nuevo (AP-CU65-05). Un período que abre en ese mismo
  instante lo cubre el control que ya existía de cuotas sin confirmar.

## Desvíos del plan
- H2 no estaba en el plan: R1 encontró que una cuota podía devolverse por el cierre y por un reembolso (300 de 200).
- Se sumó la consulta previa (H1.S1.M7) y R-BIL-41 pasó a R-BIL-50, a pedido de la orquestadora.
- El plan pedía revisar expulsión, cierre de cuenta y bloqueo. Expulsión y reemplazo no existen en `grupos`. El cierre de la billetera y el
  de la cuenta ya se rechazan mientras la persona siga en un grupo. El bloqueo no la saca del grupo. Por eso el control es una lista cerrada.

## Lo que ya existía cuando se aplica la regla
- **Reembolsos hechos antes:** el esquema los ata a su aporte por el pago que nombra su movimiento, así que el cierre los descuenta. Uno
  cuyo pago no se pudiera leer quedaría sin fila: `evidencia/antes-de-desplegar.sql` los cuenta y tiene que dar cero.
- **Grupos ya terminados:** todavía no se les repartió nada, porque el reparto nace en este paquete. Se cierran cuando se reparten.
- **Un aporte que llega después del cierre** no está cerrado: se devuelve con un reembolso común.
- **Quien no se fue** queda fuera de R-BIL-51: reembolsarle una cuota le vuelve a generar la deuda, como hoy.

## Riesgos residuales
- Una cuota con el pago en proceso sigue contando como vencida hasta que se acredita: la persona espera unos segundos y vuelve a pedirlo.
- `aportes` tiene que desplegarse antes que `grupos`. Con un `aportes` anterior, `grupos` toma la mora como vencido y no ve lo que está en
  gracia.

## Decisiones y ambigüedades
- Quien ya cobró sigue recibiendo AP-CU65-02, con todo lo que le falta aportar: es más que la cuota vencida, y ningún código cambia de
  significado.
- Regla provisoria para TEST, decidida por la orquestadora. La definitiva se confirma antes de producción.
