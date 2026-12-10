# Plan — dec3 correcciones C: filas H0.S1.M2, H1.S2.M2, H1.S4.M1, H2.S1.M3/M5/M6 y kong H6.S1.M10

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-09-dec3-cierres`, `2026-12-09-dec2-organizador`
- Resultado observable: cada fila queda HECHO con su DoD corrido sobre `origin/dev` y salida en `evidencia/`, o A MEDIAS/BLOQUEADO con causa demostrada y simulación de tres niveles (regla 65) cuando falta un colaborador.
- Kill-test: una fila marcada HECHO cuyo comando no pasa hoy.

## Alcance
- IN: filas del plan `2026-11-21-plan-correcciones` (H0.S1.M2, H1.S2.M2, H1.S4.M1, H2.S1.M3, H2.S1.M5, H2.S1.M6) y `2026-12-02-kong-capturas-microservicios` H6.S1.M10; evidencia y estado en esos planes.
- OUT: H3.S3.M8 y H3.S8.M7 (de Pablo); TEST; despliegues; contracciones en TEST/producción (97.3.6, las aplica Pablo).
- Ambigüedades: ninguna nueva (la de la cuenta 9.x del recargo por mora sigue abierta en H2.S1.M3, `DECISION_REQUIRED`).

## H1 — Filas
**CA:** Dada cada fila, cuando se corre su DoD en esta sesión, entonces su estado coincide con lo observado.
**DoD:** `python3 .claude/hooks/plan_status.py --path <PLAN>`; salidas en `evidencia/`.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H1.S4.M1 `CampoMonto` con Flutter (F1.S4.M1) | casos «12.50»→`12.50`, «1.250,50»→`1250.50` pasan | `flutter test test/unidad/interpretar_monto_test.dart` en `packages/diseno_flutter` | HECHO — 32 verdes rc=0 (`evidencia/H1S4M1-flutter-unidad.txt`) |
| H1.S1.M2 | H0.S1.M2 stack local completo (compose, MinIO desde espejo) | todos los servicios healthy | `docker compose ps` + `curl /actuator/health` | HECHO — 17 imágenes construidas, 17 readiness UP + gateway 200 (`evidencia/H0S1M2-stack-local.txt`) |
| H1.S1.M3 | H1.S2.M2 campos de negocio del cliente (garantia/entregas) | triage con código | `grep` de DTO de entrada | A MEDIAS — `EntregasController.java:120` ya responde 410; falta un endpoint de servicio en `aportes` y cierre del reparto de disolución (H3.S3.M6): DECISION_REQUIRED (qué importe vale en una disolución) · dec8-lote7 2026-12-10: sin decisión nueva: D1–D32 no fijan qué importe vale en una disolución (D23 cubre solo deducciones de una entrega); sigue DECISION_REQUIRED de negocio, ya con simulación de tres niveles (`DisolucionConCifrasDeDuenosResilienciaTest`, dec3). Sin cambios |
| H1.S1.M4 | H2.S1.M3 y M5 esquema (deriva, humo) | deriva verde | `scripts/generar_ddl.py`, aplicar.sql x2, humo | A MEDIAS — consultas de esquema en 0 y generadores sin diff (`evidencia/H2S1M3M5-consultas.txt`); lo que falta es decisión sobre cuentas 9.x y acceso a TEST (Pablo) · dec8-lote7 2026-12-10: sin decisión nueva sobre las cuentas 9.x (D21–D24 no las cubren) ni acceso a TEST; consultas de esquema y generadores al día (ver reporte dec8-lote7). Sin cambios |
| H1.S1.M5 | H2.S1.M6 organizador (D25) | triage con código | lectura de `servicios/organizador` | A MEDIAS — CA «participante con KYC crea grupo» verde (`evidencia/H2S1M6-grupos-cu20.txt`); falta decisión sobre CU-93, `publicidad` y sustitución, y la contracción con backup (Pablo) · dec8-lote7 2026-12-10: D25 ya aplicada (el creador con KYC administra). Falta la contracción de las tablas del organizador profesional, que exige DROP y backup restaurado y probado: D25 no lo autoriza (acción destructiva). Se encontró además un BOLA en CU-96 (ver `2026-12-10-dec6-tanda2-a` H1.S1.M3). Sin cambios de estado |
| H1.S1.M6 | kong H6.S1.M10 intermitente | triage | `--repeat-each` del e2e | A MEDIAS — 60+60 repeticiones, e2e 36 verdes, sonda 0/360 (`evidencia/H6S1M10-*.txt`); causa sin demostrar, sin arreglo especulativo · dec8-lote7 2026-12-10: sin traza nueva; el e2e de invitación no se reprodujo en esta sesión (no se corrió: sin navegadores instalados en el contenedor). Sin arreglo especulativo; sigue A MEDIAS |
| H1.S1.M7 | gates, merge origin/dev, REPORTE, PR a dev | gates verdes | ver tarea | HECHO — merge sin conflictos; `verificar_criterios` sin divergencias; 4 generadores sin diff; `spotlessApply testBarrido` y `generateOpenApiClients` rc=0 (`evidencia/gates-*.txt`); PR en el REPORTE |
