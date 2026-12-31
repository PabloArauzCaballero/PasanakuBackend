H4.S1.M5 · recorrido del menu por cargo desde el backoffice. 2026-12-30, pila desechable de 17 servicios, operadores sinteticos, Chromium 1280x900.
Guiones: ../../2026-12-30-cien-por-ciento/recorridos2/guiones/{operadores_por_cargo.py,sesion_backoffice.cjs,menu_por_cargo.cjs}. Cada cargo ingresa por la pantalla
(clave y autenticador; SUPER_ADMIN ademas codigo por correo) y abre cada opcion de SU menu. Solo lectura: no prueba las tareas que escriben.

| Cargo | Entra | Pantallas | Respuestas 4xx/5xx al abrirlas | Avisos en pantalla |
|---|---|---|---|---|
| ADMIN_PLATAFORMA | si | 52 | — | /publicidad/avisos |
| ANALISTA_CUMPLIMIENTO | si | 14 | — | — |
| APROBADOR_PUBLICIDAD | si | 6 | — | /publicidad/avisos |
| AUDITOR_INTERNO | si | 33 | 422 GET /api/v1/erp/periodos/vigente | — |
| AUDITOR_READONLY | si | 27 | 422 GET /api/v1/erp/periodos/vigente | — |
| COLLECTIONS_AGENT | si | 2 | — | — |
| COLLECTIONS_MANAGER | si | 2 | — | — |
| COMERCIAL | si | 3 | 403 GET /api/v1/grupos/backoffice | /configuracion/parametros-financieros |
| COMPLIANCE_ANALYST | si | 14 | — | — |
| COMPLIANCE_MANAGER | si | 36 | — | /cumplimiento/cribados |
| CONTABILIDAD | si | 29 | 422 GET /api/v1/erp/periodos/vigente | — |
| DATA_GOVERNANCE_MANAGER | si | 2 | — | — |
| DATA_QUALITY_ANALYST | si | 2 | — | — |
| DIRECCION | si | 7 | — | — |
| EXECUTIVE_READONLY | si | 2 | — | — |
| FINANCE_MANAGER | si | 29 | 422 GET /api/v1/erp/periodos/vigente | — |
| FRAUD_ANALYST | si | 15 | — | — |
| INTERNAL_IDENTITY_ADMIN | si | 10 | — | — |
| MERCHANT_OPERATIONS | si | 1 | — | — |
| MODERADOR_CONTENIDO | si | 3 | — | — |
| OFICIAL_CUMPLIMIENTO | si | 36 | — | /cumplimiento/cribados |
| OPERADOR_PUBLICIDAD | si | 9 | — | /publicidad/avisos |
| OPERATIONS_ANALYST | si | 3 | — | — |
| OPERATIONS_MANAGER | si | 4 | — | — |
| PUNTO_RECLAMO | si | 4 | — | — |
| QA_ENGINEER | si | 2 | — | — |
| RESPONSABLE_RIESGOS | si | 24 | — | — |
| RESPONSABLE_SEGURIDAD | si | 29 | — | — |
| RISK_ANALYST | si | 3 | — | — |
| RISK_MANAGER | si | 24 | — | — |
| SOPORTE | si | 9 | — | — |
| SUPERVISOR_CUMPLIMIENTO | si | 12 | — | — |
| SUPER_ADMIN | si | 39 | — | /publicidad/avisos |
| SUPPORT_AGENT | si | 9 | — | — |
| SUPPORT_MANAGER | si | 3 | — | — |
| SYSTEMS_ADMIN | si | 18 | — | — |
| TESORERIA | si | 29 | 422 GET /api/v1/erp/periodos/vigente | — |

Cargos: 37. Pantallas abiertas: 546.

Lectura de lo anotado:
- /publicidad/avisos: el aviso esta dentro de un dialogo cerrado y no se ve (checkVisibility=false). No es un defecto visible.
- /contabilidad: 422 de /erp/periodos/vigente; en esta base no hay periodo abierto.
- COMERCIAL en Parametros financieros: la pantalla pide ademas los grupos (403) y lo explica en pantalla.
- /cumplimiento/cribados: «El control esta apagado»: es el interruptor, que aqui no se encendio.
- El tiempo real de Soporte solo falla en Chromium sin --disable-features=LocalNetworkAccessChecks (bloqueo del navegador a 127.0.0.1).
