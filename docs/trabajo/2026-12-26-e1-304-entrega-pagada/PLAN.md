# Plan — 304, la entrega pagada guarda su fecha y su monto

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: ninguno (sale de f8fd5e2f6)
- Resultado observable: al confirmarse el pago de un turno, la entrega dice cuándo y cuánto se pagó. El servidor ya la devuelve en «mi cobro»; la app todavía no la muestra.
- Kill-test: acreditar una orden y leer `entrega_fondo.fecha_entrega` y `monto_efectivamente_entregado`; si siguen vacía y en 0, no está hecho.

## Hallazgos
- `servicios/entregas/.../aplicacion/AcreditacionDePago.java` es el único camino que deja una entrega `ENTREGADA`. Lo dispara la respuesta del proveedor (CU-28).
- Las columnas ya existen (`sql/10_tablas/04_entregas_fondo/entrega_fondo.sql`): `fecha_entrega` y `monto_efectivamente_entregado` (nace en 0), con `moneda`. No hace falta otro esquema.
- Quedan vacías porque `EntregaRepositorio.cambiarEstado` solo escribe `estado` y `version`.
- El hecho confirmado vive en `entregas`: la orden `ACREDITADA` con su `monto`, `moneda` y `acreditada_en`. Es lo mismo que viaja en la propuesta de asiento. No hay que consultar a otro servicio.
- El aviso del proveedor no trae la fecha del pago. Sí puede traer el monto; si no es el de la orden, no se acredita.
- `uq_orden_desembolso_viva_por_entrega` deja como mucho una orden acreditada por entrega.

## Alcance
- IN: `AcreditacionDePago`, `DesembolsoRepositorio`, corrección de datos generada por `scripts/generar_ddl.py`, ficha de la entidad y pruebas.
- OUT: contratos, columnas nuevas, tablas append-only, otros servicios, aplicar la corrección en un entorno compartido.
- Ambigüedades registradas: la fecha es la de la confirmación del proveedor (`acreditada_en`), porque el contrato no trae la del pago. A confirmar con el dueño.

## H1 — Toda entrega pagada dice cuándo y cuánto
**CA:** Dada una entrega autorizada, cuando el proveedor confirma el pago, entonces queda con la fecha y el monto confirmados; las anteriores se completan solo si tienen un pago confirmado.
**DoD:** suite completa de `entregas`, spotless y `verificar_boveda.py` en verde.
**Estado:** HECHO

### H1.S1 — Pagos nuevos
**CA:** la fecha y el monto entran en la misma transacción que el estado. **DoD:** `CU28EntregaPagadaTest`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba que falla sin el cambio | Roja contra el código anterior | `integrationTest --tests '*CU28EntregaPagada*'` → FAILED | HECHO |
| H1.S1.M2 | Guardar fecha y monto al acreditar | Iguales a los de la orden acreditada, en su moneda | el mismo comando → PASS | HECHO |
| H1.S1.M3 | Repetir la confirmación | La fila y los eventos no cambian | el mismo comando → PASS | HECHO |

### H1.S2 — Entregas anteriores
**CA:** se completan desde la orden acreditada, sin pisar ni inventar. **DoD:** `EntregasPagadasSinDatoTest`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Corrección generada e incluida en `aplicar.sql` | `generar_ddl.py` sin pendientes y sin diferencias en la segunda corrida | `python3 scripts/generar_ddl.py` | HECHO |
| H1.S2.M2 | Completa, no pisa, no inventa y cuenta | Los cuatro casos, dos veces | `integrationTest --tests '*EntregasPagadasSinDato*'` | HECHO |
| H1.S2.M3 | `aplicar.sql` entero sobre una base con datos | Dos corridas sin error; la segunda completa 0 | `psql -f sql/aplicar.sql` | HECHO |

### H1.S3 — Cierre
**CA:** nada más se rompe. **DoD:** los tres comandos. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Suite completa de `entregas` | 0 fallas | `:servicios:entregas:check` | HECHO |
| H1.S3.M2 | Generados y bóveda al día | Sin diferencias | `bash scripts/regenerar.sh`, `python3 scripts/verificar_boveda.py` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Entregas pagadas con el código anterior entre aplicar el esquema y desplegar | Quedan sin dato | La corrección corre en cada despliegue y las completa en el siguiente |
| Entregas marcadas pagadas sin orden acreditada | No hay hecho que copiar | Quedan vacías y se cuentan en el aviso |
