# Plan — dec5: filas abiertas de tanda2 (l1, l2, l3l5, l4l6, dec3-tanda2-2)

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend · Predecesor: 2026-12-09-dec4-recarga-tanda2
- Rama: `claude/dec5-tanda2-20261210` (desde `origin/pablo/tren-20261209`; `origin/claude/dec4-recarga-tanda2-20261209` mergeado sin conflictos)
- Resultado observable: cada fila abierta de los cinco planes queda HECHO con salida pegada, o BLOQUEADO/DESCARTADO con motivo y simulación de tres niveles (regla 65); nada se presenta como más de lo verificado.
- Kill-test: una fila marcada HECHO cuyo comando del DoD no produzca la salida pegada.

## Alcance
- IN: servicios `nucleo-financiero`, `grupos`, `transparencia`, `garantia`, `identidad` (solo lo que una fila abierta nombra), docs de los cinco planes.
- OUT: todo lo que exige a Pablo en persona (iPhone, TestFlight), decisiones de negocio sin tomar, despliegues, merges, push a dev/test/main.
- Ambigüedades registradas: ver cada fila; las DECISION_REQUIRED (disolución, anunciante, cuentas 9.x) siguen abiertas.

## H1 — Cierre de las filas abiertas de tanda2
**CA:** Dado el recuento de las cinco tablas de plan, cuando termina la sesión, entonces cada fila abierta tiene un estado honesto con evidencia o con su causa y su doble de tres niveles.
**DoD:** `python3 .claude/hooks/plan_status.py --path <plan>` por plan · gates (testBarrido, verificar_criterios, verificar_matriz_negativa, spotlessApply) en verde.
**Estado:** EN CURSO

### H1.S1 — Filas
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | l3l5 H1.S1.M5 (DINERO-002): un alias homónimo no resuelve destino y la transferencia responde 422, nunca paga a un cualquiera | homónimos → 422 AP-CU12-02 sin llamar al caso de uso | `:servicios:nucleo-financiero:test --tests '*ResolverDestinoTest'` → verde, tres niveles | HECHO (3/0 + grupos 11/0, evidencia/H1S1M1-alias-homonimo.txt) |
| H1.S1.M2 | l3l5 H1.S2.M13: disparo del sello al cerrar periodo/entrega/disolución (productor, consumidor idempotente, dueño apagado) | periodo cerrado queda sellado sin llamada manual; el mismo evento dos veces sella una vez | `:servicios:transparencia:integrationTest` dirigido | HECHO (para el CA del periodo; ENTREGA/DISOLUCION → l3l5 H1.S2.M14; evidencia/H1S1M2-sello-por-periodo.txt) |
| H1.S1.M3 | l1 H1.S1.M16: partición mensual de `webhook_pasarela` + `webhook_clave` | partición vencida se suelta sin DELETE; el mismo aviso en otro mes es DUPLICADO | psql + `generar_ddl.py` + deriva TODO · hallazgo dec5: hay una FK `aportes.pago_webhook.webhook_id → webhook_pasarela(id)` (sql/20_claves/03_aportes_pagos_qr.sql:130) que una PK compuesta `(id, recibido_en)` rompe; hay que decidir a qué apunta (¿`webhook_clave`?) antes de tocar `PARTICIONADAS` en `scripts/modelo.py`. Sin pasarela contratada (P-15) no hay plazo. No empezada | HECHO · dec11 lote7 (2026-12-10): espejo de `2026-11-21-tanda2-l1` H1.S1.M16, cerrada con HECHO (evidencia en `../2026-12-10-dec11-lote7/evidencia/`; REPORTE en `../2026-12-10-dec11-lote7/REPORTE.md`). La FK del historial se resolvió quitándola y reemplazándola por trigger (supuesto a confirmar con Pablo). |
| H1.S1.M4 | l1 H2.S1.M3 / l2 H1.S2.M7 / dec3 H1.S1.M4 / l3l5 H1.S2.M12: DECISION_REQUIRED de negocio | simulación de tres niveles ya corrida; se registra a quién confirmar | doc BLOQUEADO · DECISION_REQUIRED (negocio: cuatro cifras y prelación de la disolución; quién actúa por un anunciante; códigos que reemplazan a las cuentas 9.x). SIMULACION-65 ya corrida: DisolucionConCifrasDeDuenosResilienciaTest 3/0 (dec3). Confirmar con Contabilidad/Pablo | HECHO · 2026-12-10: lo último abierto era la sustitución de las cuentas 9.x: resuelta con D36. `docs/trabajo/2026-11-21-tanda2-l1/evidencia/M02-base-nueva-sin-9x.txt` |
| H1.S1.M5 | Organizador profesional (D25) y aprobaciones eliminables: l3l5 H2.S1.M1/M2, l4l6 H2.S1.M1/M2/M3/M13 | triage con lo que sí se puede cerrar hoy | — TODO · D25 destraba la decisión pero cruza grupos, organizador, identidad, backoffice y apps/movil; no cabe en esta sesión | HECHO · dec10-lote4: espejo de `2026-11-21-tanda2-l3l5` H2.S1.M1 y H2.S1.M2, ambas cerradas con HECHO (evidencia en `../2026-12-10-dec10-lote4/evidencia/`); las de `l4l6` ya figuraban cerradas · (historial) pendiente · **dec9 lote7 (2026-12-10):** re-evaluada SIN cambio: l4l6 H2.S1.M1/M2/M3/M13 ya figuran HECHO en su plan (dec6). Quedan l3l5 H2.S1.M1 (exigencia de organizador en CU-20, disparador `fn_org_validar_contrato_grupo`, CU-96, CU-68, cliente `organizadorHabilitado`, rutas de backoffice/app: 4 servicios + esquema + 2 frontends sin runner de Flutter aquí) y l3l5 H2.S1.M2, que tiene una CONTRADICCIÓN de negocio registrada (F2.L3.M10 retira la admisión humana, D7 la mantiene con escalado a 48 h); sigue en pendiente, no hay doble que la cierre: es decisión de Pablo. |
| H1.S1.M6 | Resto: l3l5 H1.S1.M7/M8, H1.S2.M1/M7/M9/M11, H3.S1.M4; l4l6 H1.S3.M2/M8/M9, H1.S4.M4; l2 H1.S2.M8; l1 | triage con motivo | — TODO · cada una exige contrato versionado (H1.S3.M2 PEP cuatro ojos: dos operaciones + CHECK + quitar campos del contrato 3.0), lote por servicio (Idempotency-Key, matriz BOLA) o Flutter/Angular sin runner (H1.S1.M7, H3.S1.M4); sin Flutter en este entorno | A MEDIAS · dec11 lote7 (2026-12-10): triage fila por fila de lo que nombra. Con estado final (HECHO): l3l5 H1.S1.M8, H1.S2.M1, H1.S2.M7, H1.S2.M9, H1.S2.M11, H3.S1.M4; l4l6 H1.S3.M2 y H1.S3.M8; l2 H1.S2.M8; y `l1` H1.S1.M16 (cerrada hoy). Sin estado final: l3l5 H1.S1.M7 (código HECHO, queda la prueba en iPhone en persona), l4l6 H1.S3.M9 (A MEDIAS) y l4l6 H1.S4.M4 (A MEDIAS; Flutter release + exportación con permiso). Qué anda: 10 de las 13 están cerradas con evidencia. Qué no anda: las 3 restantes (iPhone de Pablo; l4l6 M9 y M4 pertenecen a otras sesiones de esta tanda). Qué falta exactamente: el iPhone de Pablo (l3l5 H1.S1.M7) y cerrar l4l6 H1.S3.M9 y H1.S4.M4 en su propio plan; esta fila pasa a HECHO cuando las tres lo estén. Dónde quedó: solo documentación, sin código. |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Flutter en el entorno | filas de apps/movil no verificables | BLOQUEADO(entorno) + doble |
| Filas con datos vivos en TEST | no se aplican DDL a TEST | solo base descartable local |
