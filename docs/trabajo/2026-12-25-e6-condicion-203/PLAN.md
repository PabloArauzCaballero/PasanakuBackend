# Plan — Condición 203: una recarga pagada tarde nunca queda en silencio

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-25-recarga-pagada-tarde` (#1107) y `docs/trabajo/2026-12-25-pago-qr-sin-aplicar` (#1079)
- Resultado observable: quien paga una recarga con el banco sin contestar, o después de vencer, ve su saldo una sola vez; si no se puede sumar, lo sabe Tesorería y lo sabe la persona.
- Kill-test: los casos de T2 (pagada justo antes de vencer, después de vencer, aviso repetido, banco caído).

## Alcance
- IN: #1107 y #1079 sobre la corrida 8; alarma ALR-55; aviso `RECARGA_SIN_ACREDITAR` a la persona.
- OUT: adaptador de una pasarela real; a dónde vuelve la plata que no se puede acreditar (lo decide el usuario).
- Ambigüedades registradas: ninguna nueva.

## H1 — Nunca en silencio
**CA:** Dada una recarga que el banco cobró, cuando se conoce tarde, entonces se acredita una sola vez o queda visible para Tesorería con alarma y aviso a la persona.
**DoD:** suites de nucleo-financiero, aportes y notificaciones, contratos y controles del CI en verde.
**Estado:** HECHO

### H1.S1 — Unir y completar
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir #1079 y #1107 sobre `-h28` | Los topes y el libro conservan las dos reglas | `:servicios:nucleo-financiero:integrationTest` → 0 fallas | HECHO |
| H1.S1.M2 | Alarma ALR-55 | Cuenta lo pendiente y calla al resolverse, con el rol real | `CU174AlarmaDePlataSinAcreditarTest` y `probar_con_el_rol.py` → 0 | HECHO |
| H1.S1.M3 | Aviso a la persona, una vez por cobro | Dice que la recibimos y que no pague de nuevo | `AvisosQueFaltabanRepositorioTest` → verde | HECHO |
| H1.S1.M4 | ALR-11 vigila los asientos de los pagos por aplicar | El contrato lo exige | `:plataforma:comun-pruebas:contractTest` → 0 | HECHO |
| H1.S1.M5 | Banco caído al pagar justo antes de vencer, y aviso repetido | Se acredita una sola vez cuando vuelve | `CU174AlarmaDePlataSinAcreditarTest` → verde | HECHO |
