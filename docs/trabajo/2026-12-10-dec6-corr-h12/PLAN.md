# Plan — dec6: filas abiertas de H1 y H2 del plan de correcciones

- Fecha: 2026-12-10 · Repo: monorepo · Rama: `claude/dec6-corr-h12-20261210` (desde `origin/pablo/tren-20261209` + 5 ramas dec5 fusionadas) · Predecesor: `2026-11-21-plan-correcciones`, `2026-12-09-dec2-correcciones-resto`, `2026-12-09-dec2-organizador`
- Resultado observable: cada fila abierta de H1/H2 queda cerrada con evidencia, o con lo que la bloquea de verdad (iPhone, firma de Pablo, parámetro sin fuente, acción destructiva sobre TEST/producción).
- Kill-test: `python3 scripts/verificar_criterios.py` y `python3 scripts/verificar_matriz_negativa.py` siguen en verde al final.

## Alcance
- IN: filas abiertas H1.S2.M2, H1.S2.M3, H2.S1.M3, M5, M6, M8, M9 de `plan-correcciones`; H1.S1.M4 de `dec2-correcciones-resto`; H2.S1.M2 y H4.S1.M2 de `dec2-organizador`.
- OUT: H3 (otras sesiones dec6), `DROP`/`CONTRAER` aplicados en TEST o producción (acción destructiva, la aplica Pablo con backup restaurado, 97.3.6).
- Entorno: Docker y Gradle locales; sin Flutter.

## Decisiones tomadas (supuestos «a confirmar con Pablo»)
| # | Pregunta | Supuesto elegido | Fuente |
|---|---|---|---|
| S1 | CU-93 (sancionar al organizador) | **Se conserva**: sancionar a quien administra un grupo sigue necesitando causal, descargo y apelación (regla 91.4); solo cambia el sujeto, de «organizador» a «administrador del grupo». | regla 91.4 + D25 |
| S2 | Clave del anunciante en `publicidad` | El anunciante tipo `ORGANIZADOR` pasa a identificarse por el usuario creador del grupo con KYC aprobado | D25 |
| S3 | Cuenta lógica `RESERVA_RESPALDO` (9.x) | Se renombra a cuenta propia del fondo de garantía; el recargo por mora, la devolución del fondo y la entrega la usan con el nombre nuevo | recomendación de la fila H2.S1.M3 |

## H1 — Cierre de lo mecánico del organizador
**CA:** Dado el servicio `organizador` 2.0.0, cuando se busca CU-90/91/92 o `ORGANIZADOR_SERVICIO_*`, entonces no queda ninguna referencia viva fuera de la historia.
**DoD:** `verificar_criterios.py` sin divergencias; generadores sin diff.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Retirar `ORGANIZADOR_SERVICIO_*` del generador de compose | sin consumidor en el repo | `python3 scripts/generar_compose.py --verificar` rc=0 + `grep` vacío (`evidencia/h1s1m1-compose.txt`) | HECHO |
| H1.S1.M2 | Retirar CU-90/91/92 de `docs/CasosDeUso` | `verificar_criterios.py` y `verificar_boveda.py` verdes | revertido: retirar los documentos con las tablas vivas rompe `verificar_boveda.py` (entidades sin caso de uso, restricciones R-ORG sin citar, total_casos) | A MEDIAS — Qué anda: nada nuevo. Qué falta: retirarlos junto con `CONTRAER_*` (H5.S1.M3) y las entidades/restricciones R-ORG. Dónde quedó: documentos en su lugar · dec8 lote5 (2026-12-10): Sin cambio: retirar CU-90/91/92 sigue atado a `CONTRAER_*` (H5.S1.M3) y a las entidades/restricciones R-ORG; verificar_boveda sigue verde con los documentos en su lugar. |

## H2 — Matriz negativa (BOLA)
**CA:** Cada hueco cerrado tiene un test que pide el recurso ajeno (o sin permiso) y afirma 401/403/404; el tope baja.
**DoD:** `python3 scripts/verificar_matriz_negativa.py` y `--bajar-tope`.
**Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `transparencia`: BOLA real en `revocarCertificado` + 4 huecos | ajeno no revoca; huecos 4→0 | `CU75RechazosTest` 7/7 (falla sin el arreglo), `ReputacionControllerWebTest` verde → `evidencia/h2s1m1-transparencia-bola-certificado.txt` | HECHO |
| H2.S1.M2 | `tarifas`: 403/401 por permiso en 5 operaciones sin titular | huecos 5→1 | `./gradlew :servicios:tarifas:webTest` BUILD SUCCESSFUL | HECHO |
| H2.S1.M3 | `grupos`: BOLA real en `consultarActividad` (CU-16) | otra persona sin `BILLETERA_VER_TERCEROS` → 403 | `ActividadEnGruposWebTest` 5 tests → `evidencia/h2s1m1-grupos-actividad-bola.txt` | HECHO |
| H2.S1.M4 | Resto de huecos (67): `publicidad` 21, `identidad` 13, `conversaciones` 8, `erp`/`cumplimiento`/`auditoria` 5 c/u, `grupos` 7, `organizador` 2, `tarifas` 1, `transparencia` 0 | tope en 0 | `verificar_matriz_negativa.py` | HECHO — dec9 lote5 (2026-12-10): CERRADA la ultima pareja de huecos de `organizador` (`aprobarTarea`, `anotarEjecucion`) y tambien `programarTarea`, que tenia el mismo BOLA. Decision aplicada (supuesto a confirmar con Pablo, opcion recomendada de la fila, como S2): puerto `AdministradoresDeGrupo` hacia `grupos`; ruta nueva `GET /grupos/{grupoId}/administrador/propio` (`consultarSiAdministroElGrupo`, permiso `GRUPO_ADMINISTRAR`, contesta solo por quien llama, backoffice no cuenta); `CU96EjecutarTarea` exige ser administrador del grupo de la tarea (403) y falla cerrado si `grupos` no contesta (503, AP-CU96-06). Prueba REAL contra la base: `CU96TareaAjenaTest` 3/3 (ajeno no aprueba/anota/programa; sin respuesta falla cerrado); adaptador `AdministradoresDeGrupoPorHttpTest` 3/3 (doble declarado, tres niveles); `AdministradorDelGrupoWebTest` 7/7; `CU96*` existentes 15/15 con el doble. Matriz negativa: organizador 2→0, tope bajado. Evidencia `../2026-12-10-dec9-lote5/evidencia/h2s1m4-*.txt`. No cubierto: el `grupos` real contestandole al adaptador (TEST: levantar `grupos` y `organizador` del compose y probar `POST /tareas/{id}/aprobar` con un ORGANIZADOR ajeno → 403). |

## H3 — Lecturas de dueño (H1.S2.M2 del plan de correcciones)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | `diasMora`/`montoInvolucrado`/posiciones (`garantia`) y `deducciones`/`bruto`/`recaudado` (`entregas`) leídos de su dueño | el cliente ya no los manda | tests de `garantia` y `entregas` | A MEDIAS — Qué anda: nada nuevo (la decisión y el molde quedaron registrados). Qué no anda: los campos siguen en los contratos. Qué falta: el contrato nuevo de H3.S2.M1/H3.S3 (sesiones dec6 hermanas sobre los mismos archivos) y recién entonces retirar los campos con versión nueva, con `RecaudoPorHttp` como molde y doble en tres niveles. Dónde quedó: sin cambios de código. · dec8 lote5 (2026-12-10): Sin cambio: depende del contrato nuevo de H3.S2.M1/H3.S3 (mismas rutas que otras sesiones); retirar campos del contrato sin ese consumidor rompe a los clientes. |

## H4 — Cuenta 9.x y aprobaciones (H2.S1.M3/M8/M9 del plan de correcciones)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Renombrar `RESERVA_RESPALDO` y retirar 9.x | cuenta propia del fondo | grep + suites | A MEDIAS · 2026-12-10 (dec7). La cuenta lógica `RESERVA_RESPALDO` ya se renombró a `FONDO_DE_GARANTIA` (supuesto S3 a confirmar con Pablo; 62 pruebas, 0 fallos). Falta retirar el flujo viejo del recargo (`DestinoDelCobro.FONDO_GARANTIA`) cuando exista el consumidor del modelo A. · dec8 lote5 (2026-12-10): Sin cambio: `garantia` (`IngresoAlFondo`) consume hoy `destino=FONDO_GARANTIA` del evento de aporte; retirar el flujo antes de que exista el consumidor del modelo A dejaría el fondo sin ingresos. |

## H5 — Organizador (H2.S1.M6 del plan de correcciones; H2.S1.M2/H4.S1.M2 de dec2-organizador)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Decisiones S1 (CU-93 se conserva) y S2 (clave del anunciante de `publicidad`) registradas | supuestos en PLAN y REPORTE | lectura | HECHO |
| H5.S1.M2 | Implementar S2 en `publicidad` | anunciante por usuario creador con KYC | suites de `publicidad` | HECHO — dec9 lote5 (2026-12-10), supuesto S2 a confirmar con Pablo: `publicidad.anunciante.organizador_id` → `usuario_creador_id` (puml, Restricciones.md, bóveda de `anunciante`, DDL/índice/CHECK/comentarios regenerados, catálogo de datos); contrato `publicidad` 2.0.0 INCOMPATIBLE (`EntradaAnunciante.organizadorId` → `usuarioCreadorId`, sin convivencia, DEV) con cliente Angular regenerado y el formulario del backoffice migrado (`yarn typecheck` sin errores); CU-110 tipo ORGANIZADOR exige KYC ≠ NINGUNO (`identidad`, `KycDeIdentidad`) y que la persona haya creado un grupo (`grupos`, ruta nueva `GET /grupos/creadores/{usuarioId}`, solo `SERVICIO_PUBLICIDAD`; puerto `CreadoresDeGrupo` + adaptador con circuit breaker): AP-CU110-01 si no, AP-CU110-05 si no contestan (falla cerrado). Bóveda CU-110 actualizada. Pruebas: `publicidad` test+webTest+integrationTest completos en verde (CU110RechazosTest 5/5 con 3 casos nuevos; `CreadoresDeGrupoPorHttpTest` tres niveles); `grupos` `CreadorDeGrupoWebTest` y `CU20CreoUnGrupoTest` (base real) en verde; esquema aplicado ×2 sin error sobre base nueva; `verificar_criterios` y `verificar_boveda` sin divergencias. Se corrigió además un TEST_BUG ajeno: `ResenasAjenasWebTest` y `RecursoAjenoDeResenasWebTest` no cargaban contexto (faltaba `@MockitoBean PropiedadDeAnunciante`). Evidencia `../2026-12-10-dec9-lote5/evidencia/h5s1m2-*.txt`. No cubierto: el `grupos` real contestándole al adaptador (TEST: `curl` con el token de servicio de publicidad a `GET /grupos/creadores/{usuarioId}` en el stack) y la base de TEST con el renombre (la columna se renombra con la expansión/contracción de TEST: Pablo aplica con backup, 97.3.6; en una base existente `CREATE TABLE IF NOT EXISTS` NO renombra: hace falta `ALTER TABLE publicidad.anunciante RENAME COLUMN organizador_id TO usuario_creador_id` aprobado por Pablo). |
| H5.S1.M3 | `CONTRAER_*` de las tablas del organizador profesional | tablas fuera | respaldo restaurado + conteo | A MEDIAS (dec8 decB 2026-12-10) — Pablo autorizo contraer; esta fila hace SOLO el codigo y NO toca TEST. **Qué anda:** `CONTRAER_H5S1M3 = True` en `scripts/modelo.py` + `escribir_contract_h5s1m3()` en `scripts/generar_ddl.py` → `sql/15_infra/contract_h5s1m3_organizador_profesional.sql` (incluido en `aplicar.sql`); el `.puml`, `Restricciones.md`, semillas (minimos/dev/volumen) y pruebas ya no declaran ni usan las tablas. Tablas que se BORRAN (6, en este orden, sin CASCADE): `organizador.decision_habilitacion`, `organizador.solicitud_organizador`, `organizador.diligencia_reforzada_comprobada`, `organizador.requisito_habilitacion`, `organizador.capacitacion_organizador`, `organizador.contrato_organizador`; ademas el trigger `grupos.tg_grupo_contrato_organizador` y las funciones `grupos.fn_org_validar_contrato_grupo()` y `fn_org_contrato_inmutable()`. Se QUEDAN a proposito (aun las usa algo): `organizador`, `evaluacion_desempeno`, `metrica_organizador` (FK de CU-93 y de `grupos.grupo.organizador_id`), `sancion_organizador`, `apelacion_sancion_org`, `regla_automatizacion`, `tarea_automatizada`, `ejecucion_tarea`. Probado en PostgreSQL 16 LOCAL desechable: base existente + `aplicar.sql` ×2 (1.ª borra y deja en el log las filas de cada tabla; 2.ª sin efecto), base nueva ×2, deriva modelo↔base en verde, semillas idempotentes (docs/trabajo/2026-12-10-dec8-decB/evidencia/h5s1m3-*.txt); `organizador` 15+63+53 en verde, `publicidad` 228 y `grupos` 398 de integracion en verde. **Qué no anda / qué falta exactamente:** (1) respaldo verificado (restauracion de prueba), conteo previo y aplicacion en TEST: los hace el orquestador desde la Mac (97.3.6); (2) la bóveda (`docs/Modelos/Entidades/07 …/*.md` de las 6 tablas y los CU-90/91/92) no se regenero para no mezclar ruido ajeno: va con `h12 H1.S1.M2`. **Dónde quedó:** rama `claude/dec8-decB-20261210`, compila; REVERSA = restaurar las 6 tablas desde el pg_dump previo y poner `CONTRAER_H5S1M3 = False`. Historial: BLOQUEADO — DECISION_REQUIRED (decisión de negocio y acción destructiva sobre algo compartido): aplicar `CONTRAER_*` borra tablas de TEST/producción y exige res… → A MEDIAS |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Choque con las demás sesiones dec6 (H3) en `RESERVA_RESPALDO`, `EntradaLiquidacion`, `EntradaDeclaracion` | conflicto de merge | no se tocaron esos archivos |
