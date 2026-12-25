# Plan — L7 · Servicios y SLO: estado combinado, 17 servicios y ficha del servicio

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend · Rama: `claude/l7-servicios-slo-ficha-20261212` · Base: `dev`
- Predecesor: «sistemas/servicios» (2026-10-29, disponibilidad 30 d y presupuesto de error).
- Resultado observable: en Backoffice › Sistemas › Servicios y SLO, una persona de PLATAFORMA ve «Operativo · SLO
  incumplido» cuando el presupuesto de error es negativo (en vez de un «Operativo» al lado de un −500 %), ve los 17
  servicios (incluidos kyc, inversiones y conversaciones), y al pulsar un servicio abre su ficha: icono, lenguaje y
  stack, para qué sirve, esquema, rol de BD, prefijos de ruta, contrato OpenAPI, salud, SLO e incidentes.
- Kill-test: `GET /indicadores/operacion/servicios/kyc` responde 404, o la fila con presupuesto −500 % dice solo
  «Operativo».

## Alcance

- IN (archivos de este carril, únicos que se tocan):
  - `apps/backoffice/src/app/rutas/sistemas/servicios/*` (pantalla, specs, cajón de la ficha nuevo)
  - `apps/backoffice/src/app/rutas/sistemas/dominio/salud-de-servicios.ts` (+ su spec)
  - `servicios/auditoria/.../web/IndicadoresController.java` (solo lo de servicios), `MapeoDeFichaDeServicio.java` (nuevo)
  - `servicios/auditoria/.../aplicacion/SaludDeServicios.java`, `CatalogoDeServiciosVigente.java` y
    `ConsultarFichaDeServicio.java` (nuevos), `infraestructura/IncidentesDelServicio.java` (nuevo) y sus tests
  - `servicios/auditoria/src/main/resources/application.yml` (`aportaya.salud.servicios`)
  - `servicios/auditoria/src/main/resources/openapi/auditoria.yaml` (solo la operación nueva y sus esquemas)
  - `scripts/catalogo_de_servicios.py` + `scripts/test_catalogo_de_servicios.py` (nuevos) y su JSON
    `servicios/auditoria/src/main/resources/catalogo/catalogo-servicios.json`
- OUT (aunque se vea roto o falte):
  - Excluir de la disponibilidad las ventanas de despliegue: depende de la tabla de despliegues de L6. Se deja el
    punto de extensión documentado (decisión del dueño 4).
  - `dominio/puertos.ts`, `dominio/proveedor-fuentes*.ts`, `sistemas.routes.ts`, `textos.ts`: son compartidos de
    Sistemas. La ficha va en un cajón lateral dentro de la pantalla (sin ruta nueva) y su puerto vive en `servicios/`.
  - `.github/workflows/ci.yml`: el paso de CI que verifica el catálogo al día se anota como dependencia (archivo
    compartido); el script trae `--verificar` listo para ese paso.
  - Los 8 `*WebTest` que ya montan `IndicadoresController`: no se tocan. La ficha entra por setter con
    `ObjectProvider` (patrón de `RutasDeLaPuntualidadParaTransparencia`, aportes), y el constructor no cambia.
- Ambigüedades registradas:
  - A1 · `incidente_operativo.sistema_afectado` es texto libre (VARCHAR 60). Supuesto: los incidentes de la ficha son
    los cuyo `sistema_afectado` es igual al id del servicio. Confirmar con Pablo si se normaliza a catálogo.
  - A2 · ADR-014 lista 14 servicios; kyc, inversiones y conversaciones no figuran. Supuesto: su «módulo de la bóveda»
    queda ausente en la ficha («—»), no se inventa. Confirmar con Pablo si ADR-014 se actualiza.
  - A3 · El icono de cada servicio es presentación, no dato del catálogo: se mapea en el front, con un icono genérico
    para un servicio que no tenga uno. Confirmar con Pablo.
  - A4 · El «stack» se deriva de fuentes, no se escribe: Java (toolchain de `buildSrc`), Spring Boot y jOOQ
    (`gradle/libs.versions.toml`), Outbox→Kafka (`aportaya.outbox` + `spring.kafka` del `application.yml` de cada
    servicio). Un servicio sin outbox o sin Kafka no muestra esa pieza.

## H1 — Estado combinado y los 17 servicios

**CA:** Dado un servicio ARRIBA con presupuesto de error negativo, cuando se abre Servicios y SLO, entonces el chip
dice «Operativo · SLO incumplido» con tono de aviso; y la sonda pregunta también a kyc, inversiones y conversaciones.
**DoD:** specs de `salud-de-servicios` y `pantalla-servicios` en verde · `./gradlew :servicios:auditoria:test` verde.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `aportaya.salud.servicios` con kyc, inversiones, conversaciones | la lista tiene 17 nombres y todos existen en `servicios/` | `python3` que compara la lista con `ls servicios` → 17/17 | HECHO (evidencia/H1.S1.M1-*) |
| H1.S1.M2 | `filasDeSalud` marca `sloIncumplido` cuando el presupuesto es < 0 | −500 → true; 0 → false; ausente → false | `ng test` de `salud-de-servicios.spec.ts` verde | HECHO (evidencia/H1-H4-ng-test-dirigido.txt) |
| H1.S1.M3 | La pantalla muestra «Operativo · SLO incumplido» (tono aviso) y lo filtra/busca/exporta | chip con el texto combinado | `ng test` de `pantalla-servicios.spec.ts` verde | HECHO (evidencia/H1-H4-ng-test-dirigido.txt) |

## H2 — Catálogo de servicios generado

**CA:** Dado el repo, cuando se corre el generador, entonces sale un JSON con los 17 servicios y sus datos tomados de
`servicios/*/README.md`, el `info` de cada OpenAPI y ADR-014; correrlo dos veces no cambia nada.
**DoD:** `python3 -I scripts/test_catalogo_de_servicios.py` verde · `--escribir` dos veces + `git diff --exit-code`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Script `catalogo_de_servicios.py` (`--escribir`, `--verificar`) | lee las tres fuentes y no inventa campos | `python3 -I scripts/test_catalogo_de_servicios.py` verde | HECHO (evidencia/H2.S1.M1-*) |
| H2.S1.M2 | JSON generado en recursos de auditoria, idempotente | 17 servicios; 2.ª corrida sin diff | `--escribir; --verificar` → exit 0 | HECHO (evidencia/H2.S1.M2-*) |

## H3 — Ficha del servicio en auditoria

**CA:** Dado un usuario con TABLERO_SISTEMAS_VER, cuando pide `GET /indicadores/operacion/servicios/kyc`, entonces
recibe la ficha con catálogo, salud, SLO e incidentes; un id desconocido da 404; sin permiso, 403.
**DoD:** `./gradlew :servicios:auditoria:test` verde (pegar salida).
**Estado:** HECHO (peldaño TESTED: unit + webTest + SQL contra PostgreSQL real)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Contrato `obtenerFichaDeServicio` + esquema `FichaDeServicio` en auditoria.yaml | el generador de OpenAPI compila | `./gradlew :servicios:auditoria:compileJava` exit 0 | HECHO (evidencia/H3-auditoria-*) |
| H3.S1.M2 | `CatalogoDeServiciosVigente` lee el JSON al arrancar | sin JSON no arranca; con JSON da 17 | test unitario verde | HECHO (evidencia/H3-auditoria-*) |
| H3.S1.M3 | `IncidentesDelServicio` (los 5 más recientes por `sistema_afectado`, SQL parametrizado) | consulta enlazada, no interpolada | compila + test de la ficha con doble | HECHO (evidencia/H3.S1.M3-consulta-incidentes.txt; contra PostgreSQL 16 local, como superusuario: sin RLS) |
| H3.S1.M4 | `ConsultarFichaDeServicio` + controlador por setter + mapeo | 200 / 404 / 403 | `FichaDeServicioWebTest` verde | HECHO (evidencia/H3-auditoria-*) |
| H3.S1.M5 | Punto de extensión para excluir ventanas de despliegue (L6) documentado | Javadoc + REPORTE lo nombran | lectura del diff (SKIP: sin superficie observable) | HECHO — veredicto SKIP: solo documentación (Javadoc de SaludDeServicios) |

## H4 — Ficha en el backoffice

**CA:** Dado el listado, cuando se pulsa el nombre de un servicio, entonces se abre un cajón con la ficha y sus cuatro
estados (cargando, datos, error accionable; el vacío no aplica: un id del listado siempre existe, un 404 es error).
**DoD:** `ng test` de los specs de `servicios/` verde · a11y spec verde · Playwright con capturas de lista y ficha en
claro y oscuro, en 3 viewports, inspeccionadas.
**Estado:** A MEDIAS — anda contra el backend simulado; falta H4.S1.M5 (integración real)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Puerto de la ficha (`servicios/ficha-de-servicio.ts`) con mapeo del contrato | mapea todos los campos, «—» lo ausente | `ng test` de su spec verde | HECHO (evidencia/H1-H4-ng-test-dirigido.txt, H4-a11y.txt) |
| H4.S1.M2 | Cajón `cajon-ficha-de-servicio.ts` con secciones y estados | cargando / datos / error con reintentar | `ng test` de su spec verde | HECHO (evidencia/H1-H4-ng-test-dirigido.txt, H4-a11y.txt) |
| H4.S1.M3 | El nombre de cada fila abre la ficha (botón accesible) | teclado y lector: «Ver ficha de kyc» | `ng test` pantalla + a11y verde | HECHO (evidencia/H1-H4-ng-test-dirigido.txt, H4-a11y.txt) |
| H4.S1.M4 | Capturas Playwright lista + ficha, claro/oscuro, 3 viewports | capturas miradas | corrida Playwright pegada | HECHO contra backend simulado (evidencia/H4.S1.M4-playwright.txt) |
| H4.S1.M5 | (agregada en ejecución) E2E de la ficha contra auditoria REAL en el stack | la ficha de kyc llega del servicio levantado | `yarn playwright test -c playwright.real.config.ts` con el stack | BLOQUEADO — sin daemon de Docker en el contenedor. SIMULACION-65: aceptado|limite|invalido — doble declarado del contrato `obtenerFichaDeServicio` + `consultarSaludDeServicios`: aceptado (ficha kyc con −500 %), limite (sin medición, sin incidentes, presupuesto 0), invalido (404, 500, 403) en specs, webTest y E2E con `page.route`. Lo destraba: correr el stack (docker compose) en una máquina con Docker · S1 2026-12-25: el CI de #960 **no** la cierra: ningún workflow corre `playwright.real.config.ts` (su cabecera dice «No forma parte del CI») y en `apps/backoffice/e2e-real/` no existe una spec `.real.ts` de la ficha; las 13 capturas `servicios-slo/*` del artifact 17058429652 son contra backend simulado declarado. Falta, además del stack: escribir esa spec (lote de `apps/`, no de S1) (`../2026-12-25-s1-ci-filas/evidencia/filas-l5-l8.txt`) |

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Docker en el contenedor: los tests de integración con base no corren | `IncidentesDelServicio` sin prueba contra base real | se declara en No cubierto; la query sigue el patrón del repositorio existente |
| El Prism de e2e responde con ejemplos, no con datos reales | las capturas son contra un doble | se etiquetan como tales (regla 80.3.10) |
| Otra sesión toca `IndicadoresController` | conflicto de merge | solo se agrega un setter y un método al final |

## Desvíos registrados en ejecución
- El puerto de la ficha se movió de `servicios/` a `dominio/ficha-de-servicio.ts`: `verificar_frontend.py` prohíbe HTTP fuera de `dominio/`.
- El límite de incidentes pasó a configuración (`aportaya.salud.incidentes-en-ficha`): `testBarrido` prohíbe umbrales literales (invariante 10).
- Se agregó `apps/backoffice/e2e/visual-servicios-slo-ficha.e2e.ts` (archivo nuevo, fuera de la lista original del carril pero disjunto).
