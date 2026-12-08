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
**Estado:** A MEDIAS — inventario hecho (peldaño `DISCOVERED`); las cuatro brechas esperan una decisión contable. No hay Docker en esta sesión: ninguna se podría cerrar con integración real aunque se tomara la decisión hoy

### H1.S1 — Inventario
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventariar por operación (aporte, retención, entrega, deducción, garantía, comisión, reembolso, retiro) el asiento que genera hoy | Cada operación con ruta o brecha | `evidencia/inventario.md` existe y cubre las 8 | HECHO |

### H1.S2 — Brechas halladas (cada una exige una decisión contable previa)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `tarifas.comision_devengada` asienta D CXC comisiones (`1.2.01`) / H ingreso / H impuesto por pagar, con moneda, origen `COMISION`, idempotente | Un devengo genera un asiento cuadrado; el mismo evento dos veces no duplica; el evento sin mapeo se rechaza | `integrationTest` de `nucleo-financiero` + `tarifas` (requiere Docker) → `evidencia/m1-comision.txt` | HECHO — decisión tomada por la opción recomendada (patrón de #787/entregas: la propuesta viaja en el evento con cuentas LÓGICAS y la registra `ConsumoDeAsientos`): `COMISIONES_POR_COBRAR`=1.2.01, `INGRESO_COMISIONES`=4.1, `IMPUESTO_POR_PAGAR`=2.2.01 (impuesto ENTERO a una cuenta; el devengo no trae el desglose IVA/IT), solo BOB. El evento NO lleva `cuentaIngresoId` (98.1). Contabilidad confirma códigos (A5) |
| H1.S2.M2 | `aportes.reembolso_ejecutado` genera el contra-asiento del aporte | El reembolso ejecutado deja un asiento que revierte `SALDO_GRUPOS`/`SALDO_USUARIOS` o la cuenta de salida | `integrationTest` de `nucleo-financiero` (requiere Docker) → `evidencia/m2-reembolso.txt` | HECHO — decisión tomada por la opción recomendada: el reembolso VUELVE A LA BILLETERA del participante (R8-27 «devuelto en la billetera»), no sale al banco. `ConsumoDeReembolsos`: transacción `DEVOLUCION` + asiento inverso del aporte original por el importe reembolsado, una vez por evento y por `reembolso-ejecutado:<id>`; solo canal `BILLETERA_MOVIL`; evento ampliado (aditivo) con `reembolsoId`, `grupoId`, `moneda`, `canal`. Pablo confirma la decisión |
| H1.S2.M3 | Línea de deducciones en el asiento de la entrega | La entrega neta explica cada deducción (regla 91.3.4) | `integrationTest` de `entregas` y `nucleo-financiero` → `evidencia/m3-deducciones.txt` | HECHO — el asiento de `entregas.desembolso_acreditado` pasa a D `POZO_GRUPO` (neto + deducciones) / H `DESEMBOLSO_CONFIRMADO` (neto) / H `DEDUCCION_<TIPO>` por cada deducción vigente (se leen de `entregas.deduccion_entrega`). Decisión por la opción recomendada: una cuenta lógica por tipo, SIN código por omisión (97.5.4): una entrega con deducciones no se asienta hasta que contabilidad mapee su tipo (AP-CU24-02, probado). Sin deducciones el asiento no cambia. Sigue sin existir un caso de uso que CREE deducciones (fuera de alcance: decisión de producto de qué se deduce) |
| H1.S2.M4 | Movimientos del fondo de garantía en el mayor | Un movimiento del fondo deja asiento, o queda declarado que el fondo es un libro aparte | `integrationTest` de `garantia` | BLOQUEADO — DECISION_REQUIRED: P-04 retiró los consumidores `garantia.*` a propósito (`ConsumidorDeAsientosKafka.java:44-48`); ¿el mayor debe ver el fondo? Responde: Pablo / contabilidad |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Docker no corre Testcontainers | Sin integración Java | Probar el esquema/trigger con `psql` sobre PG16 local y declararlo |
