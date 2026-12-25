# Plan — Lista de cuentas destino por verificar

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`servicios/entregas`, `apps/backoffice`, `docs/entidades`) · Predecesor: P-25 y P-25b (CU-18)
- Resultado observable: en Cumplimiento › Cuentas destino, quien verifica ve qué cuentas esperan, elige una y decide, sin
  escribir un identificador.
- Kill-test: registrar una cuenta y que no aparezca en la lista.

## Hallazgos (con ruta)
- `verificarCuentaPorOperador` (`entregas.yaml`) existe; ninguna operación lista las cuentas `PENDIENTE` / `EN_REVISION`.
- `cuenta_bancaria_beneficiario` no guarda cuándo se registró: no se puede ordenar por antigüedad.
- Quién no puede decidir ya lo aplica el servidor: el titular (AP-CU18-10) y quien la rechazó (AP-CU18-15).
- `entregas.yaml` y `CuentasBancariasController` los cambian #1040 y #1052 (E1). Corrección del plan: E1 avisó que no hace falta
  esperarlos; el choque se resuelve al unir.

## Alcance
- IN: columna `en_espera_desde`, lectura paginada con rastro, `GET /cuentas-bancarias/por-verificar`, lista y formulario.
- OUT: la decisión y su step-up (no cambian), permisos nuevos, avisos, el verificador automático.
- Ambigüedades:
  - ¿Qué fecha llevan las cuentas de antes? Ninguna: quedan nulas y salen primero (regla 97.4.1). A confirmar: orquestadora.

## H1 — Las cuentas por verificar se ven y se deciden
**CA:** Dado una cuenta recién registrada, cuando un operador abre Cuentas destino, entonces la ve, la elige y decide; y si es
su cuenta o él la rechazó, la pantalla le dice por qué no puede.
**DoD:** suites de entregas y backoffice, E2E completos y controles del CI en verde; capturas miradas.
**Estado:** HECHO

### H1.S1 — Pantalla contra un doble declarado (regla 65)
**CA:** los tres niveles del contrato resueltos en pantalla.
**DoD:** unitarias, axe y E2E de la carpeta en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pedido paginado con cursor, también con fecha nula | la página 2 lleva el cursor que dio la 1 | unitaria del pedidor → PASS | HECHO |
| H1.S1.M2 | Lista con motivo por el que no se puede decidir | sin botón en una cuenta propia o rechazada por uno | unitaria de la lista → PASS | HECHO |
| H1.S1.M3 | Decidir desde la fila, sin escribir identificador | el envío va a la cuenta elegida | unitaria + E2E → PASS | HECHO |
| H1.S1.M4 | Prueba visual | sin recortes, consola limpia | 3 anchos × 2 temas, miradas | HECHO |

### H1.S2 — Servidor
**CA:** la cola sale de la base con el rol real, ordenada y con rastro de lectura.
**DoD:** `:servicios:entregas:check integrationTest` en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Columna `en_espera_desde` en el modelo y su índice | base nueva y base existente quedan iguales | `aplicar.sql` ×2 → EXIT 0 y humo sin fallas | HECHO |
| H1.S2.M2 | Registro y pedido de revisión escriben la fecha | la fila la tiene | prueba de integración → PASS | HECHO |
| H1.S2.M3 | Lectura paginada con rastro y rol real | orden, motivo y rastro correctos con `svc_entregas` | prueba de integración → PASS | HECHO |
| H1.S2.M4 | Contrato y ruta | 403 sin permiso, 200 con página | prueba web → PASS | HECHO |
| H1.S2.M5 | (Encontrada en el camino) la prueba de firma inválida de CU-28 falla 1 de cada 256 veces | la firma mala nunca es igual a la buena | `CU28AvisoFirmadoDelProveedorTest` → PASS | HECHO |

### H1.S3 — Cierre
**CA:** pantalla y servidor hablan el mismo contrato.
**DoD:** suites y controles en verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Tipos a mano reemplazados por los generados | 0 tipos espejo de la lista | `yarn typecheck` → EXIT 0 | HECHO |
| H1.S3.M2 | Regresión completa | sin rojos | unitarias, E2E, `check integrationTest`, controles → PASS | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| #1040 y #1052 tardan | el contrato no se puede escribir | pantalla contra doble; la lectura no depende del contrato |
| El titular aparece en la lista (dato personal) | exposición | solo con `VERIFICACION_RESOLVER`, sin documento, con rastro por persona |
