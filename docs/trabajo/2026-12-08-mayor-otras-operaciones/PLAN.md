# Plan — Mayor: operaciones de dinero que no generan asiento

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-11-21-f1-integridad-mayor`
- Resultado observable: queda escrito qué operaciones de dinero (aportes, retenciones, entregas, deducciones, garantía, comisión, reembolso) asientan en el mayor y cuáles no; las que se puedan cerrar sin decisión de negocio generan su asiento cuadrado, idempotente y reversible.
- Kill-test: buscar en `servicios/*/src/main` una operación que mueva un importe y no tenga asiento ni consumidor del evento que lo propone. Si el inventario (H1.S1.M1) la lista y nadie la cubre, el mayor sigue incompleto.

## Alcance
- IN: este directorio y, para lo que se implemente, `servicios/nucleo-financiero` y el servicio emisor del hecho.
- OUT: el asiento de la RECARGA (lo hace la sesión de la rama `claude/impl2-recarga-mayor-20261208`); esquema fuera del modelo (regla 97).
- Ambigüedades: qué cuenta del plan de cuentas corresponde a cada operación es decisión contable (no se inventa el plan: regla 97.5.4 y `ConsumoDeAsientos`, «sin mapeo no se registra»).

## H1 — Inventario y cierre de las operaciones sin asiento
**CA:** Dado el código de `dev`, cuando se lee el inventario, entonces cada operación de dinero figura con su asiento actual (ruta) o con su brecha, y cada brecha tiene microtarea.
**DoD:** inventario en `evidencia/inventario.md` con rutas `archivo:línea`.
**Estado:** TODO

### H1.S1 — Inventario
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventariar por operación (aporte, retención, entrega, deducción, garantía, comisión, reembolso, retiro) el asiento que genera hoy | Cada operación con ruta o brecha | `evidencia/inventario.md` existe y cubre las 8 | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Docker no corre Testcontainers | Sin integración Java | Probar el esquema/trigger con `psql` sobre PG16 local y declararlo |
