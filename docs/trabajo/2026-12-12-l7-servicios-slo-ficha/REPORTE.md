# Reporte — L7 · Servicios y SLO: estado combinado, 17 servicios y ficha del servicio

> **AVANCE: 14 / 15 — 93,3 %.** Actualizado por S1 el 2026-12-25: H4.S1.M5 sigue BLOQUEADA; el CI de #960 no la cierra (no corre E2E reales y no existe spec `.real.ts` de la ficha). Ver [../2026-12-25-s1-ci-filas/REPORTE.md](../2026-12-25-s1-ci-filas/REPORTE.md).
>
> (antes) **AVANCE: 14 / 15 — 93,3 %.** (sale de `python3 .claude/hooks/plan_status.py`; la que falta está BLOQUEADA por entorno)

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l7-servicios-slo-ficha-20261212` · PR #945 (base `dev`)
- Peldaño de evidencia alcanzado, por área:
  - Catálogo generado (script + JSON): `TESTED` (8 pruebas contra el repo real + idempotencia).
  - Backend auditoria: `TESTED` (unit 74/74, webTest 87/87, testBarrido 2/2, spotless verde; la consulta de incidentes,
    ejercitada contra PostgreSQL 16 real con datos sintéticos).
  - Backoffice: `VERIFIED_FUNCTIONAL_ONLY` contra **backend simulado** (specs + a11y + Playwright con `page.route`,
    capturas miradas). La integración front ↔ auditoria real no se ejercitó (H4.S1.M5).
  - Trabajo completo: el más bajo de las áreas → **no es `REGRESSION_VERIFIED`**; no se declara «hecho».

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La sonda pregunta a 17 servicios (se suman kyc, inversiones, conversaciones) | `python3` que compara `aportaya.salud.servicios` con `servicios/*` | PASS — `evidencia/H1.S1.M1-lista.txt` («17 en la lista; 17 existen; faltan: []») |
| H1.S1.M2 | `filasDeSalud` marca `sloIncumplido` con presupuesto < 0 («-0.0» no cuenta) | `yarn ng test --include=…salud-de-servicios.spec.ts` | PASS — `evidencia/H1-H4-ng-test-dirigido.txt` |
| H1.S1.M3 | La lista dice «Operativo · SLO incumplido» (tono aviso), filtro «SLO», cifra «SLO incumplido», CSV con el texto combinado | `yarn ng test --include=…servicios/**` | PASS — idem |
| H2.S1.M1 | `scripts/catalogo_de_servicios.py` genera la ficha de cada servicio desde README, `info` del OpenAPI y ADR-014, con `fuentes` por campo | `python3 -I scripts/test_catalogo_de_servicios.py` | PASS 8/8 — `evidencia/H2.S1.M1-test.txt` |
| H2.S1.M2 | JSON en `servicios/auditoria/src/main/resources/catalogo/catalogo-servicios.json`, idempotente | `--escribir; --verificar` | PASS — «17 servicios (sin cambios)», «al día», exit 0 |
| H3.S1.M1 | Contrato `GET /indicadores/operacion/servicios/{id}` (`obtenerFichaDeServicio`, `FichaDeServicio`, `ContratoDeServicio`) | `./gradlew :servicios:auditoria:check` | PASS (genera y compila) |
| H3.S1.M2 | `CatalogoDeServiciosVigente` lee el JSON al arrancar (sin JSON no arranca) | `ConsultarFichaDeServicioTest.diecisiete` | PASS |
| H3.S1.M3 | Incidentes del servicio: SQL parametrizado, orden determinista, tope por configuración | psql con datos sintéticos + rollback | PASS — `evidencia/H3.S1.M3-consulta-incidentes.txt` (5 de 7, orden desc; id malicioso → 0 filas) |
| H3.S1.M4 | Ficha 200 (con `sloIncumplido`), 200 sin medición (sin veredicto), 404 desconocido, 403 otro tablero sin consultar | `./gradlew :servicios:auditoria:check :servicios:auditoria:testBarrido` | PASS — `FichaDeServicioWebTest` 4/4, `ConsultarFichaDeServicioTest` 5/5 |
| H3.S1.M5 | Punto de extensión de ventanas de despliegue (L6) documentado en `SaludDeServicios` | lectura del diff | SKIP (sin superficie observable) |
| H4.S1.M1 | Puerto y mapeo de la ficha (`dominio/ficha-de-servicio.ts`): «—» en lo ausente, icono por servicio | `yarn ng test` | PASS |
| H4.S1.M2 | Cajón con cargando / datos / error accionable con reintento | `yarn ng test` (`cajon-ficha-de-servicio.spec.ts`, incluye axe) | PASS |
| H4.S1.M3 | El nombre de cada fila es un botón «Ver la ficha de X» | `yarn ng test` + E2E con teclado (Enter abre, Escape cierra y el foco vuelve) | PASS |
| H4.S1.M4 | Capturas lista + ficha, 3 viewports × claro/oscuro, + error | `yarn playwright test e2e/visual-servicios-slo-ficha.e2e.ts --trace off` | PASS 13/13 — **backend simulado** — `evidencia/H4.S1.M4-playwright.txt` |

## A medias

### H4 (hito) — Ficha en el backoffice
- Qué anda: lista, filtro, cifras, cajón y sus estados, contra el contrato simulado (`page.route`) y contra dobles del puerto.
- Qué no anda: nada observado en rojo; lo que falta es **no haberlo ejercitado contra `auditoria` real**.
- Qué falta exactamente: H4.S1.M5 — levantar el stack (auditoria + gateway + PostgreSQL), abrir Sistemas › Servicios
  y la ficha de kyc, y revisar consola y red.
- Dónde quedó: rama `claude/l7-servicios-slo-ficha-20261212`, compila (`yarn typecheck` exit 0), suites verdes.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M5 | BLOQUEADO | El contenedor no tiene daemon de Docker (`docker info` sin servidor). Simulación de los tres niveles declarada en el plan. Lo destraba cualquier máquina con Docker (`docker compose` del stack) — PLATAFORMA/Pablo |
| Excluir ventanas de despliegue de la disponibilidad | fuera de alcance (decisión 4) | Tabla de despliegues de **L6**. Punto de extensión: `RegistroDeDisponibilidad#enLaVentana` (Javadoc en `SaludDeServicios`) |
| Paso de CI que verifique el catálogo al día | dependencia | `.github/workflows/ci.yml` no es de este carril: agregar `python3 -I scripts/test_catalogo_de_servicios.py && python3 -I scripts/catalogo_de_servicios.py --verificar` (junto al paso 6i) |

## Evidencia

Índice de `evidencia/`: `H1.S1.M1-lista.txt`, `H2.S1.M1-test.txt`, `H2.S1.M2-idempotencia.txt`,
`H3-auditoria-test.txt`, `H3-auditoria-webTest.txt`, `H3-auditoria-test-final.txt`, `H3.S1.M3-consulta-incidentes.txt`,
`H1-H4-ng-test-dirigido.txt`, `H4-ng-test-regresion-sistemas.txt`, `H4-a11y.txt`, `H4-typecheck.txt`, `H4-lint.txt`,
`H4-verificar-frontend.txt`, `H4.S1.M4-playwright.txt`, `plan_status.txt`.

```text
$ ./gradlew :servicios:auditoria:spotlessApply :servicios:auditoria:check :servicios:auditoria:testBarrido -x jacocoTestCoverageVerification -x jacocoTestReport --no-parallel
BUILD SUCCESSFUL in 30s
resumen test: tests=74 failures=0 errors=0
resumen webTest: tests=87 failures=0 errors=0
resumen testBarrido: tests=2 failures=0 errors=0
```
(jOOQ se genera introspeccionando una base viva: se levantó PostgreSQL 16 local en :5433 y se aplicó `sql/aplicar.sql`, exit 0, igual que el paso 0 del CI.)

```text
$ yarn ng test --include='src/app/rutas/sistemas/servicios/**/*.spec.ts' --include='src/app/rutas/sistemas/dominio/salud-de-servicios.spec.ts'
 Test Files  5 passed (5)
      Tests  30 passed (30)
$ yarn ng test --include='src/app/rutas/sistemas/**/*.spec.ts'      (regresión de Sistemas)
 Test Files  55 passed (55)
      Tests  270 passed (270)
$ yarn typecheck → exit 0 · yarn ng lint → exit 0 · python3 scripts/verificar_frontend.py backoffice → 0 FALLAS, exit 0
```

```text
$ yarn playwright test e2e/visual-servicios-slo-ficha.e2e.ts --trace off --retries 0
  13 passed (1.3m)
```
- Artifact de capturas: **no versionadas** (regla 95.7.1). Se entregaron como adjuntos en la sesión que hizo el trabajo
  (7 de las 13) y se regeneran con el comando de arriba en `.playwright/backoffice/visual/servicios-slo/`. Revisadas:
  lista escritorio claro/oscuro, lista móvil claro (página completa, filas colapsadas a tarjetas), ficha escritorio
  claro/oscuro, ficha móvil, ficha en error.

## No cubierto

- **Integración real front ↔ auditoria**: el E2E responde ambos endpoints con `page.route` (backend simulado, declarado).
- **La consulta de incidentes bajo RLS** con el rol `svc_auditoria`: se corrió como superusuario en PostgreSQL local.
  `IncidentesDelServicio` usa `Datos.conContexto` igual que `ConsultarIncidentesOperativos`, pero no se ejercitó con el rol.
- **400 por id fuera de patrón** (`^[a-z][a-z0-9-]*$`): declarado en el contrato, sin prueba web dedicada.
- **La sonda contra kyc, inversiones y conversaciones reales**: se verificó la configuración (17/17), no una respuesta de readiness.
- Teclado probado en E2E (Enter, Escape, retorno de foco); **lector de pantalla no** se probó.
- Modo demo (`proveedor-fuentes.demo.ts`): la lista usa la fuente simulada sin veredicto de SLO, y la ficha muestra su
  error («solo disponible conectada al servidor»). No se capturó.

## Desvíos del plan

- El puerto de la ficha vive en `dominio/ficha-de-servicio.ts` y no en `servicios/`: `verificar_frontend.py` prohíbe red fuera de `dominio/`.
- El tope de incidentes salió del código a `aportaya.salud.incidentes-en-ficha: 5`: `testBarrido` prohíbe umbrales literales (invariante 10).
- Se agregó `apps/backoffice/e2e/visual-servicios-slo-ficha.e2e.ts` (archivo nuevo, disjunto de los otros carriles).
- Bug de producto encontrado y corregido durante la verificación: el cajón leía `ficha.value()` con el recurso en error
  (Angular lanza); ahora lee `hasValue()` primero. Lo detectó el spec de error del cajón.
- `auditoria.yaml` no subió `info.version` (la operación es aditiva); otros carriles tocan el mismo archivo y la versión es suya de coordinar.

## Riesgos residuales y deuda

- `sistema_afectado` es texto libre: un incidente cargado con «KYC» o «servicio kyc» no aparece en la ficha (A1).
- Mientras no exista L6, un despliegue cuenta como caída en la disponibilidad y puede volver a dar «SLO incumplido».
- El warning NG8113 de `pantalla-bitacora.ts` que imprime `ng serve` es previo y ajeno a este carril.
- El JSON del catálogo puede quedar viejo si alguien edita un README sin regenerar, hasta que exista el paso de CI (ver Pendiente).

## Decisiones y ambigüedades

| # | Ambigüedad | Supuesto tomado | Confirmar con |
|---|---|---|---|
| A1 | Cómo se relaciona un incidente con un servicio | `sistema_afectado` = id del servicio | Pablo |
| A2 | Módulo de kyc (no está en ADR-014 ni en su README) | queda ausente («—»), no se inventa | Pablo (¿actualizar ADR-014?) |
| A3 | El icono del servicio no tiene fuente en el repo | presentación en el front (`ICONOS`), `servidor` por defecto | Pablo |
| A4 | El stack «Java 21 + Spring Boot 3, jOOQ, Outbox→Kafka» | se deriva de `buildSrc`, `libs.versions.toml` y el `application.yml` de cada servicio | — |
| D1 | «Operativo · SLO incumplido» también para degradado/caído | el sufijo se agrega a cualquier estado con presupuesto negativo; el tono de aviso solo cambia el de Operativo | Pablo |
| D2 | Sin medición | ni cumple ni incumple: la ficha dice «Sin medición todavía» y la API omite `sloIncumplido` | — |

Seguridad (regla 90.6): amenaza → leer la ficha sin permiso o inyectar SQL por el id. Control → `@Permiso("TABLERO_SISTEMAS_VER")`
+ alternativo `AUDITORIA_LEER` en `IndicadoresController#obtenerFichaDeServicio`; id con patrón en el contrato; SQL con
parámetros enlazados (`IncidentesDelServicioRepositorio`). Test → `FichaDeServicioWebTest.otroTablero` (403, sin consultar
nada) y la consulta con id malicioso (0 filas). Riesgo residual → la ficha no expone datos personales; RLS sin ejercitar con el rol.
