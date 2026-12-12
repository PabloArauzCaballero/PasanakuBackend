# Plan — L3 · Cuentas de servicio: selector de candidatas + semilla

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend (identidad, backoffice, despliegue/ensayos)
- Rama: `claude/l3-cuentas-de-servicio-20261212` · Base: `dev` · Predecesor: GU-18 / CU-136 (ya en `dev`)
- Resultado observable: en Backoffice → Sistemas → Cuentas de servicio, quien administra accesos registra una cuenta
  **eligiéndola de una lista** de usuarios que portan un rol `SERVICIO_*` y todavía no están registrados (sin pegar un
  UUID), ve el error de ese campo **en ese campo**, y en TEST la lista ya trae las cuentas que crea el guion de
  aprovisionamiento.
- Kill-test: `GET /api/v1/cuentas-servicio/candidatas` responde 404, o el diálogo de registro todavía muestra un campo
  de texto para el UUID, o una segunda corrida del guion cambia `count(*)` de `identidad.cuenta_servicio`.

## Hechos (descubrimiento)

- Controlador: `servicios/identidad/.../web/CuentasServicioController.java` (GET/POST `/cuentas-servicio`, rotación,
  revocación). Caso de uso: `aplicacion/CU136GobernarCuentasDeServicio.java`. Repositorio:
  `infraestructura/CuentasDeServicioRepositorio.java`. Contrato: `openapi/identidad.yaml:1531` (v2.3.0).
- Kong (`despliegue/kong/kong*.yml`, ruta `identidad--cuentas-servicio`) ya enruta `~/api/v1/cuentas-servicio(?:/.*)?`:
  **no hace falta ruta nueva** para `/cuentas-servicio/candidatas`.
- `identidad.cuenta_servicio` tiene `UNIQUE (usuario_id)` (`sql/30_indices/01_identidad_usuarios.sql:114`) → el guion
  puede usar `ON CONFLICT (usuario_id) DO NOTHING`.
- El guion `despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh` crea usuario, credencial, asignación GLOBAL del
  rol `SERVICIO_*` y TOTP; **no** inserta en `cuenta_servicio` → la pantalla queda vacía en TEST.
- Pantalla: `apps/backoffice/src/app/rutas/sistemas/cuentas-de-servicio/pantalla-cuentas-de-servicio.ts:72` pide el UUID
  a mano; `errorDe('rol')` mezcla el error del nombre (AP-CU136-01) y el de la cuenta (05/06) en el mismo campo.
- Componente reusable: `@aportaya/ui/lista-de-opciones` (select nativo con etiqueta, ayuda y error accesibles).
- Las pruebas de identidad usan Testcontainers (`postgres:16`); Docker se levantó en el contenedor de la sesión.

## Alcance

- IN: operación nueva `listarCandidatasACuentaDeServicio` (yaml + controlador + CU-136 + repositorio + pruebas),
  `gobierno-de-roles.ts` (solo lo de cuentas), `rutas/sistemas/cuentas-de-servicio/*`, el guion de aprovisionamiento.
- OUT: `ap-dialogo-de-acto` (lo arregla `wip/claude/stepup-dos-pasos-20261212`), `errores-de-gobierno.ts` (compartido
  con CU-08/CU-135: el mapeo de campos de CU-136 se resuelve dentro de la pantalla; dependencia anotada), Kong, DDL.
- Ambigüedades registradas:
  - A1 · ¿Se ofrecen usuarios SUSPENDIDOS/BLOQUEADOS? Supuesto: **no**, solo `estado = 'ACTIVO'` y sin baja
    (`eliminado_en IS NULL`). Confirmar con Pablo / Seguridad.
  - A2 · Nombre y vencimiento con que el guion registra: `Servicio <servicio>` y `now() + 90 días` (= vigencia máxima
    por omisión `aportaya.cuentas-servicio.vigencia-maxima: P90D`). `creada_por` = la cuenta de aprovisionamiento
    `SVCAPROVISIO`. El guion no emite el evento `identidad.cuenta_servicio_alta` (escribe directo en la base, como ya
    hace con usuario/rol/TOTP). Confirmar con Pablo.
  - A3 · El guion también registra cuentas que ya existían en TEST aunque falte su archivo de secretos (registrar no
    necesita la clave). Supuesto: sí, para que la lista deje de salir vacía en TEST.

## H1 — Registrar una cuenta de servicio eligiéndola de la lista
**CA:** Dado un usuario ACTIVO con un rol `SERVICIO_*` vigente sin cuenta registrada, cuando quien administra abre
«Registrar cuenta», entonces lo ve en el selector, lo elige, y al confirmar con step-up la cuenta aparece en la tabla;
un error de la cuenta elegida aparece bajo el selector y no bajo otro campo.
**DoD:** `./gradlew :servicios:identidad:test` verde · `yarn typecheck` · eslint · `ng test` de lo afectado ·
`verificar_frontend.py backoffice` · Playwright con backend simulado declarado · guion corrido dos veces.
**Estado:** HECHO (contra dobles declarados; la integración real en TEST queda anotada en el REPORTE)

### H1.S1 — Backend: candidatas
**CA:** `GET /cuentas-servicio/candidatas` devuelve `[{usuarioId, codigoPublico, rolCodigo}]` solo de usuarios activos
con `SERVICIO_*` vigente y sin fila en `cuenta_servicio`; 401 sin token, 403 sin permiso.
**DoD:** pruebas de integración contra PostgreSQL real + web test de autorización.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Operación + esquema `CandidataACuentaDeServicio` en `identidad.yaml` (2.4.0, aditivo) | El cliente se genera con `CuentasServicioApi.listarCandidatasACuentaDeServicio` | `./gradlew generateOpenApiClients --no-parallel` exit 0 | HECHO (evidencia/backend-pruebas.txt) |
| H1.S1.M2 | Consulta `candidatas` en el repositorio + `listarCandidatas` en CU-136 | Lista solo ACTIVO + `SERVICIO_*` vigente + sin registrar, sin el propio actor, orden estable, tope 200 | `CU136CandidatasTest` (PG real) verde | HECHO (CU136CandidatasTest 4/4) |
| H1.S1.M3 | Endpoint en `CuentasServicioController` con los permisos del listado | 200 con permiso; 401 sin token; 403 sin permiso | `CuentasServicioWebTest` verde | HECHO (CuentasServicioWebTest 6/6) |

### H1.S2 — Frontend: selector en lugar del UUID
**CA:** El diálogo de registro muestra «Cuenta a registrar» como lista con las candidatas (cargando / vacío que orienta /
error accionable / con datos) y los errores 05/06 bajo ese campo, 01 bajo «Nombre», 03 bajo «Vence el».
**DoD:** specs de vitest + Playwright con capturas en 3 viewports y 2 temas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `candidatasACuentaDeServicio()` y su tipo en `gobierno-de-roles.ts` | Pide `GET {gw}/cuentas-servicio/candidatas` | spec del formulario lo espera con `HttpTestingController` | HECHO (front-ng-test.txt) |
| H1.S2.M2 | `formulario-de-registro.ts` (selector + nombre + vencimiento) con los 4 estados | Sin campo de texto de UUID; vacío orienta al guion | `ng test` del formulario verde | HECHO (registro spec 6/6) |
| H1.S2.M3 | Errores por campo propios de CU-136 (`cuenta`, `nombre`, `vigencia`) | AP-CU136-05/06 → selector; 01 → nombre; 03 → vencimiento | spec de mapeo verde | HECHO (errores-de-registro spec 3/3) |
| H1.S2.M4 | Pantalla usa el formulario; sigue bajo 200 líneas | `pantalla-cuentas-de-servicio.ts` < 200 líneas y spec existente verde | `ng test` + `wc -l` | HECHO (129 líneas; pantalla spec 5/5) |
| H1.S2.M5 | E2E Playwright (backend simulado declarado) + capturas | Elegir candidata → POST con su `usuarioId`; 3 viewports × 2 temas | `npx playwright test` verde + capturas inspeccionadas | HECHO (e2e.txt 20/20; capturas inspeccionadas) |

### H1.S3 — Semilla: el guion registra lo que crea
**CA:** Tras correr el guion en TEST, cada cuenta `SVC*` con su rol vigente tiene fila ACTIVA en `cuenta_servicio`;
una segunda corrida no inserta nada.
**DoD:** ensayo local con Postgres real (esquema del repo) y un contenedor `identidad-*` doble declarado.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | INSERT idempotente en `cuenta_servicio` dentro de la transacción + paso de registro para cuentas existentes | 1ª corrida: N filas; 2ª: «registradas: 0» y mismo `count(*)` | ensayo local pegado en `evidencia/guion.txt` | HECHO (evidencia/guion.txt §1-3) |
| H1.S3.M2 | `--estado` informa `registrada=si/no` | La línea de estado lo muestra | misma corrida | HECHO (evidencia/guion.txt, --estado) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Otro carril sube la versión de `identidad.yaml` | Conflicto trivial en `info.version` | Resolver al integrar |
| `ap-dialogo-de-acto` cambia en otro PR | El registro usa sus entradas actuales | No se modifica; solo se proyecta contenido |
| Ensayo del guion sin VPS real | No prueba Coolify | Doble declarado del contenedor de identidad (regla 65) |
