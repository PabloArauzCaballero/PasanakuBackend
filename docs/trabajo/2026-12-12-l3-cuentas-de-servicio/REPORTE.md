# Reporte — L3 · Cuentas de servicio: selector de candidatas + semilla

> **AVANCE: 10 / 10 — 100,0 %.**

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l3-cuentas-de-servicio-20261212` · PR #944 (a `dev`)
- Peldaño de evidencia alcanzado: backend `TESTED` (PostgreSQL real) · guion `VERIFIED` contra Postgres real + doble
  declarado del contenedor de identidad · frontend `VERIFIED` contra **backend simulado declarado** (Playwright +
  capturas inspeccionadas). Trabajo completo: **`TESTED`/`VERIFIED` contra dobles** — falta la integración real
  front ↔ identidad ↔ Kong en TEST (ver «No cubierto»), por eso no se declara `REGRESSION_VERIFIED` del flujo de punta
  a punta.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Contrato `GET /cuentas-servicio/candidatas` (`listarCandidatasACuentaDeServicio`) + esquema `CandidataACuentaDeServicio`, identidad 2.4.0 aditivo | `./gradlew generateOpenApiClients --no-parallel` | PASS, exit 0 |
| H1.S1.M2 | Consulta de candidatas: ACTIVO, sin baja, rol `SERVICIO_*` no retirado con asignación vigente, sin fila en `cuenta_servicio`, sin el actor; una fila por usuario con el rol que tomaría el registro | `./gradlew :servicios:identidad:integrationTest --tests '*CU136*'` | PASS 4/4 nuevas + 7/7 existentes · `evidencia/backend-pruebas.txt` |
| H1.S1.M3 | Endpoint con los permisos del listado (`ACCESOS_ADMINISTRAR` / `USUARIOS_INTERNOS_LEER`); 401 sin token, 403 otro dominio, respuesta mínima de 3 campos | `./gradlew :servicios:identidad:webTest --tests '*CuentasServicioWebTest'` | PASS 6/6 |
| H1.S2.M1 | `candidatasACuentaDeServicio()` + tipo en `gobierno-de-roles.ts` | `ng test` cuentas-de-servicio | PASS · `evidencia/front-ng-test.txt` |
| H1.S2.M2 | `registro-de-cuenta-de-servicio.ts`: selector `ap-lista-de-opciones` con cargando / vacío que orienta / error accionable / datos; sin campo de UUID | `ng test` | PASS 6/6 |
| H1.S2.M3 | Errores por campo propios: AP-CU136-05/06 → «Cuenta a registrar», 01 → «Nombre», 03 → «Vence el»; ante 05/06 la lista se refresca | `ng test` (`errores-de-registro.spec.ts`) | PASS 3/3 |
| H1.S2.M4 | La pantalla delega el registro (154 → 129 líneas) | `ng test` (pantalla) + `verificar_frontend.py` | PASS 5/5 · «ningún archivo de más de 200 líneas» OK |
| H1.S2.M5 | E2E: elegir candidata → POST con su `usuarioId`; 06 bajo el selector con `aria-invalid` y lo escrito conservado; 3 estados × 3 viewports × 2 temas | `npx playwright test e2e/cuentas-de-servicio-registro.e2e.ts` | PASS 20/20 · `evidencia/e2e.txt` |
| H1.S3.M1 | El guion registra en `cuenta_servicio` (ON CONFLICT (usuario_id) DO NOTHING) lo que crea y lo que ya existía, incluso sin archivo de secretos | ensayo local, `evidencia/guion.txt` | PASS: 1ª corrida `registradas: 4`; 2ª `registradas: 0`, `count(*)` 4 → 4 |
| H1.S3.M2 | `--estado` informa `registrada=si/no` | mismo ensayo | PASS |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| — | ninguna microtarea | Correr el guion nuevo en el VPS de TEST (acción sobre un entorno compartido: la hace Pablo o quien opere TEST, `ssh root@<vps> 'bash -s' < despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh`) |

## Evidencia

Índice de `evidencia/`:

- `backend-pruebas.txt` — webTest + integrationTest dirigidos (nombres de cada caso).
- `regresion-identidad.txt` — `:servicios:identidad:test webTest integrationTest` completos.
- `guion.txt` — §0 guion ORIGINAL reproduce el defecto (`creadas: 3`, `cuenta_servicio=0`); §1-2 guion nuevo, correcto
  + idempotencia; §3 nivel inválido (REVOCADA no se reactiva; asignación revocada no se registra).
- `front-ng-test.txt` — `ng test` de `cuentas-de-servicio/**` (14/14).
- `front-gates.txt` — `yarn typecheck`, eslint sobre lo tocado, `verificar_frontend.py backoffice`.
- `e2e.txt` — Playwright 20/20.

```text
$ ./gradlew :servicios:identidad:test :servicios:identidad:webTest :servicios:identidad:integrationTest --no-parallel --continue
BUILD SUCCESSFUL in 2m 44s
test: clases=33 tests=235 failures=0 errors=0 · webTest: clases=33 tests=220 failures=0 · integrationTest: clases=91 tests=443 failures=0

$ ./gradlew :servicios:identidad:webTest --tests "*CuentasServicioWebTest" :servicios:identidad:integrationTest --tests "*CU136*" --no-parallel
BUILD SUCCESSFUL
<testsuite name="bo.aportaya.identidad.CU136CandidatasTest" tests="4" skipped="0" failures="0" errors="0"
<testsuite name="bo.aportaya.identidad.CU136GobernarCuentasDeServicioTest" tests="7" skipped="0" failures="0" errors="0"
<testsuite name="bo.aportaya.identidad.web.CuentasServicioWebTest" tests="6" skipped="0" failures="0" errors="0"

$ npx ng test --include='src/app/rutas/sistemas/**/*.spec.ts' --exclude='src/**/*.a11y.spec.ts' --watch=false
 Test Files  43 passed (43)
      Tests  250 passed (250)
$ npx ng test --include='src/app/rutas/sistemas/**/*.a11y.spec.ts' --watch=false
 Test Files  12 passed (12)
      Tests  16 passed (16)

$ guion: 2a corrida
[cuentas] creadas: 0 · completadas: 0 · registradas: 0
$ cuenta_servicio tras 2a:
4
```

- Artifact de capturas: ninguno subido. Las 18 capturas quedaron en `.playwright/backoffice/visual/cuentas-registro/`
  (gitignored) del contenedor de la sesión y **se inspeccionaron** (hojas de contacto por estado); se regeneran con el
  mismo comando de `e2e.txt`. No se adjuntaron al PR.

## No cubierto

- **Integración real front ↔ Kong ↔ identidad** con el endpoint nuevo: el E2E usa backend simulado declarado; el
  backend se probó con MockMvc (web) y con PostgreSQL real (caso de uso + repositorio), no detrás de Kong. Kong ya
  enruta `~/api/v1/cuentas-servicio(?:/.*)?` (`despliegue/kong/kong.yml:648`), no se tocó y no se ejercitó.
- **El guion contra el VPS real** (Coolify, contenedor real de identidad): se ensayó con Postgres 16 real con el esquema
  del repo y un contenedor `identidad-doble` (busybox con perfil `local` y llaves sintéticas).
- Estado «error de un campo» del registro en capturas: se verificó funcionalmente (E2E + spec), sin captura.
- Lector de pantalla: no se probó; el selector es un `<select>` nativo con `label for`, `aria-describedby` y
  `aria-invalid` (verificado en el E2E).

## Desvíos del plan

- Pruebas Java: el gate pedido (`:servicios:identidad:test`) **excluye** `CU*Test` y `*WebTest` (van en
  `integrationTest` y `webTest`, `buildSrc/src/main/kotlin/aportaya.base.gradle.kts:123-146`). Se corrieron los tres.
- Para `generateJooq` y el ensayo del guion se levantaron `dockerd` y un Postgres 16 `aportaya-postgres` en
  127.0.0.1:5433 con `sql/aplicar.sql` + `60_semillas/sembrar.sql`.
- ArchUnit (`ArquitecturaTest.laWebNoTieneReglas`) rechazó la primera versión: el controlador usaba un record de
  `infraestructura`. Se movió `Candidata` a `aplicacion` (CU-136) y el repositorio devuelve `FilaDeCandidata`.
- Se agregó un archivo E2E nuevo (`apps/backoffice/e2e/cuentas-de-servicio-registro.e2e.ts`) en vez de tocar
  `visual-roles-y-cuentas-de-servicio.e2e.ts` (de otro lote).

## Riesgos residuales

- `identidad.yaml` pasó a 2.4.0: si otro carril sube la versión en paralelo, hay conflicto trivial en `info.version`.
- El spec del registro reusa `usuarios-internos/paso-de-seguridad.pruebas.ts` (flujo step-up v2 actual). Si
  `wip/claude/stepup-dos-pasos-20261212` cambia ese flujo, este spec y el E2E pueden necesitar ajuste.
- `errores-de-gobierno.ts` (compartido, fuera de mi lote) sigue marcando AP-CU136-01/05/06 con `campo: 'rol'`; el
  formulario lo resuelve por código (`errores-de-registro.ts`). **Dependencia**: si alguien lo corrige allí, mi mapeo
  sigue funcionando (se basa en el código, no en `campo`).
- `ap-dialogo` pone el foco inicial en el primer `input` («Nombre») y no en el `<select>`: con teclado hay que hacer
  Shift+Tab para llegar al selector. Es del diálogo compartido (no se modificó, regla del carril); anotado.
- El guion no emite `identidad.cuenta_servicio_alta`: la auditoría de esas altas queda en `creada_por = SVCAPROVISIO`.

## Seguridad (regla 90.6)

- Amenaza: el listado de candidatas enumera identidades de servicio a quien no corresponde (BFLA) o filtra datos de
  personas. Control: `@Permiso("ACCESOS_ADMINISTRAR") @PermisoAlternativo("USUARIOS_INTERNOS_LEER")` en
  `CuentasServicioController.listarCandidatasACuentaDeServicio`; respuesta mínima (usuarioId, código público sintético,
  rol); solo usuarios con rol `SERVICIO_*` (nunca personas). Test: `matrizDeAutorizacionNegativa` (401 sin token, 403
  `TESORERIA_OPERAR`) y `listaCandidatas` (`$[0].length() == 3`). Resultado: PASS. Riesgo residual: ninguno nuevo; el
  registro sigue exigiendo step-up y `USUARIOS_INTERNOS_GESTIONAR`.
- El guion no imprime secretos (salidas en `evidencia/guion.txt`, sin claves ni semillas; rutas enmascaradas).

## Decisiones y ambigüedades

- A1 — Candidatas solo `ACTIVO` y sin baja (el registro de CU-136 no lo exige). Confirmar con Pablo / Seguridad.
- A2 — El guion registra con nombre `Servicio <servicio>`, vencimiento `now() + 90 días` (= `vigencia-maxima` por
  omisión) y `creada_por = SVCAPROVISIO`, sin evento de outbox. Confirmar con Pablo.
- A3 — El guion también registra cuentas existentes sin archivo de secretos (registrar no necesita la clave). Confirmar
  con Pablo.
- `ap-dialogo-de-acto` no se modificó (decisión del carril).
