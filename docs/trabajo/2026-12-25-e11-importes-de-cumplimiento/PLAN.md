# Plan — E11: importes legibles en Cumplimiento

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`apps/backoffice`, `rutas/cumplimiento`) · Predecesor: ninguno
- Rama: `claude/e11-libro-asientos-20261225-h22`, sobre dev 9c52b00de
- Resultado observable: en Descargos el importe se lee «Bs 1.240,50», como en el resto del backoffice, y no «1240.50 BOB».
- Kill-test: buscar en `rutas/cumplimiento` un importe armado pegando `.monto` y `.moneda`.

## Alcance
- IN: los cuatro lugares encontrados (lista y ficha de Descargos, descarga y búsqueda de las colas y de Bloqueos).
- OUT: servidor, otros módulos.
- Ambigüedades: ninguna.

## H1 — Un solo formato de importe en Cumplimiento
**CA:** Dado un expediente con importe, cuando alguien lo mira, lo busca o lo descarga, entonces lo ve con el formato común.
**DoD:** specs de Cumplimiento, lint y capturas miradas. **Estado:** HECHO

### H1.S1 — Reusar `montoComoSeVe`
**CA:** ningún formateador nuevo. **DoD:** los de H1. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lista y ficha de Descargos | Se lee «Bs 1.240,50» | `ng test --include='src/app/rutas/cumplimiento/**'` PASS | HECHO |
| H1.S1.M2 | Colas y Bloqueos, en búsqueda y descarga | Lo descargado dice lo mismo que la tabla | ídem | HECHO |
| H1.S1.M3 | Capturas de Descargos | Miradas en tres anchos y dos temas | e2e PASS | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Una planilla que lea la descarga esperaba «1240.50 BOB» | Deja de poder sumar esa columna | Se dice en el reporte; las bandejas de Operación ya descargan así |
