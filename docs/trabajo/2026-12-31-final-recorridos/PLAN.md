# Plan — recorridos finales: tarea de cada cargo y matriz de lo mostrado

- Fecha: 2026-12-31 · Rama: `claude/final-recorridos-20261231` (desde `origin/dev` 2781f20521) · Predecesor: `../2026-12-30-cien-por-ciento/recorridos2/`
- Resultado observable: cada cargo de personal hace su tarea principal desde la pantalla del backoffice contra la pila real, y la matriz muestra la recarga rechazada y la entrega que falla.
- Kill-test: una fila en HECHO sin salida del recorrido en `evidencia/` y sin la fila de la base que lo confirme.

## Alcance
- IN: 34 cargos sin tarea recorrida (ADMIN_PLATAFORMA, TESORERIA y RESPONSABLE_RIESGOS ya la tienen); recarga rechazada y error de entrega; matriz y filas de origen.
- OUT: partidas a aclarar, cuota por QR, alta en `apps/movil`, TEST, PR ajenos, interruptores por defecto, teléfono real.
- Ambigüedades: el catálogo de roles no nombra «la tarea principal»; se toma la acción más propia del cargo según sus permisos y las rutas (`tareas-por-rol.spec.ts`). A confirmar con Operaciones.

## H1 — Cada cargo termina su tarea desde la pantalla
**CA:** dado un operador sintético con un solo cargo, cuando hace su tarea en pantalla, entonces queda hecha en la base. **DoD:** salida del guion y consulta de la base. **Estado:** A MEDIAS — 30 de 34 cargos

### H1.S1 — Accesos y sistemas
**CA:** cada cargo del grupo con resultado observado. **DoD:** salida en `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | SUPER_ADMIN: asignar un cargo a una cuenta interna | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g1-accesos-y-sistemas.txt` |
| H1.S1.M2 | INTERNAL_IDENTITY_ADMIN: asignar un cargo a una cuenta interna | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g1-accesos-y-sistemas.txt` |
| H1.S1.M3 | SYSTEMS_ADMIN: declarar un incidente operativo | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g1-accesos-y-sistemas.txt` |
| H1.S1.M4 | DATA_GOVERNANCE_MANAGER: guardar la ficha de gobierno de una tabla | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g1-accesos-y-sistemas.txt` |
| H1.S1.M5 | RESPONSABLE_SEGURIDAD: aprobar el texto de hechos de una medida propuesta por Fraude (decidir pide antes aviso y descargo) | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g2-cumplimiento-y-fraude.txt` |

### H1.S2 — Cumplimiento y fraude
**CA:** cada cargo del grupo con resultado observado. **DoD:** salida en `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | ANALISTA_CUMPLIMIENTO: abrir un caso de investigación | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g2-cumplimiento-y-fraude.txt` |
| H1.S2.M2 | COMPLIANCE_ANALYST: abrir un caso de investigación | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g2-cumplimiento-y-fraude.txt` |
| H1.S2.M3 | OFICIAL_CUMPLIMIENTO: decidir un caso ajeno | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g2-cumplimiento-y-fraude.txt` |
| H1.S2.M4 | COMPLIANCE_MANAGER: decidir un caso ajeno | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g2-cumplimiento-y-fraude.txt` |
| H1.S2.M5 | FRAUD_ANALYST: proponer una medida sobre una cuenta | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g2-cumplimiento-y-fraude.txt` |
| H1.S2.M6 | SUPERVISOR_CUMPLIMIENTO: levantar un bloqueo de autoridad registrado por otra persona | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g2-cumplimiento-y-fraude.txt` |
| H1.S2.M7 | RISK_ANALYST: buscar una persona y abrir su ficha (deja rastro de lectura) | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g2-cumplimiento-y-fraude.txt` |

### H1.S3 — Contabilidad y finanzas
**CA:** cada cargo del grupo con resultado observado. **DoD:** salida en `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | CONTABILIDAD: dar de alta un proveedor | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g3-contabilidad-y-finanzas.txt` |
| H1.S3.M2 | FINANCE_MANAGER: registrar el pago de una factura aprobada | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g3-contabilidad-y-finanzas.txt` |
| H1.S3.M3 | DIRECCION: aprobar una meta del tablero propuesta por otra persona | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g3-contabilidad-y-finanzas.txt` |
| H1.S3.M4 | RISK_MANAGER: autorizar un reverso pedido por Tesorería | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g3-contabilidad-y-finanzas.txt` |
| H1.S3.M5 | COMERCIAL: proponer el valor de un parámetro financiero | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g3-contabilidad-y-finanzas.txt` |

### H1.S4 — Publicidad
**CA:** cada cargo del grupo con resultado observado. **DoD:** salida en `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | OPERADOR_PUBLICIDAD: dar de alta un anunciante | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g4-publicidad.txt` |
| H1.S4.M2 | APROBADOR_PUBLICIDAD: aprobar una campaña | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g4-publicidad.txt` |
| H1.S4.M3 | MODERADOR_CONTENIDO: resolver una pieza o denuncia | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g4-publicidad.txt` |

### H1.S5 — Soporte y operaciones
**CA:** cada cargo del grupo con resultado observado. **DoD:** salida en `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | SOPORTE: tomar un caso y responder | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g5-soporte-y-operaciones.txt` |
| H1.S5.M2 | SUPPORT_AGENT: tomar un caso y responder | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g5-soporte-y-operaciones.txt` |
| H1.S5.M3 | SUPPORT_MANAGER: guardar un cambio en una respuesta de equipo | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g5-soporte-y-operaciones.txt` |
| H1.S5.M4 | PUNTO_RECLAMO: tomar y responder un reclamo | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g5-soporte-y-operaciones.txt` |
| H1.S5.M5 | OPERATIONS_ANALYST: tomar y responder un reclamo | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g5-soporte-y-operaciones.txt` |
| H1.S5.M6 | OPERATIONS_MANAGER: resolver una solicitud de ingreso escalada | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g5-soporte-y-operaciones.txt` |

### H1.S6 — Consulta
**CA:** cada cargo del grupo con resultado observado. **DoD:** salida en `evidencia/`. **Estado:** A MEDIAS — cuatro cargos sin tarea hecha

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S6.M1 | AUDITOR_INTERNO: ejecutar un reporte | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g6-consulta.txt` |
| H1.S6.M2 | AUDITOR_READONLY: ejecutar un reporte | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g6-consulta.txt` |
| H1.S6.M3 | EXECUTIVE_READONLY: armar un tablero propio | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g6-consulta.txt` |
| H1.S6.M4 | DATA_QUALITY_ANALYST: consultar la ficha de una tabla (su catálogo no le da otra escritura) | queda hecha desde la pantalla | guion + fila en la base | HECHO — `evidencia/g6-consulta.txt` |
| H1.S6.M5 | QA_ENGINEER: consultar el tablero de sistemas (su catálogo no le da otra escritura) | queda hecha desde la pantalla | guion + fila en la base | HECHO (2027-01-01): con OpenTelemetry y Prometheus en la pila, «Endpoints de hoy» muestra solicitudes, errores y p95 de 8 rutas; las tarjetas de períodos cerrados siguen sin dato porque se calculan al cerrar el día y la pila nace en el día — corrida 53157913842 (`58f99f6489`), `../2027-01-01-pantalla-cobranza/evidencia/g8-sistemas.txt` |
| H1.S6.M6 | MERCHANT_OPERATIONS: su catálogo solo le da entrar: comprobar que no tiene tarea en pantalla | queda hecha desde la pantalla | guion + fila en la base | HECHO (2027-01-01): el dueño decidió que el cargo queda sin permisos nuevos; comprobado que su menú tiene solo Tablero y no hay tarea en pantalla — corrida 53157913842 (`58f99f6489`), `../2027-01-01-pantalla-cobranza/evidencia/g6-comercios.txt` |
| H1.S6.M7 | COLLECTIONS_AGENT: levantar una restricción de cobranza | queda hecha desde la pantalla | guion + fila en la base | HECHO (2027-01-01): COLLECTIONS_AGENT levanta una restricción en «Restricciones de cobranza»; queda `retirado_por` con su usuario y su motivo — corrida 53157913842 (`58f99f6489`), `../2027-01-01-pantalla-cobranza/evidencia/g7-cobranza.txt` |
| H1.S6.M8 | COLLECTIONS_MANAGER: levantar una restricción de cobranza | queda hecha desde la pantalla | guion + fila en la base | HECHO (2027-01-01): COLLECTIONS_MANAGER levanta una restricción en «Restricciones de cobranza»; queda `retirado_por` con su usuario y su motivo — corrida 53157913842 (`58f99f6489`), `../2027-01-01-pantalla-cobranza/evidencia/g7-cobranza.txt` |

## H2 — Matriz de lo mostrado
**CA:** se ve la recarga rechazada y la entrega que falla. **DoD:** capturas miradas y base. **Estado:** HECHO

### H2.S1 — Las dos casillas
**CA:** ambas vistas en pantalla. **DoD:** capturas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Rechazo de recarga en el simulador de pruebas, imposible en producción | prueba roja antes y verde después | pruebas del servicio | HECHO — `evidencia/h2-rechazo-pruebas.txt` |
| H2.S1.M2 | «Cargar rechazada» vista en pantalla | la persona lee que se rechazó y el saldo no cambia | captura + base | HECHO — `evidencia/h2-recarga-rechazada.txt` y `.png` |
| H2.S1.M3 | Una entrega que falla, vista en pantalla | el operador ve el motivo y qué hacer | captura + base | HECHO — `evidencia/h2-entrega-rechazada.txt` y `.png`; se corrigio que «Cobrar mi turno» no lo decia |
| H2.S1.M4 | Matriz y filas actualizadas (t2 H3.S5.M10, cierre-recorridos H1.S2.M10, cierre-roles H1.S1.M11, e13 H4.S1.M5) | dicen solo lo visto | diff | HECHO — matriz versión 11 y las cuatro filas; `git log` de la rama |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cargo sin pantalla para su tarea | queda A MEDIAS | declararlo, no construir pantallas nuevas |
| Datos previos difíciles de preparar | menos cargos recorridos | prepararlos por la API real, y si no, decirlo |
