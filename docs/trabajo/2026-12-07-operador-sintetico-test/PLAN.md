# Plan — Operador de plataforma SINTETICO en TEST (SINT-E2E-OP)

- Fecha: 2026-12-07 · Repos afectados: PasanakuBackend (infra/seeders/dev, sql/61_dev generado, despliegue/ensayos, despliegue/TEST.md) · Predecesor: H3.S4.M8 de `docs/trabajo/2026-12-02-kong-capturas-microservicios/PLAN.md`
- Resultado observable: TEST puede tener una cuenta sintetica `SINT-E2E-OP` con rol `ADMIN_PLATAFORMA` (credencial solo si se pasa `CUENTA_OP_CLAVE`, TOTP real por `arrancar_totp_test.sh`) para Newman autenticado, sin tocar la cuenta del operador humano.
- Kill-test: aplicar el seeder a un Postgres con el esquema real y que `SINT-E2E-OP` no tenga la asignacion `ADMIN_PLATAFORMA` vigente, o que la segunda corrida no diga `cambios: 0`.

## Hechos (con ruta)
- Semilla: `infra/seeders/dev/17-usuarios-e2e-sinteticos.json` (A=…01, B=…02, otorgante SINT-E2E-0=…00; asignaciones `…a1..a3`; factor SMS `…b1,b2`).
- SQL embebido en `despliegue/ensayos/sembrar_test.sh` entre marcas `SQL-GENERADO`; lo escribe `scripts/generar_semillas.py` (SIEMBRAS_DE_TEST) junto con `sql/61_dev/17-…sql`.
- R-SEG-10 (`sql/40_reglas/restricciones.sql` ~2245-2312): quien tiene un rol de ambito GLOBAL (ADMIN_PLATAFORMA lo es) NO puede tener factor SMS/WHATSAPP (`tg_factor_operador_valido`) y no abre sesion sin TOTP confirmado (`tg_sesion_operador_mfa`). => OP se siembra SIN factor SMS; el TOTP lo pone `arrancar_totp_test.sh`.
- R-SEG-07: `ck_asignacion_no_autoasignada` (otorgante distinto): firma SINT-E2E-0. Precedente de ADMIN_PLATAFORMA: `sql/61_dev/15-usuarios-dev.sql`.
- CI: `.github/workflows/ci.yml` pasos 8-10 aplican `sql/aplicar.sql`, semillas y `sql/61_dev/sembrar_dev.sql` dos veces.

## Alcance
- IN: seed 17 (+usuario OP, +asignacion ADMIN_PLATAFORMA), regeneracion, `sembrar_test.sh`, `arrancar_totp_test.sh`, `despliegue/TEST.md`.
- OUT: base de TEST, cuenta del operador humano, triggers/reglas, secretos.
- Ambigüedades: ninguna bloqueante. Supuesto: el segundo factor de OP es solo TOTP (R-SEG-10). El gate `scripts/verificar_seguridad.py` exige un TOTP en el seed de todo operador de dev (fallo de CI en el primer push): se siembra un TOTP MARCADOR que no autentica y `arrancar_totp_test.sh` lo reemplaza.

## H1 — SINT-E2E-OP existe en la semilla y en el guion
**CA:** Dado un Postgres con el esquema real, cuando se aplica el seeder dos veces, entonces `SINT-E2E-OP` existe con `ADMIN_PLATAFORMA` otorgado por `SINT-E2E-0` y la segunda corrida no cambia nada.
**DoD:** salidas en `evidencia/`. **Estado:** TODO

### H1.S1 — Semilla
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Agregar usuario OP y asignacion ADMIN_PLATAFORMA (sin factor SMS) al JSON 17 | forma identica a A/B, ids estables, sintetico | `python3 scripts/generar_semillas.py` exit 0 | HECHO |
| H1.S1.M2 | Regenerar SQL embebido | diff solo en 17 y sembrar_test.sh | `git diff --stat` | HECHO |

### H1.S2 — Guiones
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `sembrar_test.sh`: OP en CODIGOS/LISTA_SQL, credencial opcional (`CUENTA_OP_CLAVE`>=16), conteos, --estado, --retirar, sonda | sin CUENTA_OP_CLAVE todo igual que hoy para A y B | `bash -n` + ejecucion contra Postgres efimero | HECHO |
| H1.S2.M2 | `arrancar_totp_test.sh`: lista por omision con OP | A, B y OP | `bash -n` | HECHO |
| H1.S2.M3 | `despliegue/TEST.md` | seccion documenta OP, R-SEG-10, uso | `grep SINT-E2E-OP despliegue/TEST.md` | HECHO |

## H2 — Evidencia
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Esquema real en Postgres efimero + semilla 17 via sembrar_dev dos veces | segunda corrida sin cambios | conteos antes/despues iguales | HECHO |
| H2.S1.M2 | SQL embebido del guion aplicado dos veces | `cambios: 0` equivalente | conteos iguales | HECHO |
| H2.S1.M3 | Negativos R-SEG-10 intactos (SMS a OP rechazado) | el trigger sigue rechazando | salida del error | HECHO |
| H2.S1.M4 | Gates de CI aplicables (generador sin diff, aplicar.sql, verificaciones, humo) | verdes | salidas | HECHO |
| H2.S1.M5 | Deriva (97.2) | sin deriva | salida | HECHO |
