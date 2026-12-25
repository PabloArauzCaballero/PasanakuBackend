# Plan — E11: libro de asientos en el backoffice (C-4)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`servicios/nucleo-financiero` solo lectura, `apps/backoffice` `rutas/contabilidad`) · Predecesor: rama `claude/e1-dinero-servidor-20261225` (3cafac47), sobre la que se trabaja
- Rama: `claude/e11-libro-asientos-20261225` · ADR-091 · CU-192 (libro y control) · CU-193 (exportar)
- Resultado observable: una persona de Contabilidad o Auditoría abre el libro, filtra, ve el debe y el haber de cualquier asiento, salta a la operación y vuelve, y encuentra en una pantalla lo que se movió sin asiento y lo que no cuadra.
- Kill-test: con el rol real `svc_nucleo_financiero`, insertar una transferencia entre personas (hoy sin asiento) y un asiento descuadrado: si el control no los muestra, esto no está hecho.

## Descubrimiento (hechos, con ruta)
| # | Hecho | Dónde |
|---|---|---|
| D1 | Los asientos viven en `nucleo_financiero.asiento_contable` y `movimiento_contable`; son append-only | `sql/10_tablas/03_aportes_pagos_qr`, `sql/35_append_only` |
| D2 | En `dev` ningún endpoint los entrega a un operador (solo la ficha de recarga). E1 ya publicó en su rama `listarAsientos` y `verAsiento` (AUDITORIA_LEER o CONTABILIDAD): se usan, no se duplican | `RutasDelLibroDeAsientos` |
| D3 | A ese contrato le faltan: filtro por moneda y situación, si cuadra, el enlace a la operación, el control y la exportación | ídem |
| D4 | `estado=REVERSADO` marca al CONTRA-asiento, no al original (R-AUD-11): mostrado crudo se lee al revés | `sql/40_reglas/restricciones.sql` |
| D5 | Un asiento sin líneas hace fallar la página entera de `listarAsientos` (`lineas().get(0)`) | `RutasDelLibroDeAsientos.asiento` |
| D6 | Un movimiento llega a su asiento por tres caminos: `asiento_contable_id`; `origen_id` = transacción (compra a un negocio, por evento); y `origen_id` compartido (devolución del fondo: un asiento para varias) | `LibroDeBilletera`, `AsentarEnElMayorLoDelSocio`, `ConsumoDeDevolucionDelFondo` |
| D7 | C-5 confirmado leyendo el código: inversión y rescate no escriben asiento. Tampoco la transferencia entre personas (C-3) | `CU13EjecutarConDestino`, `CU12AcreditarRescate`, `CU12TransferirSaldo` |
| D8 | La entrega no mueve billetera: su asiento llega por evento con `origen_tipo=ENTREGA`. `nucleo` no puede saber que falta: hay que cruzarlo con los desembolsos de `entregas` | `ConsumidorDeAsientosKafka`, `AsientoDeEntrega` |
| D9 | Finanzas y Auditoría entran como `BACKOFFICE` (privilegiado); un rol a medida puede quedar en `OPERADOR`, que no ve `cuenta_billetera`: el rastro diría que se leyó a sí mismo | `PerfilDeAcceso`, `fn_seg_rol_privilegiado` |

## Estándares consultados y qué cambiaron en el diseño
| Fuente | Qué dice | Qué cambió acá |
|---|---|---|
| [OWASP · CSV Injection](https://owasp.org/www-community/attacks/CSV_Injection) (leído) | Una celda que empieza con `=`, `+`, `-`, `@`, tabulador o retorno se ejecuta como fórmula; comillas, comilla simple delante y duplicar comillas | Todo texto de la exportación pasa por ese filtro |
| ISA 240, prueba de asientos ([ICAEW](https://www.icaew.com/technical/audit-and-assurance/audit/risk-assessment-internal-control-and-response/journals-testing-meeting-isa-240-and-the-role-of-automated-software-tools)) | El auditor pide todos los asientos del período y busca los inusuales. Fuente secundaria: el texto oficial no se pudo abrir | El control parte de las OPERACIONES y no solo de los asientos: un asiento que falta no aparece en ningún listado de asientos |
| SAF-T, `GeneralLedgerEntries` ([Oracle](https://docs.oracle.com/en/cloud/saas/netsuite/ns-online-help/section_1211040925.html)) | El archivo declara cantidad de asientos, total debe y total haber. Fuente secundaria | La exportación cierra con cantidad y totales por moneda, para comprobar que llegó entera. No se afirma compatibilidad con SAF-T |

## Alcance
- IN: lo de arriba; enlaces desde recarga, desembolso y reverso; ficha contable de operación para las que no tienen pantalla.
- OUT: crear, corregir o borrar asientos; las reglas contables que faltan (C-3, C-5); la bandeja de retiros (R-4); TEST.
- Ambigüedades:
  - **A1** Quién exporta. Supuesto: quien tiene `CONTABILIDAD_ERP_REPORTES` (Contabilidad y Auditoría), sin permiso nuevo → usuario.
  - **A2** Tope de exportación: 5000 asientos; más se rechaza y pide acotar, nunca se recorta en silencio → usuario.
  - **A3** Asiento de transferencias entre personas, inversión y rescate: `DECISION_REQUIRED` de Contabilidad. Se muestran como «todavía no genera asiento».

## H1 — Lectura en el servidor
**CA:** Dado un operador con permiso, cuando consulta el libro, una operación o el control, entonces ve lo que dice el mayor y queda registrado a quién se leyó.
**DoD:** integración con PostgreSQL y rol real, matriz negativa. **Estado:** A MEDIAS: falta repetir la regresión al integrar la corrección de #976

### H1.S1 — Contrato y casos de uso
**CA:** aditivo. **DoD:** compila la interfaz generada y `verificar_boveda.py`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pactar con E1 el contrato y los archivos | Respuesta de E1 registrada | mensaje + nota en este plan | HECHO (E1 cedió los archivos; E5, el menú) |
| H1.S1.M2 | OpenAPI de operación, control y exportación | Solo agrega | `:servicios:nucleo-financiero:compileJava` exit 0 | HECHO (exit 0; contrato 3.1.0) |
| H1.S1.M3 | CU-192, CU-193 y ADR-091 | Criterios escritos | `python3 scripts/verificar_boveda.py` exit 0 | HECHO (exit 0, sin fallas) |

### H1.S2 — Consultas
**CA:** ninguna escribe en el mayor. **DoD:** `integrationTest --tests '*CU192*' --tests '*CU193*'`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Operación → asiento, por los tres caminos de D6 | Cada camino encuentra el suyo; sin asiento dice por qué | `integrationTest --tests '*CU192Operacion*'` PASS | HECHO (`evidencia/servidor-integracion.txt`) |
| H1.S2.M2 | Control: movimientos sin asiento | Aparece la transferencia y no la recarga | `integrationTest --tests '*CU192Control*'` PASS | HECHO (ídem) |
| H1.S2.M3 | Control: asientos que no cuadran | Aparecen sin líneas, descuadrado y con dos monedas | ídem | HECHO (ídem) |
| H1.S2.M4 | Filtros por moneda, situación y tipo de operación; `cuadra` y operación en el asiento | Cada filtro trae solo lo suyo; un asiento sin líneas no rompe la página | `integrationTest --tests '*LibroDeAsientos*'` PASS | HECHO (ídem) |
| H1.S2.M5 | Exportación CSV con tope, totales y rastro `EXPORTACION` | Total = mayor; pasado el tope, 422 | `integrationTest --tests '*CU193*'` PASS | HECHO (ídem) |
| H1.S2.M6 | Matriz negativa por ruta | Sin sesión 401, sin permiso 403, sin leer nada | `webTest --tests '*ControlContable*'` PASS | HECHO (webTest exit 0; matriz negativa: 0 huecos) |
| H1.S2.M7 | Plan de las consultas con volumen | Sin recorrido completo por fila | `EXPLAIN ANALYZE` en `evidencia/` | HECHO (`evidencia/plan-de-consultas.txt`) |
| H1.S2.M8 | (agregada, revisión de R1) El control encuentra el asiento de otro importe o moneda, y el rastro sin persona conocida lo dice | Aparece el de 50 para un movimiento de 100 y no el que coincide | `integrationTest --tests '*CU192*'` PASS | HECHO (15 pruebas, 0 fallos) |

## H2 — Backoffice
**CA:** Dada una persona de Contabilidad, cuando entra a Contabilidad, entonces recorre libro, asiento, operación y control sin ayuda.
**DoD:** pruebas de pantalla, accesibilidad y capturas miradas. **Estado:** A MEDIAS: falta repetir la regresión al integrar la corrección de #976

### H2.S1 — Pantallas
**CA:** cuatro estados en cada una. **DoD:** `yarn workspace @aportaya/backoffice test`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Libro con filtros en la URL | Pegar el enlace reproduce el listado | `test --include '**/asientos/**'` PASS | HECHO (`evidencia/backoffice.txt`) |
| H2.S1.M2 | Detalle con debe, haber, cuadre y reversa en los dos sentidos | Original y contra-asiento se enlazan | ídem | HECHO (ídem) |
| H2.S1.M3 | Ficha contable de la operación | Sin asiento lo dice y explica | ídem | HECHO (ídem) |
| H2.S1.M4 | Control, con el cruce de entregas acreditadas | Muestra las tres clases de problema | `test --include '**/control/**'` PASS | HECHO (`evidencia/backoffice.txt`: 1848 de 1848) |
| H2.S1.M5 | Exportar lo filtrado | Sin permiso no aparece; el tope se explica | ídem | HECHO (ídem) |
| H2.S1.M6 | Enlaces desde recarga, desembolso y reverso | Llevan a su asiento | pruebas de esas pantallas PASS | HECHO (ídem) |
| H2.S1.M7 | Rutas y menú (con permiso de E5) | Guardia y menú coinciden | `test --include '**/menu*'` PASS | HECHO (ídem) |
| H2.S1.M8 | Capturas en 3 anchos y 2 temas | Miradas, consola limpia | Playwright | HECHO (`evidencia/visual.txt`: 42 pasan, 42 miradas) |

## H3 — Entrega
**CA:** nada existente se rompe. **DoD:** gates del CI corridos acá. **Estado:** A MEDIAS: falta repetir la regresión al integrar la corrección de #976
### H3.S1 — Gates
**CA:** verde. **DoD:** salidas pegadas. **Estado:** A MEDIAS: falta repetir la regresión al integrar la corrección de #976
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Generados al día | Sin deriva | scripts `--verificar` | HECHO |
| H3.S1.M2 | Regresión de `nucleo-financiero` y backoffice | 0 fallos | `check test webTest integrationTest`, `test`, `test:a11y` | HECHO |
| H3.S1.M4 | (agregada, pedido de la orquestadora) Pantallas contra `nucleo-financiero` real en el contenedor | Retiro con debe y haber, filtro, archivo exportado y rol sin permiso rechazado | Playwright sin rutas simuladas del libro → `evidencia/contra-servidor-real.txt` | HECHO (5 de 5) |
| H3.S1.M5 | (agregada, ídem) Propuesta a Contabilidad para los tres movimientos sin asiento | Solo cuentas que existen en el plan, sin implementar | sección en REPORTE + consulta del plan de cuentas en `evidencia/` | HECHO (propuesta escrita; la decisión es de Contabilidad) |
| H3.S1.M6 | (agregada, P2-3 de R1) Permiso propio `CONTABILIDAD_LIBRO_LEER`, solo Contabilidad, Finanzas, Tesorería y Auditoría | Sistemas, identidades, fraude y seguridad reciben 403 aunque tengan `AUDITORIA_LEER`; el menú no lo muestra | `webTest --tests '*ControlContable*'`, `integrationTest` del libro, `quien-lee-el-libro.spec` | HECHO (`evidencia/permiso-del-libro.txt`) |
| H3.S1.M7 | (agregada, P3 de R1) Fórmulas con espacio delante o signos de ancho completo en el CSV | Salen como texto | prueba de `CsvDelLibro` | HECHO (ídem) |
| H3.S1.M8 | (agregada, pedido de la fusionadora) Cada ruta del libro a la vista del control de rol real de #989 (ADR-093) | Con su permiso responde y con el de la bitácora no, sin rastro | `integrationTest --tests '*CU192RolReal*'` y `verificar_rol_real.py` sobre la unión con #989 | HECHO (`evidencia/regresion.txt`) |
| H3.S1.M9 | (agregada, revisión de E9) La situación del asiento se ve en tablet sin desplazar y en móvil no se corta ningún importe | Lo exige la prueba visual | `playwright test visual-libro-de-asientos` | HECHO |
| H3.S1.M10 | (agregada, revisión de E9) Las dos pruebas viejas mandan el segundo factor | Verde sin apagar la exigencia | `*CU13CU15CU16*` y `playwright.real.config.ts` | HECHO |
| H3.S1.M11 | (agregada, P2 de R5) Una cobertura sana no figura como asiento que no coincide, y la entrega se compara con su movimiento | Cada tipo de operación real y el reverso de una cuota y de una cobertura salen limpios; con otro importe, no | `*CU192OperacionesReales*` | HECHO |
| H3.S1.M3 | REPORTE, PR a `dev` y aviso | PR abierto | URL | A MEDIAS: reporte escrito; el PR espera el turno de F1 |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La rama de E1 cambia bajo la mía | Conflictos | Archivos nuevos propios; los de E1 solo si los cede |
| El control recorre muchos movimientos | Lento | Rango de fechas obligatorio con tope y cursor por número único |
| Una entrega sin evento no se ve desde `nucleo` | Falso «todo bien» | Cruce con `entregas` en el control, dicho en pantalla |
