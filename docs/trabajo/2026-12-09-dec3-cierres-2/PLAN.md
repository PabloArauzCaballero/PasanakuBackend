# Plan — Cierres dec3 (segunda tanda): vacíos del backoffice, app sin subasta y triage de L1–L6

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: [cierre-tanda2](../2026-12-08-cierre-tanda2/PLAN.md), [dec3-cierres](../2026-12-09-dec3-cierres/PLAN.md), [dec3-tanda2](../2026-12-09-dec3-tanda2/PLAN.md), [impl-backoffice-viejos](../2026-12-08-impl-backoffice-viejos/PLAN.md)
- Resultado observable: cada fila asignada queda HECHO con su DoD corrido, DESCARTADO por una D, o A MEDIAS/BLOQUEADO con la causa demostrada y la simulación de tres niveles (regla 65) cuando aplique.
- Kill-test: `yarn test:front` sobre `vacios-con-explicacion.spec.ts` en rojo, o `flutter test` de la app con una pantalla de subasta.

## Alcance
- IN: filas listadas abajo; un arreglo de `pantalla-operaciones.ts` (atributo `mensaje` que no es input de `ap-estado-vacio`).
- OUT: filas que exigen a Pablo (D32, ticket de GitHub, CU-69, publicidad/CU-93); TEST remoto; datos vivos.
- Ambigüedades: ninguna nueva.

## H1 — Cierres
**CA:** Dado cada fila asignada, cuando se corre su DoD sobre `origin/dev` + esta rama, entonces su estado coincide con la salida.
**DoD:** `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-09-dec3-cierres-2/PLAN.md`
**Estado:** TODO

### H1.S1 — Microtareas
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | impl-backoffice-viejos H1.S1.M2 y dec3-cierres H1.S1.M4 (vacíos mudos, ya resueltos por `a23d5f989`) + arreglo `mensaje`→`explicacion` en operaciones | auditoría de vacíos mudos = 0 y spec en verde | `yarn ng test --include=src/app/vacios-con-explicacion.spec.ts` → 1 passed (`evidencia/H1S1M1-spec-vacios.txt`); auditoría `evidencia/H1S1M1-auditoria.txt`: los 6 restantes son vacíos por filtro/permiso con porqué deducido del motivo (criterio del spec). Cierre real: commit `a23d5f989` (H3.S3.M1); aquí se corrigió además `mensaje=` (no es input) → `explicacion=` en `pantalla-operaciones.ts`. Sin spec propio de esa pantalla: el cambio es de atributo, no ejercitado en navegador | HECHO |
| H1.S1.M2 | dec3-tanda2 H1.S1.M4 y l4l6 H2.S1.M4 (app sin subasta) | `dart analyze` y `flutter test` en verde; ninguna ruta de subasta | `flutter analyze` + `flutter test` + `vitest run` simulado: ver `evidencia/H1S1M2-*.txt` (analyze 0 issues; test 2118 passed; simulado 554 passed). Supersede el 410 del CA: contrato 4.0.0 → 404 | HECHO |
| H1.S1.M3 | cierre-tanda2 H1.S1.M2–M5 (L1, L2, L3L5, L4L6): triage de lo abierto contra `dev` | cada fila abierta re-triada con evidencia; las que ya cierra dev, HECHO | Re-triage con cifras y causas contra `dev dd2a0e81c` escrito en las 4 filas de cierre-tanda2; L2 23/27, L3L5 18/30, L4L6 22/30, L1 15/20. Las filas subyacentes abiertas exigen TEST, backup/DROP, decisión de Pablo o lotes de dinero/contrato por servicio: no cerrables en esta sesión sin falsear. A MEDIAS legítimo | A MEDIAS · **2026-12-10 (dec7):** triage vigente: lo abierto de cierre-tanda2 no cambió en dec7; las filas que quedan son de Pablo/TEST o sin fuente. · **2026-12-10 (dec8-lote9):** triage vigente contra tren3: L1 17/21, L2 25/27, L3L5 25/34, L4L6 28/30 (ver cierre-tanda2). Lo que queda exige TEST, DROP, decision de Pablo o plataforma |
| H1.S1.M4 | dec3-cierres H1.S1.M6, M7, M8: triage | estado actual contra `dev`, sin tocar lo de Pablo | M7 → H3.S1.M1 cerrada HECHO (D32 firmada, hash coincide, `evidencia/H1S1M4-D32-inventario.txt`); M6, M7 (H2.S1.M3) y M8 re-triadas sin cambio, dependen de Pablo/backup/trace de CI | A MEDIAS — dec9 lote5 (2026-12-10): triage vigente contra la rama del lote: M7 (H3.S1.M1 de dec3-cierres) sigue HECHO; M6, M7 (H2.S1.M3) y M8 de dec3-cierres dependen de Pablo (firma/decisión de negocio), del backup + DROP en TEST (acción destructiva, 97.3.6) o del trace de un fallo de CI (ver H1.S1.M6 de dec3-correcciones-c). No hay código pendiente que se pueda cerrar aquí sin falsear. TEST: `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-09-dec3-cierres/PLAN.md` tras la respuesta de Pablo. |
