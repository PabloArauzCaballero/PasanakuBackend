> **AVANCE: 5 / 6 — 83,3 %.** (La sexta fila, el cierre con el PR, pasa a HECHO al abrirse el PR; ver `python3 .claude/hooks/plan_status.py --root .`.)

# Reporte — Implementar las decisiones D1, D2, D3, D4 y D8 de Pablo (2026-12-08)

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl3-decisiones-rls-20261208` (base `origin/dev` 34bed583a, `origin/dev` ya fusionado sin rebase)
- Peldaño de evidencia alcanzado: **`TESTED`** en las cinco decisiones: pruebas de integración contra PostgreSQL 16 real (Testcontainers) con el rol real de cada servicio, más pruebas web con MockMvc. **No** `VERIFIED`: ningún servicio se levantó por HTTP ni se probó de punta a punta entre servicios (ver No cubierto).
- Fuente de las decisiones: `docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md` (rama `pablo/plataforma/decisiones-20261208`).

## Completado
| ID | Qué se logró | Cierra la fila de origen | Comando | Resultado |
|---|---|---|---|---|
| H1.S1.M1 | **D4** — declarar PEP por otra persona sin ser privilegiado responde **404 `AP-VAL-05`** (código y texto ya existentes de ruta inexistente); el caso de uso lo rechaza antes de abrir nada (`RecursoAjeno`) | `ejec6-rls-otros-servicios` H6.S4.M4 | `./gradlew :servicios:cumplimiento:integrationTest --tests '*CU03*'` y `:webTest` | PASS: `evidencia/h1-s1-m1-d4-test.txt` (CU03: 31 tests; web: 122, 0 fallos) |
| H1.S1.M2 | **D2** — saldo y movimientos de una cuenta ajena exigen `BILLETERA_VER_TERCEROS` en el token; sin él, `AP-CU13-01` (422, no revela de quién es). El permiso entra como `@PermisoAlternativo` | `campania-cu-principales` H5.S5.M1 (solo el punto B17, ver A medias) | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU13BilleteraAjenaTest'` + `:webTest` | PASS: `evidencia/h1-s1-m2-d2-test.txt` (4 de integración + 157 web, 0 fallos) |
| H1.S1.M3 | **D8** — los GRANT/REVOKE de DELETE de cada servicio salen de `scripts/generar_ddl.py` (`BORRABLES`/`NO_BORRABLES`, ya en dev por EJEC-9); se agrega `scripts/test_generar_permisos.py`, que cruza el generador con `sql/00_base/03_permisos.sql` y con `APPEND_ONLY`; se verificó con un mutante (GRANT a mano) y contra la base real | `ejec6-rls-otros-servicios` H3.M2 | `python3 -I scripts/test_generar_permisos.py` | PASS: `evidencia/h1-s1-m3-d8-test.txt` (real: `OK · 1 BORRABLES, 5 NO_BORRABLES, 63 APPEND_ONLY`; mutante: exit 1 con «GRANT DELETE sobre NO_BORRABLE rol_permiso») |
| H1.S1.M4 | **D3** — `identidad.rol_permiso` gana `vigente_hasta`; quitar un permiso hace `UPDATE` de la vigencia (no `DELETE`); volver a darlo la reabre; `permisosDelRol` y `titularesVigentesDelPermiso` ignoran lo vencido; `rol_permiso` pasa a `NO_BORRABLES` (REVOKE DELETE explícito) | `ejec2-seguridad-rls` H2.S1.M10 | `./gradlew :servicios:identidad:integrationTest --tests '*CU135*'` | PASS: `evidencia/h1-s1-m4-d3-test.txt` (13 tests, 0 fallos; con `svc_identidad` real ya no hay `permission denied`) |
| H1.S1.M5 | **D1** — política RLS `pol_participante_companero` (SELECT, solo `ACTIVO` y solo si la sesión también es `ACTIVA` en ese grupo) con `fn_seg_comparte_grupo` SECURITY DEFINER anti-recursión; `usuarioDelAlias` ya no usa `comoSistema`. Este es el camino de transferencia por alias (`GET /grupos/participantes/alias/{alias}`, que nucleo-financiero llama reenviando el token del titular) | `campania-cu-principales` H6.S4.M1 y H3.S6.M1 | `./gradlew :servicios:grupos:integrationTest --tests '*AliasDeTransferencia*'` + `:webTest` | PASS: `evidencia/h1-s1-m5-d1-test.txt` (11 de integración con `svc_grupos` real) y `evidencia/h1-s1-m5-d1-psql.txt` |

## A medias
### H1.S1.M6 — Cierre (merge, gates, PR)
- Qué anda: `origin/dev` fusionado sin rebase y sin conflictos; regresión de los cuatro módulos tocados en verde (`evidencia/regresion-resumen.txt`): cumplimiento 398 integración / 122 web / 44 unit, nucleo-financiero 646 / 157 / 145, identidad 349 / 204 / 217, grupos 384 / 189 / 145, todos con 0 fallos (cumplimiento tras corregir un test, ver Desvíos); `generar_ddl.py` + `extraer_sql.py` dejan `sql/` sin diferencias; `verificar_boveda`, `verificar_seguridad`, `verificar_narrativas`, catálogo de datos al día (`evidencia/gates-post-merge.txt`, `gates-esquema-d3.txt`).
- Qué no anda: nada en rojo; queda abrir el PR a `dev` y marcar la fila.
- Qué falta exactamente: abrir el PR (un solo PR a `dev`) y pasar la fila a `HECHO` con el número del PR.
- Dónde quedó: rama `claude/impl3-decisiones-rls-20261208`, todo compilado y empujado.

### Filas de origen que NO quedan cerradas por esta rama (honestidad sobre el alcance de cada decisión)
- `campania-cu-principales` H5.S5.M1 pedía además B18 (`SOLICITUD_INGRESO_VER`, permiso que no existe) y B19 (espacio en «EnRevision»). D2 solo decide la billetera ajena: **B18/B19 siguen abiertos**. La ruta del backoffice ya exigía `BILLETERA_VER_TERCEROS` (`apps/backoffice/src/app/rutas/operacion/operacion.routes.ts:51`); lo que faltaba era el endpoint.
- `campania-cu-principales` H3.S6.M1 (CU-12 transferencia por alias): lo que la bloqueaba (la resolución del alias) está cerrado; su otra parte, el 500 del libro por los triggers de UIF (B28), es de otra decisión y no se tocó.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| (ninguna microtarea del plan) | — | — |

## Evidencia
Índice de `evidencia/`:
- `h1-s1-m1-d4-test.txt` · `h1-s1-m2-d2-test.txt` · `h1-s1-m3-d8-test.txt` · `h1-s1-m4-d3-test.txt` · `h1-s1-m5-d1-test.txt` — conteos por clase de test (salida del runner).
- `h1-s1-m4-d3-esquema-existente.txt` — el `sql/` nuevo aplicado sobre una base **existente** (la de `origin/dev`): columna agregada (expandir, regla 97.3.5), `DELETE` de `svc_identidad` pasa de `true` a `false`, segunda aplicación sin error.
- `h1-s1-m5-d1-psql.txt` — A (grupo 1) ve a B y no a C; C ve solo lo suyo; sin sesión, 0 filas, con `svc_grupos` y sin rol de sistema.
- `gates-esquema-d3.txt`, `gates-post-merge.txt` — gates de esquema/seguridad/catálogo.
- `regresion-modulos.txt`, `regresion-resumen.txt`, `regresion-cumplimiento-2.txt` — regresión de los cuatro módulos.

Verificación de deriva (regla 97.2), qué se comparó: (1) fuente → esquema: `generar_ddl.py` y `extraer_sql.py` no cambian `sql/` (`git diff --exit-code -- sql/` vacío); (2) esquema → base: `aplicar.sql` aplicado sobre base virgen y sobre base existente, sin error y con la columna presente; (3) base → ORM: jOOQ se regeneró desde esa base y el módulo `identidad` compila usando `ROL_PERMISO.VIGENTE_HASTA`. No hay herramienta propia de deriva «tabla/columna/nulabilidad» en este repo; esta es la verificación disponible y se declara como tal.

Consultas de verificación (regla 97.7.4): `rol_permiso` quedó con 0 filas en las dos bases descartables (las semillas no se aplicaron ahí), así que huérfanos/duplicados/nulos indebidos no tienen qué contar; la nulabilidad de `vigente_hasta` (NULL = vigente) la fija `sql/15_infra/nulabilidad.sql`. Segunda corrida de seeders: no se tocaron seeds.

### Gate de seguridad (regla 90.6)
1. **Amenaza**: (D1) cualquier sesión resolvía cualquier alias → enumeración de personas y transferencia a un desconocido; (D2) un operador con solo `BILLETERA_VER` leía la billetera de un tercero; (D4) un participante declaraba PEP por otro; (D3) perder rastro de qué permisos tuvo un rol.
2. **Control**: D1 `docs/Restricciones.md` → `sql/40_reglas/restricciones.sql` (`fn_seg_comparte_grupo`, `pol_participante_companero`); D2 `servicios/nucleo-financiero/.../aplicacion/LecturaDeSaldo.java` y `ConsultarMovimientosBilletera.java`, flag desde el token en `BilleteraController.java`; D4 `servicios/cumplimiento/.../aplicacion/CU03DeclararPep.java` y `web/AdhesionController.java`; D3 `RolesPersonalizadosRepositorio.java`, `AccesosRepositorio.java`, `sql/00_base/03_permisos.sql`.
3. **Test negativo**: `AliasDeTransferenciaRepositorioTest` (fuera de grupo, sesión no activa, compañero retirado, escritura ajena), `CU13BilleteraAjenaTest` (operador sin permiso, otro participante), `CU03RecursoAjenoRolRealTest` + `AmbitoDeLaPersonaWebTest` (404 indistinguible), `GruposPostulacionWebTest.aliasMatrizNegativa` y `BilleteraSaldoWebTest.matrizNegativaDelSaldo` (sin token 401, sin permiso 403), `CU135QuitarPermisoRolRealTest.elRolRealNoBorraNada`.
4. **Resultado**: PASS, salidas en `evidencia/`.
5. **Riesgo residual**: ver abajo (RLS expone la fila completa; función SECURITY DEFINER depende del dueño).

## No cubierto
- **Ninguna prueba de punta a punta por HTTP** con los servicios levantados: la transferencia por alias se probó por partes (el repositorio de `grupos` con RLS real; el cliente de `nucleo-financiero` reenvía el token del titular según su código, sin prueba conjunta). La regla 98.8 (prueba de caída del dependido, traza con `correlationId`) no se ejercitó.
- Mutación roja/verde de los tests de D1–D4: se demostró el mutante solo en D8; en D1–D4 los tests se escribieron junto con el cambio y pasaron al primer intento. Que fallen sin el cambio es razonamiento, no observación.
- Backoffice Angular y app móvil: sin cambios y sin prueba visual (no hay cambio de interfaz).
- Con el dueño del esquema no superusuario ni `BYPASSRLS` (producción): no se probó `fn_seg_comparte_grupo` (en las pruebas el dueño es superusuario).
- D1 con `EN_MORA`/`SUSPENDIDO`: esos estados no resuelven alias (solo `ACTIVO`); no se discutió con negocio.

## Desvíos del plan
- D8 estaba descrito como «generar los GRANT en el generador»: en `origin/dev` ya existía (`BORRABLES`/`NO_BORRABLES`, EJEC-9). Se descubrió al empezar; el aporte de esta rama es el test del generador y mover `rol_permiso` a `NO_BORRABLES` (D3).
- Tras el merge, la regresión mostró un test viejo en rojo, `CUCumplimientoRolRealTest.declararPorOtraPersonaSeRechazaConElRolReal`, que fijaba el 500 por `42501` (justamente la brecha R6-04). Era un cambio de requisito por D4, no un debilitamiento: ahora exige `RecursoAjeno` y sigue afirmando que no queda ninguna fila (`evidencia/regresion-cumplimiento-2.txt`: 398/0).
- Se reescribió `AmbitoDeLaPersonaWebTest` (403 → 404 para el PEP ajeno) y `AliasDeTransferenciaRepositorioTest` (el quien resuelve ahora debe ser compañero), por el mismo motivo.
- Se trabajó en un `git worktree` (`/home/user/impl3`) porque el checkout principal tenía `gradlew.bat` modificado por saltos de línea; el stash de ese cambio sigue en el repositorio original.

## Riesgos residuales
- **D1**: una política de fila no limita columnas; el código de `grupos` que lea `grupos.participante` como sesión de un compañero podría ver `reputacion_al_ingresar` y `aportes_en_mora` de los demás ACTIVOS de su grupo. Hoy `usuarioDelAlias` solo pide `usuario_id`. Mitigación futura: una vista de columnas mínimas. `fn_seg_comparte_grupo` es SECURITY DEFINER y, como las demás del archivo, exige que su dueño omita la RLS.
- **D2**: `@PermisoAlternativo({"BILLETERA_VER_TERCEROS"})` abre saldo y movimientos a quien tiene solo ese permiso (p. ej. `OFICIAL_CUMPLIMIENTO`, que no tenía `BILLETERA_VER`). Es lo que D2 pide para que la pantalla funcione; la regla 90.2.7 pide además rastro auditable de esa lectura (**no implementado aquí**; es D9).
- **D3**: volver a dar un permiso reabre la misma fila, así que el intervalo cerrado anterior solo queda en el evento `identidad.rol_editado`, no en la tabla.

## Decisiones y ambigüedades
- D4: se interpretó «404 con códigos existentes» como el cuerpo de ruta inexistente `AP-VAL-05` («Esa ruta no existe.»), sin código `AP-CU03-xx` nuevo. Confirmar con Pablo si prefiere otro texto.
- D2: para la cuenta ajena sin permiso se devuelve `AP-CU13-01` (422 «Esa cuenta no existe»), el código existente de cuenta inexistente, en lugar de 403: no revela la existencia. Confirmar con Pablo si quiere 404/403.
- D2: «pantalla/endpoint» — el backoffice ya exigía el permiso; se movió el **endpoint** hacia la pantalla, no al revés.
- D1: la política exige que ambos estén `ACTIVO`; si el negocio quiere incluir `EN_MORA`, es una línea en `docs/Restricciones.md`.
- No se editó ningún `PLAN.md` de origen; cada fila de esta rama cita la que cierra.
- Procesos: al terminar se apagaron el daemon de Docker y los dos contenedores de apoyo (`pgjooq`, `pgold`) que se habían levantado para esta sesión.
