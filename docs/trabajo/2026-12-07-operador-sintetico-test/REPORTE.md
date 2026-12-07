> **AVANCE: 10 / 10 — 100,0 %** (`python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-12-07-operador-sintetico-test/PLAN.md`).

# Reporte — Operador de plataforma sintético en TEST (SINT-E2E-OP)

- Fecha: 2026-12-07 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/operador-sintetico-test`
- Corrección tras CI rojo (head a8f334a02): `verificar_seguridad.py` exigía un TOTP en el seed de todo operador de dev. Fix: TOTP marcador para OP + `arrancar_totp_test.sh` lo reemplaza + `sembrar_test.sh` no lo reactiva si hay TOTP real (`evidencia/08`, `09`).
- Peldaño de evidencia: seed + SQL del guion: `VERIFIED` contra Postgres 16 efímero con el esquema real. Guion completo: `TESTED` contra un **doble** de docker/identidad (regla 65). Contra TEST real: no se ejercitó (prohibido tocar la base de TEST). No se declara "cerrado en TEST".

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `SINT-E2E-OP` (+59170009103, `@example.invalid`, sin documento) con `ADMIN_PLATAFORMA` otorgado por `SINT-E2E-0`; ids `…03` y `…a4`, `ON CONFLICT DO NOTHING`, sintético | `python3 scripts/generar_semillas.py` | exit 0 (`evidencia/06`) |
| H1.S1.M2 | SQL embebido y `sql/61_dev/17-…sql` regenerados, nunca a mano | `git status --short` tras regenerar | solo 17 y guiones (`evidencia/06`) |
| H1.S2.M1 | `sembrar_test.sh`: OP, credencial solo con `CUENTA_OP_CLAVE` (≥16), conteos (`admin_plataforma=`), `--estado`, `--retirar`, sonda | `bash -n` + ensayo | `evidencia/03`, `evidencia/04` |
| H1.S2.M2 | `arrancar_totp_test.sh`: por omisión A, B y OP | `bash -n` | `SINTAXIS_OK` |
| H1.S2.M3 | `despliegue/TEST.md` actualizado | `grep SINT-E2E-OP despliegue/TEST.md` | presente |
| H2.S1.M1 | Esquema real + semillas mínimas + dev ×2 | `sembrar_dev.sql` ×2 | `usuarios=4 roles=4 admin_op=1` idéntico (`evidencia/05`) |
| H2.S1.M2 | SQL embebido aplicado ×2 | psql | segunda corrida sin cambios (`evidencia/02`) |
| H2.S1.M3 | R-SEG-10 intacto | INSERT SMS / sesión de OP | ambos rechazados; TOTP admitido (`evidencia/04`) |
| H2.S1.M4 | Gates CI: `aplicar.sql`, `verificaciones.sql`, humo (FALLA=0), semillas ×2, dev ×2, rechazo en producción | ver `evidencia/05` | PASS |
| H2.S1.M5 | Deriva (97.2) | `verificar_boveda.py`, `generar_ddl.py` | `TODO OK`, «Sin pendientes» (`evidencia/07`) |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Aplicar en TEST (sembrar OP, `CUENTA_OP_CLAVE`, TOTP) | TODO | Operador humano: correr los guiones en el VPS tras el merge |

## Evidencia
`evidencia/01…07`. Segunda corrida: `evidencia/02` (conteos antes = después) y `evidencia/03` (`cambios: 0` en los pasos 3 y 5). Hashes enmascarados (`<hash>`); claves de ensayo sintéticas, no las de TEST.

## No cubierto
- Reemplazo del marcador: probado a nivel SQL (mismo texto que el guion) en Postgres efímero; `arrancar_totp_test.sh` no se ejecutó. La sesión de OP con TOTP real no se ejercitó.
- Contra TEST real: nada (no se tocó). La **sonda** HTTP (`[sonda]`) salió vacía porque identidad fue simulada: no hay verificación del login de OP. Esperado a confirmar en TEST: `422`; el código exacto (`AP-CU04-03` o `-04`) para un usuario sin factor no está verificado.
- `arrancar_totp_test.sh` solo con `bash -n`: no se ejecutó (necesita llaves MFA de identidad). Se probó a nivel SQL que el trigger admite un TOTP para OP.
- Login real de OP y Newman autenticado (H3.S4.M8 del plan de Kong): pendiente de TEST.
- El hash Argon2 se calculó con argon2-cffi local; no se verificó contra Java.

## Desvíos del plan
Ninguno. El ensayo usó un doble de `docker` (`/var/tmp/shim`, fuera del repo) que traduce a psql local, declarado como tal.

## Riesgos residuales
- OP con `ADMIN_PLATAFORMA` en TEST es privilegio alto: la clave y el TOTP deben vivir fuera del repo; `--retirar` lo da de baja.
- La baja deja a `SINT-E2E-0` como `SUSPENDIDO` (sin cambios).

## Decisiones y ambigüedades
- Supuesto: OP no lleva SMS porque R-SEG-10 lo prohíbe a un rol GLOBAL; lleva un TOTP marcador por el gate de seguridad (confirmar con quien opera TEST si quiere otro esquema de segundo factor).
- No hay cuatro ojos sobre `asignacion_rol` en el esquema; se cumple `ck_asignacion_no_autoasignada` con el otorgante sintético.
