# Plan — Lote `avisos` de los lotes finales

- Fecha: 2026-12-30 · Repos afectados: PasanakuBackend · Predecesor: `../GUIA.md` (rama `claude/cien-guia-20261230`)
- Rama: `claude/cien-avisos-20261230`, desde `dev` (`737e740c3f`)
- Resultado observable: cada fila pendiente de los 13 planes del lote queda cerrada con una prueba, o con lo que falta y de quién depende.
- Kill-test: una fila en HECHO sin una salida que la respalde en la carpeta `evidencia/` de su plan.

## Alcance
- IN: las 24 filas de abajo. OUT: código de ERP, `garantia`, `aportes` y `tarifas` (otros lotes); `dev`, `test`, `main`, el servidor.
- Ambigüedades registradas: las preguntas del REPORTE.

## H1 — Lote cerrado
**CA:** cada fila tiene estado y motivo. **DoD:** `plan_status.py` sobre cada plan. **Estado:** A MEDIAS

### H1.S1 — Filas pendientes al empezar
**CA:** ver la tabla. **DoD:** ver el plan de origen. **Estado:** A MEDIAS

| ID | Microtarea (plan · fila) | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | e12q · H1.S1.M4: De quién es un reclamo, solo para `notificaciones` (reemplaza a M1) | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M2 | e12q · H1.S2.M1: Los tres avisos del reclamo | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M3 | e12q · H3.S2.M1: Aviso de precio nuevo por tandas a billeteras activas | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M4 | e12q · H3.S2.M2: El preaviso arranca con la constancia | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M5 | e12j · H1.S1.M5: Cinco eventos contra pactos definitivos | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M6 | e12f · H2.S1.M4: Cobro con QR en el local (faltaba el productor) | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M7 | e12w · H1.S3.M1: Verificador de criterios | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M8 | e12w · H1.S3.M2: Regeneración sin cambios | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M9 | e12zb · H2.S1.M3: Suites y cobertura de `garantia` | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M10 | e11 · H1.S1.M4: Regresión y fusión de #1089 | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M11 | e6 · H4.S1.M5: Cambio de proveedor con dos personas, sin dobles | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M12 | e6 · H8.S1.M8: Correo de alarma crítica a superusuarios | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M13 | e5 · H1.S1.M1: «No es suya» no es «no se pudo saber» | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M14 | e5 · H1.S1.M2: 503 sin tocar la cuenta | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M15 | e5 · H1.S1.M3: Métrica y alarma sin datos de la persona | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M16 | e5 · H1.S1.M4: La app lo dice | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M17 | e18 · H2.S2.M2: Prueba visual de formularios de operaciones | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M18 | cierre-links · H4.S1.M2: Anular el último cobro, con Kafka | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M19 | cierre-links · H4.S1.M7: Contrato del aviso de ERP, con Kafka | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M20 | cierre-links · H4.S2.M2: Incidentes: repositorio y Kafka | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M21 | l7 · H4.S1.M5: Ficha de servicio contra `auditoria` real | el de su plan de origen | el de su plan de origen | HECHO |
| H1.S1.M22 | e10 · H4.S1.M1: Listar uno por uno los envíos fallidos del outbox | el de su plan de origen | el de su plan de origen | A MEDIAS |
| H1.S1.M23 | cierre-links · H2.S2.M1: La misma fila, en su plan gemelo | el de su plan de origen | el de su plan de origen | A MEDIAS |
| H1.S1.M24 | avisos-erp · H3.S1.M2: Recorrido de la salida de plata en pila desechable | el de su plan de origen | el de su plan de origen | BLOQUEADO |

`H1.S1.M24`: **DECISION_REQUIRED**, no es un bloqueo de ejecución (ver la pregunta 1 del REPORTE y la simulación en su plan).
