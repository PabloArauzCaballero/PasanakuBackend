# Plan — dec6-corr-h3a: filas abiertas de H3.S1 y H3.S2 del plan de correcciones

- Fecha: 2026-12-10 · Repos afectados: este (aportes, nucleo-financiero, entregas, contratos, docs) · Predecesor: `docs/trabajo/2026-11-21-plan-correcciones/PLAN.md` (H3.S1, H3.S2), sesiones dec3-b y dec5
- Rama: `claude/dec6-corr-h3a-20261210` desde `origin/pablo/tren-20261209`, con las ramas `dec5-*` que tocan el plan ya integradas
- Resultado observable: el cobro por QR queda asentado en el mayor; el «confirmado» del pozo sale del mayor; el pago tardío no deja dinero sin aplicar; el pago automático existe; la entrega sale sola hasta el proveedor y el aviso firmado entra por HTTP.
- Kill-test: un cobro por QR sigue marcándose `CANAL_SIN_BILLETERA` y no deja asiento.

## Alcance
- IN: filas abiertas de H3.S1 (M3, M4, M5, M6) y H3.S2 (M1, M2) del plan de correcciones. M3 de S2 y M4 de S2 ya están HECHO (dec5).
- OUT: H3.S3 (garantía), cualquier adaptador real de pasarela/proveedor (D30: se contrata después), iPhone, parámetros financieros sin fuente.
- Ambigüedades y supuestos (todos «a confirmar con Pablo»):
  - S1.M3 contrapartida del QR: **Debe** cuenta del plan de la billetera puente de custodia (lo que el banco custodia, la misma de la recarga) / **Haber** `SALDO_GRUPOS` (o la cuenta del destino, fondo) — recomendación contable coherente con CU-10 y con 91.5 (nada pasa por el organizador). Contador confirma el plan de cuentas.
  - S1.M4 pago automático: opt-in por persona; se dispara **al vencer la cuota** (no antes) y, si el saldo no alcanza, no cobra, queda la cuota pendiente y se avisa; nunca deja saldo negativo.
  - S1.M5 el mayor es la fuente: `saldoDelPozo(grupoId, moneda)` lo expone `nucleo-financiero`; `aportes` lo consume por puerto con doble en tres niveles.
  - S1.M6 pago tardío: se aplica primero a la deuda con el fondo (si la hay), el excedente a la cuota pendiente; si no hay ninguna de las dos, se acredita a la billetera de la persona (nunca queda sin aplicar).
  - S2.M1 la autorización y la emisión del desembolso pasan a ser automáticas tras el fondeo; los endpoints de acto humano devuelven 410.

## H1 — Cierre de filas abiertas
**CA:** Dado el estado descrito, cuando se ejercitan los caminos, entonces cada fila cumple su CA con los tres niveles (correcto, límite, inválido) y queda declarado qué se probó contra un doble.
**DoD:** pruebas dirigidas con salida literal en `evidencia/`, gates a mano antes del PR.
**Estado:** HECHO (ver REPORTE.md: peldaño TESTED)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | H3.S1.M3: asiento del QR en `nucleo-financiero` | El cobro por QR deja un asiento Debe custodia / Haber pozo y movimiento de billetera; duplicado una vez | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeAportes*'` → `evidencia/h3s1m3-qr-junit.xml` | HECHO |
| H1.M2 | H3.S1.M5: `saldoDelPozo` del mayor + puerto, adaptador y pacto en `aportes` | El recaudo coincide con el mayor | `CU132SaldoDelPozoTest`, `SaldoDelPozoPactoWebTest`, `SaldoDelPozoPorHttpTest`, `CU132RecaudoTest` → `evidencia/h3s1m5-*` | HECHO |
| H1.M3 | H3.S1.M6: pago tardío | Nunca queda dinero sin aplicar | `CU100PagoTardioTest`, `CUConsumoDeAportesTardioTest`, `RepartoDelPagoTardioTest` → `evidencia/h3s1m6-*` | HECHO |
| H1.M4 | H3.S1.M4: pago automático opcional | Opt-in, al vencer, sin saldo negativo | `PagoAutomaticoRepositorioTest`, `PagoAutomaticoWebTest` → `evidencia/h3s1m4-*` | HECHO |
| H1.M5 | H3.S2.M2: endpoint del aviso firmado | `POST /desembolsos/avisos/{proveedor}` entrega al caso de uso | `AvisoDeDesembolsoWebTest`, `AvisoDeDesembolsoSinProveedorWebTest` → `evidencia/h3s2m2-*` | HECHO |
| H1.M6 | H3.S2.M1: saga automática de la entrega | Ningún endpoint mueve la entrega a mano | `CU133DesembolsoAutomaticoTest`, `CU133EntregaAutomaticaHastaLaOrdenTest`, webTests de los 410 → `evidencia/h3s2m1-*` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| 40+ pruebas dependen de los actos humanos de la entrega | H1.M6 grande | resultó acotado: 11 pruebas web se reescribieron por la retirada de los endpoints; las de caso de uso no cambian |
