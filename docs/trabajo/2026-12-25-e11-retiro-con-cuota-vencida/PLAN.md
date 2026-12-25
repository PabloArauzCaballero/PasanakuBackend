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
**DoD:** pruebas con PostgreSQL y rol real. **Estado:** A MEDIAS (falta el PR)

### H1.S1 — Servidor
**CA:** el del hito. **DoD:** las filas. **Estado:** A MEDIAS (falta el PR)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `aportes` informa lo vencido por fecha, también en gracia | Vence hoy: no; venció ayer: sí | `*CU21CuotasDelRetirado*` | HECHO |
| H1.S1.M2 | El retiro se rechaza con AP-CU65-06 y el importe | Sigue activo y con su cupo; al pagarla, puede irse | `*CU65RetiroConCuotaVencida*` | HECHO |
| H1.S1.M3 | Si `aportes` no responde, no se retira a nadie | 503 AP-CU65-07 | `*GruposRetiroWebTest*` | HECHO |
| H1.S1.M4 | El traspaso tampoco la saltea | Rechazo de CU-64 por mora | `*TraspasoKycDelEntranteWebTest*` | HECHO |
| H1.S1.M5 | Un camino nuevo que saque a alguien hace fallar una prueba | Lista cerrada de quienes escriben una salida | `test --tests '*SalidasDelGrupo*'` | HECHO |
| H1.S1.M7 | Antes de pedirlo, la persona ve cuánto se le devolvería y desde cuándo (pedido de la orquestadora) | La misma cuenta que el pedido; no escribe; nadie ve la ajena | `*CU65RetiroConCuotaVencida*`, `*GruposRetiroWebTest*` | A MEDIAS: corriendo |
| H1.S1.M6 | Regresión, controles y PR | 0 fallos | suites y URL | A MEDIAS: regresión y controles en verde; falta abrir el PR, que espera turno |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La medianoche entre preguntar y escribir | Una cuota vence en el medio | Si cambió el día, se pide de nuevo |
