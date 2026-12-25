# Reporte — Cierre de los planes chicos de octubre

> **AVANCE: 8 / 8 — 100,0 %** (microtareas de este triage; el avance de cada plan está en su propio REPORTE).

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cierre-octubre-chicos-20261208`
- Peldaño de evidencia: `TESTED`/`VERIFIED` por microtarea cerrada (salidas literales en cada `evidencia/triage-20261208-*.txt`); lo DESCARTADO no sube peldaño.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M8 | De 52 microtareas abiertas: 19 HECHO, 25 DESCARTADO, 8 siguen | `python3 .claude/hooks/plan_status.py --root .` | ver tabla de abajo |

| Plan | Antes | Ahora | HECHO nuevos | DESCARTADO nuevos | Siguen |
|---|---|---|---|---|---|
| ejecutar-reportes | 0/4 | 4/4 | 4 | 0 | 0 |
| arreglos-ci-y-backoffice | 6/10 | 10/10 | 4 | 0 | 0 |
| resolver-conflictos-prs-60-63 | 1/11 | 6/11 | 5 | 4 | 0 |
| codigo-acceso-por-correo | 10/14 | 11/14 | 1 | 3 | 0 |
| traspaso-por-subasta | 15/21 | 15/21 | 0 | 5 | 0 |
| arenas-e-inicio-75 | 23/36 | 25/36 | 2 | 9 | 1 (decisión) |
| recorrido-real-local | 15/20 | 16/20 | 1 | 3 | 1 |
| tableros-por-rol | 71/82 | 73/82 | 2 | 1 | 6 |

## A medias
ninguna (las 8 que siguen están en BLOQUEADO o A MEDIAS dentro de su plan, con su detalle).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| arenas H2.S2.M1 | BLOQUEADO (DECISION_REQUIRED) | Pablo: ¿entra el endpoint agregado por etapa y el resumen de cierre de grupo? |
| tableros H4.S1.M8, H4.S2.M3, H5.S2.M2, H6.S1.M3, H6.S2.M3, H6.S3.M4 | BLOQUEADO | Levantar la pila real completa (Kafka + servicios + backoffice) y correr los E2E; cada una está simulada en 3 niveles en su plan. No se intentó en esta corrida |
| recorrido H2.S2.M2 | A MEDIAS | Rutas con parámetro, móvil/tablet/oscuro y doble revisión de capturas |

## Evidencia
Índice: `docs/trabajo/<plan>/evidencia/triage-20261208-*.txt` (webTest auditoria 82/82; ng test configuración 56/56 y regresión backoffice 1679/1679; aportes integrationTest 16/16; identidad 3/3; nucleo-financiero CU14 y recargo, 0 fallas; `flutter test` etapas 26/26 y goldens 322/322; Collector real con redacción; `gh api pulls/…`).

## No cubierto
- Verificación en TEST/Contabo (sin acceso a servidores, por instrucción).
- Goldens en macOS y de `packages/diseno_flutter`; captura en dispositivo contra backend real.
- Spans emitidos por un servicio Spring real hacia el Collector.

## Desvíos del plan
- Ningún código de producto se escribió: lo que faltaba ya estaba hecho por trabajos posteriores o es acción de servidor.

## Riesgos residuales y deuda
- 25 DESCARTADOS por «superada»: son juicios míos, cada uno lleva «confirmar con Pablo». Los más discutibles: H2.S1.M1–M5 de arenas (gamificación rehecha en 2026-11-21 H3.S7) y H3.S3.M2/H3.S4 de recorrido (ADR-046).
- El PLAN de `codigo-acceso-por-correo` tenía un REPORTE desactualizado (0/13); se corrigió.

## Decisiones y ambigüedades
- Entorno: se levantó Postgres descartable (5433), Docker y Flutter 3.44.8 en el contenedor para poder correr integración y goldens; se apagan al cerrar.
