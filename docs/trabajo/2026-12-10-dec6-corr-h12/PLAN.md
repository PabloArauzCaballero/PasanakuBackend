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
| H2.S1.M4 | Resto de huecos (67): `publicidad` 21, `identidad` 13, `conversaciones` 8, `erp`/`cumplimiento`/`auditoria` 5 c/u, `grupos` 7, `organizador` 2, `tarifas` 1, `transparencia` 0 | tope en 0 | `verificar_matriz_negativa.py` | A MEDIAS · 2026-12-10 (dec7). Huecos 67→16, ver `../2026-12-10-dec7-corr-h12/PLAN.md` H1.S1.M2. Siguen: `publicidad` 12, `organizador` 2, `grupos` 1, `auditoria` 1. · dec8 lote5 (2026-12-10): dec8 lote5: huecos 16→2 con pruebas REALES contra la base (`CU69CanjeTest#canjeAjenoNoSeApropiaLaInvitacion`, `CU143DocumentosDelExpedienteTest#expedienteAjeno`) y 9 vínculos declarados a pruebas existentes que ya rechazan al actor ajeno (`evidencia` en `../2026-12-10-dec8-lote5/evidencia/h2s1m4.txt`). Quedan 2: `organizador` `aprobarTarea` y `anotarEjecucion`: `tarea_automatizada` tiene `grupo_id` pero `organizador` no sabe qué grupos administra una persona (eso es de `grupos`), así que cualquier ORGANIZADOR puede aprobar/anotar cualquier tarea. Es una decisión de negocio/contrato (DECISION_REQUIRED, a confirmar con Pablo: ¿puerto `AdministradoresDeGrupo` hacia `grupos` como en S2?); sin ella no hay prueba negativa honesta que escribir. Tope bajado a 2. |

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
| H5.S1.M2 | Implementar S2 en `publicidad` | anunciante por usuario creador con KYC | suites de `publicidad` | A MEDIAS — Qué falta: renombre de columna en `modelo.py`, DDL/jOOQ/clientes regenerados, puerto `Organizadores` → pregunta a `grupos`, ~10 pruebas reescritas. Dónde quedó: sin cambios de código. · dec8 lote5 (2026-12-10): Sin cambio: exige endpoint nuevo en `grupos` (¿creó un grupo y tiene KYC?), contrato, clientes y reescribir ~10 pruebas; no cabe sin dejar `publicidad` consultando un endpoint inexistente. Diseño de dec7 H1.S1.M3 vigente. |
| H5.S1.M3 | `CONTRAER_*` de las tablas del organizador profesional | tablas fuera | respaldo restaurado + conteo | BLOQUEADO — DECISION_REQUIRED (decisión de negocio y acción destructiva sobre algo compartido): aplicar `CONTRAER_*` borra tablas de TEST/producción y exige respaldo restaurado y conteo previo (97.3.6); la firma y la aplica Pablo. El código no tiene contrato ajeno que simular |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Choque con las demás sesiones dec6 (H3) en `RESERVA_RESPALDO`, `EntradaLiquidacion`, `EntradaDeclaracion` | conflicto de merge | no se tocaron esos archivos |
