# Reporte — step-up de gobierno con el contexto de sesión fijado (RLS)

> **AVANCE: 3 / 3 — 100,0 %.** CI de PR #556 en verde sobre 8468dd43 (mergeable, sin mergear).

- Fecha: 2026-11-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/gu-b-cu08` (desde `origin/dev` 8fb94490)
- Peldaño: `TESTED` (reproducción SQL real + `integrationTest` de identidad en CI). No `VERIFIED`: sin despliegue con backoffice real.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.M1 | 42501 reproducido con el rol real `svc_identidad` sin contexto; con el contexto de `Datos.conContexto`, el INSERT pasa | `psql` sobre PostgreSQL 16 local con `sql/aplicar.sql` | PASS — `evidencia/reproduccion-rls.txt` |
| H1.M2 | `CU08StepUpConRolRealTest`: con `SET LOCAL ROLE svc_identidad` gasta la evidencia sin 42501 y rechaza el doble uso con AP-CU08-09 | CI `./gradlew integrationTest` (job «Los cinco corredores») | PASS — run del job 142097464885, `:servicios:identidad:integrationTest` ejecutada, `BUILD SUCCESSFUL` |
| H1.M3 | `ReglasDeGobierno.exigirStepUp` gasta la evidencia dentro de `Datos.conContexto` (`@Transactional` MANDATORY) | CI completa de 8468dd43 (formato/spotless, reglas propias, integración, imagen) | PASS — 10/10 check-runs aplicables en success |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
```text
## 1) rol real svc_identidad, SIN contexto (como hoy ReglasDeGobierno.exigirStepUp)
ERROR:  42501: new row violates row-level security policy for table "evidencia_step_up_consumida"
## 2) rol real svc_identidad, CON el contexto de Datos.conContexto
INSERT 0 1
```

## No cubierto
- El resto de las pruebas de integración siguen corriendo como superusuario: otros caminos con RLS podrían tener el mismo defecto. Recomendado: una base de pruebas con el rol de la app (decisión de la sesión principal).
- CU-135/CU-136 los corrige el lote F (#555), fuera de este alcance.

## Desvíos del plan
- Primera CI (c6dbd299) en rojo por TEST_BUG: la prueba se llamaba `ReglasDeGobiernoConRolRealTest`, caía en la tarea unitaria sin contenedor y `armar()` vencía a los 5 s. Renombrada a `CU08StepUpConRolRealTest` (patrón de `integrationTest`).
- La prueba y el arreglo van en un solo push para no gastar dos corridas de CI; el rojo queda demostrado con la reproducción SQL.

## Riesgos residuales
- `MANDATORY` lanza si un llamador futuro no abre transacción: es intencional (consumir la evidencia fuera del acto la gastaría aunque el acto falle).

## Decisiones y ambigüedades
Ninguna nueva.

## Conciliación 2026-12-01 (orquestadora, sesión session_01979NUjuGtxGjtpR6w8PLXu)

Los IDs del PLAN.md pasaron de `H<n>.M<n>` a `H<n>.S1.M<n>` (y `H3.M8.<n>` a `H3.S8.M<n>`) para que `plan_status.py` los cuente (regla 20: tres capas). Mismo contenido, mismo orden.
