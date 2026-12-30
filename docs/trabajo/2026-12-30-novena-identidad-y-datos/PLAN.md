# Plan — novena tanda, lote identidad y datos

- Fecha: 2026-12-30 (nombre de la tanda) · Rama: `claude/f1-novena-identidad-y-datos-20261230` · Predecesor: octava tanda
- Resultado observable: queda registrado quién descarga el padrón; en producción una cuenta tiene un solo cargo; el borrado
  de datos de identidad y kyc existe apagado.
- Kill-test: una descarga que falla no deja registro; dos asignaciones a la vez dejan dos cargos en producción; el borrado
  actúa con el interruptor apagado.

## Alcance
- IN: `servicios/identidad`, `servicios/kyc` (y sus pantallas del portal si hiciera falta), diagnósticos y documentación de eso.
- OUT: auditoría (`AtenderDerechosDeDatos` solo se lee), núcleo, aportes, garantía, grupos, tarifas, erp, publicidad, cumplimiento.
- Ambigüedades: ver REPORTE.

## H1 — Registro de la descarga del padrón (decisión 2)
**CA:** Dado una descarga, cuando se pide, entonces queda quién, cuándo, cuántas filas y con qué filtro, aunque falle. **DoD:** pruebas dirigidas. **Estado:** TODO

### H1.S1 — Registro previo
**CA:** como el hito. **DoD:** `CU134DescargaDelPadronTest`, `DescargaDelPadronWebTest`. **Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Registro en su propia transacción antes de armar el archivo | queda aunque la descarga se deshaga; sin datos personales | integrationTest CU134DescargaDelPadronTest | TODO |
| H1.S1.M2 | La ruta registra antes de exportar; sin permiso no registra | orden y 403 | webTest DescargaDelPadronWebTest | TODO |

## H2 — Un solo cargo en producción (decisión 1)
**CA:** Dado producción, cuando se asigna o aprueba un segundo cargo, entonces se rechaza; en TEST y desarrollo se permite.
**DoD:** pruebas dirigidas. **Estado:** TODO

### H2.S1 — Precondición en la escritura
**CA:** como el hito. **DoD:** `CU08UnSoloCargoTest`. **Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Candado por persona + comprobación en la única escritura | segundo cargo rechazado; carrera deja uno; apagado permite | integrationTest CU08UnSoloCargoTest | TODO |
| H2.S1.M2 | El ambiente sale de los perfiles activos, como la decisión D-7 (`soloPerfilesDePrueba`) | permite solo con local/test | integrationTest CU08UnSoloCargoTest | TODO |
| H2.S1.M3 | Diagnóstico que cuenta las cuentas con dos cargos, sin quitar nada | devuelve un número | integrationTest CU08UnSoloCargoTest | TODO |

## H3 — Borrado real, nace apagado (decisión 3, parte identidad y kyc)
**CA:** Dado el interruptor apagado, cuando se pide borrar, entonces no cambia nada; encendido en una prueba, borra o vuelve
anónimo lo que tiene fundamento, con dos personas, reanudable y con constancia sin datos. **DoD:** pruebas dirigidas. **Estado:** TODO

### H3.S1 — Descubrimiento y diseño
**CA:** inventario de datos con su destino. **DoD:** inventario en `docs/`. **Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Leer el pedido de auditoría, R-SEG-06 y los datos de identidad y kyc | destino por dato o pregunta | documento de inventario | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Plazos de conservación sin fuente | borrar de más | el dato queda frenado y va como pregunta |
