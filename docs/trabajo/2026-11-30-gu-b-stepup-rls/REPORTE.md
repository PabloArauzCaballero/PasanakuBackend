# Reporte — step-up de gobierno con el contexto de sesión fijado (RLS)

> **AVANCE: 1 / 3 — 33,3 %.** H1.M2 y H1.M3 escritos; esperan la CI (Gradle local bloqueado por 429).

- Fecha: 2026-11-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/gu-b-cu08` (desde `origin/dev` 8fb94490)
- Peldaño: H1.M1 `TESTED` (reproducción SQL real); H1.M2–M3 `WRITTEN`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.M1 | 42501 reproducido con el rol real `svc_identidad` sin contexto; con el contexto de `Datos.conContexto`, el INSERT pasa | `psql` sobre PostgreSQL 16 local con `sql/aplicar.sql` | PASS — `evidencia/reproduccion-rls.txt` |

## A medias
### H1.M2–M3 — Prueba con el rol real y arreglo
- Qué anda: `ReglasDeGobierno.exigirStepUp` consume dentro de `Datos.conContexto` y lleva `@Transactional(propagation = MANDATORY)` (todos sus llamadores ya son transaccionales: `GobiernoDeAccesos.asignar/revocar`, `CU08DarDeBaja.ejecutar`, `GestionarUsuariosInternos.crear/actualizar/desbloquear`, `RecuperacionesDeAcceso.aprobar`). Prueba nueva `ReglasDeGobiernoConRolRealTest` (`SET LOCAL ROLE svc_identidad`, consumo real, doble uso → AP-CU08-09). Formato con palantir local; verificadores Python en 0.
- Qué no anda: nada observado; no se ejecutó Java localmente.
- Qué falta exactamente: CI verde de la PR (`integrationTest` de identidad).
- Dónde quedó: `servicios/identidad/.../aplicacion/ReglasDeGobierno.java`, `.../test/.../ReglasDeGobiernoConRolRealTest.java`, constructores en `BaseDeGobiernoCU08` y `BaseDeCuentaDeOperador`.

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
Ninguno. La prueba y el arreglo van en un solo push para no gastar dos corridas de CI; el rojo queda demostrado con la reproducción SQL.

## Riesgos residuales
- `MANDATORY` lanza si un llamador futuro no abre transacción: es intencional (consumir la evidencia fuera del acto la gastaría aunque el acto falle).

## Decisiones y ambigüedades
Ninguna nueva.
