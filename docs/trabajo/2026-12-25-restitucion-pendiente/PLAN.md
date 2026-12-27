# Plan — Que una restitución pendiente se vea

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Rama: `claude/e6-observabilidad-proveedores-20261225-h9` · Predecesor: ninguno
- Resultado observable: Tesorería ve en Operación → Reversos qué reversos no se pudieron hacer porque la plata ya se gastó, y hace cuánto.
- Kill-test: un reverso sin saldo aparece hoy como «Ejecutado», con fecha de ejecución. No se ejecutó nada.

## Hallazgo
Cuando la cuenta que recibió la plata ya la gastó, CU-14 no reversa: guarda la fila en `reverso_transaccion` (estado `EJECUTADO`, sin
`transaccion_reverso_id`) y emite `nucleo_financiero.restitucion_requerida`. Ese evento no tiene quien lo escuche, y el listado mostraba la fila
como ejecutada.

## Alcance
- IN: `listarReversos` (estado derivado, filtro y fecha), la pantalla de reversos, el caso de uso CU-14 y la alarma por antigüedad (ALR-19, en la rama de
  las alarmas).
- OUT: cobrar la restitución, marcar mora o tocar a la persona: lo decide Pablo. La tabla y el evento no cambian (la moneda del evento la suma E1).

## Decisiones
| Decisión | Por qué |
|---|---|
| No hay consumidor ni tabla nueva | La fila ya se guarda en la misma transacción que el evento; copiarla sería una segunda fuente (91.1.5) |
| El estado se deriva al leer | `reverso_transaccion` es append-only: no se reescribe |

## H1 — El pendiente se ve
**CA:** Dado un reverso que no se pudo hacer por falta de saldo, cuando Tesorería abre Reversos, entonces lo ve como pendiente de restitución, con su
antigüedad, y puede filtrar solo esos.
**DoD:** pruebas con base real, de la pantalla y visual. **Estado:** A MEDIAS (falta la alarma, que va en su rama)

SIMULACION-65: no hay bloqueo. aceptado | limite | invalido se ejercitan sobre la base real.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El servidor informa `PENDIENTE_DE_RESTITUCION` | Sale con ese estado, sin fecha de ejecución, y no entre los ejecutados | `CU14ReversosTest` | HECHO |
| H1.S1.M2 | El contrato y lo que se genera de él | Las guardias no encuentran diferencias | guardias | HECHO |
| H1.S1.M3 | La pantalla lo muestra con su antigüedad | Se distingue sin depender del color | `listado-de-reversos.spec.ts` y capturas | HECHO |
| H1.S1.M4 | Alarma por antigüedad (ALR-19), en la rama `-h10`, sobre las alarmas de #1026 | Suena a las 25 horas y no a las 2 | base inyectada | HECHO (cierre 2026-12-27): ALR-19 suena a las 25 h y no a las 2 (`probar_con_el_rol.py`) |
| H1.S1.M5 | El tablero no le resta un reverso que no movió plata (hallazgo de R1) | El total queda igual | `CUIndicadoresFinancierosTest` | HECHO |
