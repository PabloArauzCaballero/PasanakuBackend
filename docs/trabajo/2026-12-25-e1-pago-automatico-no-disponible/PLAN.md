# Plan — Los textos no ofrecen un pago automático que todavía no existe

- Fecha: 2026-12-25 · Servicio: `aportes` (solo textos) · Predecesor: #1126 · Origen: pedido de F1
- Resultado observable: quien lee el catálogo del backoffice o el CU-21 sabe que el pago automático todavía no está.
- Kill-test: buscar «pago automatico» en el catálogo y no encontrar que no está disponible.

## Alcance
- IN: el contrato de `aportes`, CU-21 y los catálogos que salen de ellos. OUT: el pago automático (#1061), que al encenderse saca estos textos.
- Ambigüedades: ninguna.

## H1 — Textos ciertos
**CA:** Dado el pago automático apagado, cuando alguien lee su descripción, entonces dice que todavía no está disponible. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — Los textos
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contrato y CU-21 | Lo dicen | `grep -rn "todavia no disponible" servicios/aportes/src/main/resources/openapi` | HECHO |
| H1.S1.M2 | Catálogos | Regenerados, sin diferencias pendientes | generadores y verificadores | HECHO |
