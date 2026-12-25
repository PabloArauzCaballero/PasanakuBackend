# Plan — No dejar acusado a quien pagó mientras se le abría el expediente

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: #1019 (chocaba con la solución que ya entró a `dev`)
- Resultado observable: quien pagó, o a quien se le reprogramó la cuota, no queda con un expediente por mora abierto.
- Kill-test: las dos pruebas nuevas contra `dev` 9c52b00de, que fallan.

## Alcance
- IN: los dos casos que `dev` no cubría; que un expediente anulado por error nuestro no cuente como reincidencia.
- OUT: avisarle a la persona que su expediente quedó anulado (necesita un evento y un aviso nuevos).
- Ambigüedades registradas: ninguna.

## H1 — Solo con deuda de verdad
**CA:** Dada una cuota que se paga mientras se abre el expediente, cuando termina la apertura, entonces el expediente queda anulado y no cuenta como antecedente.
**DoD:** suite de `garantia` y controles en verde.
**Estado:** HECHO

### H1.S1 — Revisar después de abrir
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Volver a preguntar después de abrir, con marca durable | Anulado si se pagó; el reintento termina la revisión si `aportes` se cae | `:servicios:garantia:integrationTest --tests '*CU25AvisoViejo*'` → verde | HECHO |
| H1.S1.M2 | No abrir sin días de mora | Cuota reprogramada: ningún expediente | ídem | HECHO |
| H1.S1.M3 | El anulado no es reincidencia | `expedientesPreviosDe` da 0 | ídem | HECHO |

### H1.S2 — Que haya días de mora de verdad (P1 de la revisión)
**CA:** Dada una cuota que la corrida diaria pasó a mora, cuando `garantia` pregunta, entonces `aportes` contesta los días reales y el expediente se abre.
**DoD:** suites de `aportes` y `garantia` en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `aportes` cuenta los días al contestar | 1 el día siguiente a la gracia, 20 a los 20 días, 0 sin mora | `:servicios:aportes:integrationTest --tests '*CU25DiasDeMora*'` → verde | HECHO |
| H1.S2.M2 | Una sola regla para saber si una cuota está en mora: queda saldo y terminó la gracia (la de `claude/e16-mora-sin-vencer-20261225`, unida acá) | En gracia se reintenta; si deja de estarlo mientras se abre, se anula | `:servicios:garantia:integrationTest --tests '*CU25*'` → verde | HECHO |
| H1.S2.M3 | La cuota anulada de quien se retiró no se debe | `aportes` contesta saldo 0 aunque la fila lo conserve | `:servicios:aportes:integrationTest --tests '*CU25DiasDeMora*'` → verde | HECHO |
