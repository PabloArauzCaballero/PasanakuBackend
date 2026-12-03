# Plan — step-up de gobierno consume la evidencia con el contexto de sesión fijado (RLS)

- Fecha: 2026-11-30 · Repo: PasanakuBackend (`servicios/identidad`) · Rama: `claude/gu-b-cu08` desde `origin/dev` 8fb94490
- Predecesor: lote B (#516) y defecto hallado por el lote F contra identidad real (#555, que corrige CU-135/CU-136).
- Resultado observable: con el rol real del servicio (`svc_identidad`, RLS forzada), asignar/revocar roles, alta, suspensión, reactivación, baja, desbloqueo y la aprobación de una recuperación consumen la evidencia step-up sin 42501.
- Kill-test: `ReglasDeGobierno.exigirStepUp` bajo `SET LOCAL ROLE svc_identidad` y sin contexto previo lanza 42501.

## Hechos
- `ReglasDeGobierno.exigirStepUp` llama a `EvidenciaDeStepUp.consumir` FUERA de `Datos.conContexto`; lo usan `GobiernoDeAccesos`, `CU08DarDeBaja`, `GestionarUsuariosInternos` y `RecuperacionesDeAcceso.aprobar`.
- `evidencia_step_up_consumida` tiene RLS forzada: `usuario_id = fn_seg_usuario_actual() OR privilegiado OR sistema` (`sql/40_reglas/restricciones.sql:1665-1690`).
- Las pruebas de integración corren como superusuario: no veían la política.

## Alcance
- IN: `ReglasDeGobierno` (fijar contexto antes de consumir), sus dos construcciones en pruebas, una prueba de integración con el rol real.
- OUT: CU-135/CU-136 y `ReglasDeGobiernoDeRoles` (#555, lote F); `EvidenciaStepUpConsumidaRepositorioTest` (lo toca #555).

## H1 — El step-up de gobierno funciona con el rol real
**CA:** Dado el rol `svc_identidad` con RLS, cuando un acto de gobierno exige step-up con evidencia válida, entonces la evidencia queda consumida y no hay 42501; con la evidencia ya usada, AP-CU08-09.
**DoD:** reproducción en rojo (SQL con el rol real, PG 16 local) · prueba de integración en CI verde · spotless · REPORTE.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir el 42501 con el rol real sin contexto | 42501 sin contexto, OK con contexto | `psql` PG16 local → `evidencia/reproduccion-rls.txt` | HECHO |
| H1.S1.M2 | Prueba de integración `CU08StepUpConRolRealTest` (rol real, consumo real, doble uso) | falla sin el arreglo | CI `integrationTest` | HECHO (CI 8468dd43; el rojo se demostró por SQL, ver REPORTE) |
| H1.S1.M3 | `ReglasDeGobierno` consume dentro de `Datos.conContexto` | prueba en verde | CI `integrationTest` + spotless | HECHO (CI 8468dd43) |
