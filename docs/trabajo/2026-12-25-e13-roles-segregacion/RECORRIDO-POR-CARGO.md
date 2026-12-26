# Recorrido por cargo, con el servidor en marcha (2026-12-25)

**Resultado: ningún cargo entró a una operación que el código y la siembra no le dan.** Hubo 35 cargos y 558 operaciones por cada uno.

- **Qué se levantó:** los 17 servicios y la entrada, en un contenedor local, con `-h15` (1b10c18fd) y `-h18` (ca8a60863) juntas. No es TEST ni trae lo de las otras sesiones.
- **Cómo:** un usuario sintético por cargo, que entró por la entrada pública con clave y segundo factor reales. `SUPER_ADMIN`, además, con el código del correo, leído de la base local. Cada operación se pidió directo al servicio que la atiende, con identificadores al azar y cuerpo vacío.
- **Qué mide:** si el servidor deja pasar al cargo o responde 403. **No mide** si la tarea termina bien, ni lo que muestra la pantalla.
- **Fuera del barrido:** `DELETE /sesion` (cierra la propia sesión) y las rutas de `/sesiones`.

Las cuentas no incluyen las 28 operaciones que alcanza cualquier persona con sesión del personal.

| Cargo | Permisos | Lecturas | Escrituras | Paga o acredita | Concilia | Autoriza entrega | Tarifas | Da accesos | Decide identidad | Ve documento |
|---|---|---|---|---|---|---|---|---|---|---|
| ADMIN_PLATAFORMA | 42 | 79 | 72 |  |  |  | Sí | Sí | Sí |  |
| ANALISTA_CUMPLIMIENTO | 13 | 14 | 17 |  |  |  |  |  | Sí | Sí |
| APROBADOR_PUBLICIDAD | 1 | 1 | 2 |  |  |  |  |  |  |  |
| AUDITOR_INTERNO | 6 | 66 | 7 |  |  |  |  |  |  |  |
| AUDITOR_READONLY | 6 | 66 | 7 |  |  |  |  |  |  |  |
| COLLECTIONS_AGENT | 2 | 3 | 3 |  |  |  |  |  |  |  |
| COLLECTIONS_MANAGER | 4 | 4 | 3 |  |  |  |  |  |  |  |
| COMERCIAL | 3 | 3 | 4 |  |  |  |  |  |  |  |
| COMPLIANCE_ANALYST | 13 | 14 | 15 |  |  |  |  |  | Sí | Sí |
| COMPLIANCE_MANAGER | 28 | 68 | 26 |  |  |  |  |  | Sí | Sí |
| CONTABILIDAD | 15 | 64 | 21 |  | Sí |  |  |  |  |  |
| DATA_GOVERNANCE_MANAGER | 2 | 22 | 4 |  |  |  |  |  |  |  |
| DATA_QUALITY_ANALYST | 1 | 19 | 2 |  |  |  |  |  |  |  |
| EXECUTIVE_READONLY | 5 | 18 | 0 |  |  |  |  |  |  |  |
| FINANCE_MANAGER | 13 | 61 | 16 | Sí |  |  |  |  |  |  |
| FRAUD_ANALYST | 8 | 55 | 14 |  |  |  |  |  |  |  |
| INTERNAL_IDENTITY_ADMIN | 8 | 61 | 23 |  |  |  |  | Sí |  |  |
| MERCHANT_OPERATIONS | 0 | 1 | 2 |  |  |  |  |  |  |  |
| MODERADOR_CONTENIDO | 3 | 2 | 3 |  |  |  |  |  |  |  |
| OFICIAL_CUMPLIMIENTO | 28 | 68 | 26 |  |  |  |  |  | Sí | Sí |
| OPERADOR_PUBLICIDAD | 3 | 11 | 22 |  |  |  |  |  |  |  |
| OPERATIONS_ANALYST | 5 | 8 | 3 |  |  |  |  |  |  |  |
| OPERATIONS_MANAGER | 13 | 8 | 6 |  |  |  |  |  |  |  |
| PUNTO_RECLAMO | 8 | 8 | 9 |  |  |  |  |  |  |  |
| QA_ENGINEER | 1 | 19 | 2 |  |  |  |  |  |  |  |
| RESPONSABLE_RIESGOS | 11 | 55 | 18 |  |  | Sí |  |  |  |  |
| RESPONSABLE_SEGURIDAD | 8 | 53 | 15 |  |  |  |  |  |  |  |
| RISK_ANALYST | 6 | 3 | 7 |  |  |  |  |  |  |  |
| RISK_MANAGER | 11 | 55 | 16 |  |  | Sí |  |  |  |  |
| SOPORTE | 10 | 12 | 13 |  |  |  |  |  |  |  |
| SUPERVISOR_CUMPLIMIENTO | 3 | 52 | 7 |  |  |  |  |  |  |  |
| SUPER_ADMIN | 32 | 72 | 46 |  |  |  | Sí | Sí | Sí |  |
| SUPPORT_AGENT | 10 | 12 | 6 |  |  |  |  |  |  |  |
| SYSTEMS_ADMIN | 6 | 51 | 12 |  |  |  |  |  |  |  |
| TESORERIA | 13 | 61 | 16 | Sí |  |  |  |  |  |  |

## Hallazgos

| # | Qué | Impacto |
|---|---|---|
| 1 | `POST /pagos/proveedores` responde 500 aunque el pedido sea válido. El contrato pone largo máximo a una dirección web y la validación generada no lo admite. En `dev` el contrato es igual | Nadie puede dar de alta un proveedor de pagos |
| 2 | El perfil del socio (`logoUrl`) tiene la misma combinación en el contrato. No se probó | Cambiar el logo podría fallar igual |
| 3 | `AUDITOR_INTERNO` y `AUDITOR_READONLY` pueden pedir `generarEstadoFinanciero` | Un cargo de lectura llega a una operación que escribe |
| 4 | `MERCHANT_OPERATIONS` no tiene ningún permiso | Entra y no puede hacer nada |
| 5 | `APROBADOR_PUBLICIDAD`, `COMERCIAL`, `EXECUTIVE_READONLY`, `MODERADOR_CONTENIDO` y `OPERADOR_PUBLICIDAD` reciben 403 al guardar el avance de los tutoriales | El tutorial no recuerda lo que ya vieron |
| 6 | Pares que deberían ser iguales y no lo son, por rutas que todavía piden el cargo: `RISK_MANAGER` no registra riesgos operativos ni pruebas de continuidad; `COMPLIANCE_ANALYST` no evalúa ni cierra alertas de riesgo; `SUPPORT_AGENT` no llega a siete operaciones de reputación y avisos que `SOPORTE` sí | Dos personas con el mismo trabajo ven cosas distintas |
| 7 | `FINANCE_MANAGER` y `TESORERIA` alcanzan exactamente las mismas operaciones | Confirma en vivo lo que espera decisión del usuario |
| 8 | Subir una importación o una imagen de producto sin el archivo responde 500 en vez de 400 | Mensaje de error equivocado |
| 9 | Pedir solo JSON a una ruta que devuelve un archivo responde 500 en vez de 406 | Mensaje de error equivocado |

El guion está en `evidencia/recorrido-por-cargo.py` y la respuesta de cada cargo a cada operación, en `evidencia/recorrido-por-cargo.csv`.
