# Plan — La cuenta de cobro rechazada se corrige, y el operador decide la cuenta que miró

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-26-s4-dinero-app` (`c17f07b45`)
- Resultado observable: quien tiene una cuenta rechazada la corrige con un código nuevo; el operador ve los datos antes de decidir y su
  decisión solo vale para lo que vio.
- Kill-test: mirar una cuenta, corregirla después de otro rechazo y decidir con lo mirado al principio: si queda VERIFICADA, no está hecho.

## Alcance
- IN: `c17f07b45`; entregas (contrato, servicio), pantalla de cuentas destino del backoffice, ejemplos del simulado, CU-18.
- OUT: la lista de cuentas por verificar, el nombre del titular en la pantalla, el verificador de prueba.
- Decisión: huella de la fila (SHA-256) en vez de una columna de versión: sin cambio de esquema, y cubre cualquier dato de la cuenta.
- Ambigüedad: la pantalla no muestra el nombre del titular (regla 96.5.3). A confirmar con el dueño si el operador lo necesita.

## H1 — Se decide lo que se vio
**CA:** Dada una cuenta que cambió desde que el operador la miró, cuando decide, entonces 409 AP-CU18-20 y no se escribe nada.
**DoD:** pruebas con base y rol reales en verde, y en rojo sin el cambio; pantalla mirada. **Estado:** HECHO

### H1.S1 — Servidor, pantalla y código
**CA:** ninguna decisión sin huella; ninguna revisión con el código de otro rechazo. **DoD:** los comandos de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Leer la cuenta por decidir con su huella y su rastro | Se ve enmascarada y queda la lectura | `:servicios:entregas:integrationTest --tests '*CU18DecidirLoQueSeVio*'` → verde | HECHO |
| H1.S1.M2 | Comparar la huella con la fila bloqueada | Si cambió, AP-CU18-20 sin efecto | mismo comando → verde | HECHO |
| H1.S1.M3 | El código vale para un solo rechazo | El de antes da AP-CU18-18 | `… --tests '*CU18CorregirNoSalta*'` → verde | HECHO |
| H1.S1.M4 | La pantalla muestra la cuenta y manda la huella | Sin mirar no se decide | `ng test` de cuentas-destino y el e2e → verde | HECHO |
