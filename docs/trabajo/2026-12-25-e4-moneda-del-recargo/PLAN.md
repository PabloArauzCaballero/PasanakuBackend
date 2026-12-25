# Plan — El tope del recargo por mora dice en qué moneda está (condición 156)

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: ninguno
- Resultado observable: una cuota en otra moneda no recibe un recargo topado con un importe pensado en bolivianos.
- Kill-test: una cuota de USD vencida, con la política sembrada (tope 100). Hoy genera un recargo topado en 100 USD.

## Hechos
- `politica_mora.tope_recargo` y `valor_recargo` (si es FIJO) son importes sin moneda (regla 91.1.2). `RecargoDeLasVencidas` les pone la de la cuota.
- La única política sembrada es global; su semilla no vuelve a correr si la tabla tiene filas.

## Alcance
- IN: columna `moneda`, completar la política sembrada, exigirla en las nuevas, no recargar si no coincide.
- OUT: tasas, topes y cálculo; una política para dólares.
- Ambigüedad: se toma que el tope sembrado de 100 está en BOB (así lo describen sus pruebas y la condición). A confirmar con Pablo.

## H1 — El recargo no mezcla monedas
**CA:** Dada una cuota vencida, cuando la política está en otra moneda o no dice cuál, entonces no se crea recargo y las demás cuotas siguen. **DoD:** suite de `aportes`; esquema nuevo y sobre una base existente. **Estado:** A MEDIAS: falta el CI y la revisión

### H1.S1 — Dato y cálculo
**CA:** la moneda del tope sale de la política. **DoD:** los de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Columna `moneda` y política sembrada completa | base nueva y existente terminan iguales; una política nueva sin moneda se rechaza | aplicar el esquema en las dos | HECHO |
| H1.S1.M2 | El cálculo rechaza monedas distintas | falla, no convierte | `RecargoDeMoraTest` | HECHO |
| H1.S1.M3 | El trabajo diario saltea esa cuota y sigue | cero recargos en ella, uno en la siguiente | `CU21RecargosDiariosTest` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La base existente queda sin moneda y deja de recargar | se frenan todos los recargos | se completa al aplicar y se prueba sobre una base sembrada antes |
