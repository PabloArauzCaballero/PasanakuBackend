# Reporte — EJEC-18 · Botones de pasarela simulada (recibir y cargar pagos) solo en TEST/dev

> **AVANCE: 24 / 24 — 100 %.** EJEC-18c corrigió R18-01 (Media de REV-18): el backoffice ofrece el simulador SOLO si el servidor lo tiene (TEST); en producción no hay enlace y la ruta directa dice «no encontrada». `yarn lint` 8/8, `test:front` 11/11 (backoffice 1474/1474), visual 30/30, `ci_pasos.sh` 15/15, `merge-tree` limpio.

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec18-pasarela-simulada` (desde `origin/claude/nice-mayer-29szbv` `0709782d3`)
- Relevo: EJEC-18 (cortada por límite de uso) → EJEC-18b retomó desde `a408133f5`; el código venía commiteado como WIP y el PLAN/REPORTE no se habían actualizado: EJEC-18b los puso al día contra la evidencia en disco y corrió los gates de cierre.
- EJEC-18c (2026-12-03): tras REV-18 FAIL (0 Alta · 1 Media · 4 Baja) se agregó H5 (7 microtareas, todas HECHO). Peldaño del área tocada (front del backoffice): `TESTED` + prueba visual inspeccionada, contra HTTP simulado del contrato (declarado); backend sin cambios.
- Peldaño de evidencia (EJEC-18/18b): backend aportes `TESTED` (dirigidos contra PostgreSQL real + doble de pasarela + doble de grupos); app móvil y backoffice `TESTED` + prueba visual 3 viewports × 2 temas inspeccionada, contra HTTP simulado del contrato (declarado). Trabajo: `TESTED` (no `VERIFIED`: ningún front habló con aportes corriendo y no se siguió un pago simulado por Kafka hasta nucleo-financiero).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Contrato: 4 operaciones nuevas «solo local/test» bajo `/qr/simulador/` y sus esquemas; compila | `./gradlew :servicios:aportes:compileJava` | PASS (`evidencia/H1-S1-M2-dirigidos.txt`, la compilación es la primera etapa) |
| H1.S1.M2 | `CU100SimularPagosDePasarela` reusa `CU100EmitirAvisoDePagoSimulado` (firma → CU-100 real); idempotencia por orden; objeto chequeado | `./gradlew :servicios:aportes:integrationTest --tests '*CU100SimularPagosDePasarela*' --tests '*CU100AvisoSimulado*' --tests '*CU100PasarelaSimulada*'` | PASS 17/17 (`evidencia/H1-S1-M2-integracion.txt`) |
| H1.S1.M3 | Rutas HTTP en `PasarelaSimuladaController`: 200 dueño, 404 ajeno sin cuerpo, 401, 403 por rol, 400 cuerpo, 422 `AP-CU100-13` | `./gradlew :servicios:aportes:webTest --tests '*PagosSimuladosWebTest*' --tests '*AvisoSimuladoWebTest*'` | PASS 13/13 (`evidencia/H1-S1-M3-webTest.txt`) |
| H1.S1.M4 | En production/staging/sin perfil/modo real no existe ni el controlador ni el caso de uso nuevo | `./gradlew :servicios:aportes:test --tests '*PasarelaSimuladaPerfil*' --tests '*ArquitecturaTest*'` | PASS 5/5 + 8/8 (`evidencia/H1-S1-M4-perfil.txt`) |
| H1.S1.M5 | Derivados regenerados por generador (postman, catálogo de operaciones, ejemplos) sin divergencia | `bash evidencia/ci_pasos.sh` | PASS (`evidencia/H4-S1-M2-ci-pasos.txt`) |
| H1.S1.M6 | (EJEC-18b) 404 observado por HTTP: con perfil `production` las 5 rutas `/qr/simulador/**` dan 404 aun con todos los permisos; el mismo test con perfil `test` falla (no es vacuo) | `./gradlew :servicios:aportes:webTest --tests '*PasarelaSimuladaEnProduccionWebTest*' --tests '*PagosSimuladosWebTest*' --tests '*AvisoSimuladoWebTest*'` | PASS 14/14 (`evidencia/H1-S1-M6-webTest-produccion.txt`); kill-test ROJO (`H1-S1-M6-killtest-perfil-test.txt`) |
| H1.S1.M7 | (PRODUCT_BUG de EJEC-18 hallado por `testBarrido`) `PagosSimuladosRepositorio.TOPE = 500` → `FILAS` (tope de filas del contrato, patrón `ConsultarGruposDeBackoffice.FILAS`) | `./gradlew :servicios:aportes:testBarrido` | PASS 4/4 (`evidencia/H1-S1-M7-barrido.txt`; antes ROJO en `H4-regresion-aportes.txt`) |
| H3.S1.M3 | Prueba visual del backoffice: con pagos, resultado (Confirmado / «no se duplicó»), vacío y 404, × 360/768/1280 × claro/oscuro; consola sin errores inesperados | `npx playwright test e2e/visual-pagos-simulados.e2e.ts --trace off --retries 0` | PASS 18/18 (`evidencia/H3-S1-M3-visual.txt`, `evidencia/backoffice/` 24 PNG) |
| H3.S1.M4 | (PRODUCT_BUG hallado en la captura) el vacío no explicaba qué hacer: `#vacio` → `#plantillaVacio` con `ap-estado-vacio` + explicación | `yarn --cwd apps/backoffice test:front` | ROJO antes (`H3-S1-M4-spec-rojo.txt`), PASS 1466/1466 después (`H3-S1-M4-spec-verde.txt`); `yarn lint` TODO OK |
| H2.S1.M1 | Caso de uso Dart: 404 → oculto, 200 → datos, aviso → relectura (probado vía widget, D4) | `flutter test test/widget/panel_de_pago_simulado_test.dart test/widget/pantalla_aportar_test.dart` | PASS 9/9 (`evidencia/H2-S1-M2-widget.txt`) |
| H2.S1.M2 | `PanelDePagoSimulado` + enganche en `pantalla_aportar.dart`; `flutter analyze` limpio; verificador de frontend OK | ídem + `flutter analyze` | PASS (`H2-S1-M2-widget.txt`, `H2-analyze.txt`, `H2-verificar-frontend.txt`) |
| H2.S1.M3 | 18 capturas (esperando/confirmado/error × 360/768/1280 × claro/oscuro) | `flutter test test/capturas/pago_simulado_capturas_test.dart` | PASS; inspeccionadas por EJEC-18b (`evidencia/movil/`) |
| H3.S1.M1 | Dominio TS `pagos-simulados.ts` (httpResource + POST con `alcance`) | `yarn --cwd apps/backoffice vitest run …` | PASS 126/126 (`evidencia/H3-S1-M2-spec.txt`) |
| H3.S1.M2 | Pantalla `operacion/pagos-simulados` (ADMIN_PLATAFORMA): correcto, límite/DUPLICADO, vacío, 404, 422, sin permiso, `?grupo=` | ídem + verificador de frontend | PASS 7 casos (`H3-S1-M2-spec.txt`), `H3-lint-backoffice.txt` TODO OK |
| H4.S1.M1 | Mayor: el pago del aporte asienta DEBE usuarios / HABER grupos, cuadra, duplicado no mueve plata, reversa = contra-asiento | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeAportes*'` | PASS 6/6 (`evidencia/H4-S1-M1-mayor.txt`) |
| H4.S1.M2 | Pasos de CI de bóveda y contratos | `bash evidencia/ci_pasos.sh` | PASS 15/15, `FALLOS: ninguno` (`H4-S1-M2-ci-pasos.txt`) |
| H4.S1.M3 | Sin conflictos contra `origin/claude/nice-mayer-29szbv` (`85c3d8e1f`) | `git merge-tree --write-tree HEAD origin/claude/nice-mayer-29szbv` | PASS exit=0 (`H4-S1-M3-merge-tree.txt`) |
| H5.S1.M1 | (EJEC-18c) Spec de la revisora R18-01 invertido: sonda 404/500 ⇒ sin enlace; 200 ⇒ enlace; sin permiso ⇒ ni sonda ni enlace. ROJO contra el código previo | `ng test --include=…/grupos/rev18-enlace-simulador.spec.ts` | ROJO 3 failed \| 1 passed (`H5-S1-M1-spec-rojo.txt`) |
| H5.S1.M2 | El enlace «Cargar pagos simulados» del detalle depende de la sonda `listarPagosSimuladosDelGrupo` (consulta existente; 200 solo en perfil local/test) | ídem | PASS 4/4 (`H5-S1-M2-spec-verde.txt`) |
| H5.S1.M3 | La ruta `/operacion/pagos-simulados` monta solo con permiso + sonda 200; si no, ruta hermana «No encontramos esta página» (sin rótulo de prueba); sin permiso, al tablero sin sondear | `ng test --include=…/pagos-simulados/ruta-del-simulador.spec.ts` | ROJO 3/4 antes (`H5-S1-M3-spec-rojo.txt`); PASS 4/4 después, operacion+grupos 214/214 (`H5-S1-M3-spec-verde.txt`) |
| H5.S1.M4 | Bajas de front: R18-03 DUPLICADO ⇒ «Ya tenía un aviso (no se duplicó): su estado real está en la tabla»; R18-04 el vacío explica el reinicio de aportes | `ng test --include=…/pagos-simulados/**/*.spec.ts` | ROJO 2/7 antes (`H5-S1-M4-spec-rojo.txt`); PASS 11/11 (`H5-S1-M4-spec-verde.txt`) |
| H5.S1.M5 | Lint y unit de los workspaces JS/TS | `yarn turbo run lint` / `test:front --concurrency=1` (sin los 2 workspaces Flutter) | PASS 8/8 TODO OK (`H5-S1-M5-yarn-lint.txt`); 11/11 tareas, backoffice 1474/1474 (`H5-S1-M5-test-front.txt`) |
| H5.S1.M6 | Prueba visual: detalle con y sin simulador, «no encontrada», con pagos, resultado y vacío × 360/768/1280 × claro/oscuro; consola sin errores inesperados | `npx playwright test e2e/visual-pagos-simulados.e2e.ts --trace off` | PASS 30/30, 0 flaky (`H5-S1-M6-visual.txt`); 36 capturas en `evidencia/backoffice/`, miradas (ver PLAN H5.S1.M6) |
| H5.S1.M7 | Pasos de CI de bóveda/contratos y mezcla limpia | `bash evidencia/ci_pasos.sh`; `git merge-tree --write-tree HEAD origin/claude/nice-mayer-29szbv` | PASS 15/15 `FALLOS: ninguno` (`H5-S1-M7-ci-pasos.txt`); exit=0 sin conflictos (`H5-S1-M7-merge-tree.txt`) |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| R18-02 (REV-18, Baja) | TODO — fuera del lote de EJEC-18c (backend `aportes`, CU-100) | capturar la violación de `uq_webhook_idem` en `CU100RecibirWebhookPasarela` y devolver DUPLICADO; dueño: carril de aportes, antes de P-04 |
| R18-03 lado servidor (REV-18, Baja) | TODO — fuera del lote (backend) | no reenviar DESCARTADO en TODOS o devolver el estado real; el front ya no dice «confirmado» (H5.S1.M4) |
| R18-05 (REV-18, Baja) | TODO — fuera del lote (backend) | bitácora de lectura en `listarPagosSimuladosDelGrupo`/`consultarMiPagoSimulado` (regla 90.2.7). Nota: la sonda de H5 es una lectura más de ese endpoint (solo TEST, datos sintéticos) |

## Rutas EXACTAS nuevas (para la sesión de Kong)
Todas en el servicio **aportes**, prefijo de servidor `/api/v1` (`servers: - url: /api/v1` en `aportes.yaml`). Existen SOLO con perfil `local`/`test` y `aportaya.pasarela.modo=simulada`; en cualquier otro entorno el controlador no se registra y responden **404** (probado por bean en `PasarelaSimuladaPerfilTest` y por HTTP en `PasarelaSimuladaEnProduccionWebTest`).

| Método | Ruta | operationId | Permiso | Cliente |
|---|---|---|---|---|
| GET | `/api/v1/qr/simulador/pagos/{pagoId}` | `consultarMiPagoSimulado` | `BILLETERA_VER` + pago propio | app |
| POST | `/api/v1/qr/simulador/pagos/{pagoId}/aviso` | `simularAvisoDeMiPago` | `BILLETERA_OPERAR` + pago propio | app |
| GET | `/api/v1/qr/simulador/grupos/{grupoId}/pagos` | `listarPagosSimuladosDelGrupo` | `ADMIN_PLATAFORMA` | backoffice |
| POST | `/api/v1/qr/simulador/grupos/{grupoId}/avisos-de-pago` | `emitirAvisosSimuladosDelGrupo` | `ADMIN_PLATAFORMA` | backoffice |

Preexistente (no nueva, ya mapeada): `POST /api/v1/qr/simulador/avisos-de-pago` (`PasarelaSimuladaController`, CU-100). Recomendación para Kong: rutear `/api/v1/qr/simulador/` → aportes solo en el entorno TEST; en producción, no exponer el prefijo (defensa en profundidad: el servicio ya responde 404).

## Evidencia
Ver `evidencia/`. Base local: PostgreSQL 16 (contenedor `ejec18-pg` de `mirror.gcr.io/library/postgres:16`, 127.0.0.1:5433, `sql/aplicar.sql` exit 0) para `generateJooq`; Testcontainers con `postgres:16` re-etiquetada desde `mirror.gcr.io`.
- `H4-regresion-aportes.txt` (antes del fix M7): test 97/97, webTest 130/130, integrationTest 235/235, testBarrido 3/4 (ROJO por `TOPE`).
- `H4-regresion-aportes-final.txt` (después de M7, sobre el código final): spotlessCheck OK, test 97/97, webTest 130/130 (incluye `PasarelaSimuladaEnProduccionWebTest`), testBarrido 4/4, integrationTest 235/235, `exit=0`.
- `H4-S1-M2-ci-pasos.txt` y `H4-S1-M3-merge-tree.txt` re-corridos sobre el código final (nice-mayer `85c3d8e1f`).
- `H4-S1-M2-ci-pasos.txt`: 15/15, `FALLOS: ninguno`. `H4-S1-M3-merge-tree.txt`: exit 0.
- Front: `H3-S1-M4-spec-verde.txt` (backoffice 1466/1466), `H3-lint-backoffice.txt` (TODO OK), `H2-S1-M2-widget.txt` + `H2-analyze.txt` (móvil, corrida de EJEC-18; sin cambios en `apps/movil` desde entonces).

## No cubierto
- EJEC-18c: la sonda y la ruta se probaron contra HTTP simulado (vitest + Playwright con `page.route`), no contra el gateway/Kong de TEST ni de producción reales: no se observó que el gateway de prod devuelva 404 (y no, p. ej., 401/502) para `/qr/simulador/**`. El diseño es fail-closed: cualquier respuesta ≠ 200 oculta el enlace y la ruta.
- EJEC-18c: `yarn lint`/`test:front` de los workspaces Flutter (`@aportaya/movil`, `@aportaya/diseno-flutter`) no se corrieron (sin SDK Flutter en esta nube); `apps/movil` y `packages/diseno_flutter` no se tocaron.
- EJEC-18c: no se corrió la regresión de aportes porque el backend no cambió (diff de EJEC-18c solo en `apps/backoffice` y `docs/`).
- H4.S1.M1: el webhook simulado CONCILIA un pago que ya se pagó con saldo (A2); la prueba del mayor ejercita el consumo del aporte en nucleo-financiero, no un asiento propio del aviso (el aviso no mueve plata). No se levantó el stack completo con Kafka para seguir un pago simulado de punta a punta.
- Los front (app y backoffice) se probaron contra HTTP simulado del contrato, no contra aportes corriendo.
- Todo lo verificado es contra el DOBLE de la pasarela; nada prueba un proveedor real (P-04).
- La pertenencia «pago → persona» se probó contra el doble declarado de `grupos`, no contra `grupos` corriendo.

## Desvíos del plan
- EJEC-18c: `plan_status.py` leía la frase «TODO OK» (salida del lint) dentro de la celda de estado como estado `TODO` (también en las filas H3.S1.M2 y H3.S1.M4 de EJEC-18b, que el script contaba 15/17). Se reescribió esa frase como «lint sin errores» en el PLAN: `python3 .claude/hooks/plan_status.py --path …/PLAN.md` → `TOTAL: 24/24 microtareas HECHO (100.0%)`.
- EJEC-18c: el spec de la ruta vive en `pagos-simulados/ruta-del-simulador.spec.ts` (no en `operacion.routes.spec.ts`, que prueba guardas sueltas sin navegación). La captura `no-disponible.*` de EJEC-18 se reemplazó por `no-encontrada.*` porque el requisito cambió (R18-01). En `e2e/visual-pagos-simulados.e2e.ts` el texto esperado de DUPLICADO se actualizó al nuevo texto (mismo requisito: «no se duplicó»).
- EJEC-18c: el checkout principal tenía `gradlew.bat` con fin de línea cambiado (artefacto del clon); se trabajó en un worktree aparte (`../ej18c`) sin tocarlo (quedó un `git stash` con ese cambio en el clon principal).
- EJEC-18b agregó H1.S1.M6 (404 por HTTP en `production`), H1.S1.M7 y H3.S1.M4 (dos defectos hallados al verificar); total 14 → 17.
- D4/D5 en el PLAN.
Ver PLAN §«Desvíos registrados» (D1 una sola clase implementa `QrApi`; D2 `alcance` explícito; D3 vista en el caso de uso).

## Riesgos residuales
- Backoffice: el pago se muestra por los primeros 8 caracteres del id; dos pagos con el mismo prefijo se verían iguales (con UUID aleatorios es improbable; en la captura sintética los tres comparten prefijo a propósito).
- (Resuelto por EJEC-18c) Backoffice: con 404 la pantalla mostraba el rótulo «Entorno de prueba»: ahora la ruta no monta y dice «no encontrada».
- EJEC-18c: en TEST, si aportes está caído la sonda falla y el enlace/ruta desaparecen («no encontrada») en vez de mostrar un error con reintento: costo aceptado del fail-closed.
- EJEC-18c: la sonda trae la lista de pagos simulados del grupo (hasta 500) solo para decidir el enlace; existe solo en TEST con datos sintéticos.
- EJEC-18c: «no encontrada» es local a esta ruta; el backoffice no tiene una página 404 global (`app.routes.ts` sin `**`, fuera del lote).
- `PagosSimuladosRepositorio.FILAS = 500`: un grupo con más de 500 pagos simulados no se lista entero (igual que `maxItems` del contrato).
- El doble guarda las órdenes en memoria: tras reiniciar aportes, los pagos viejos dejan de mostrar el botón (se informa como 404/vacío, no como error).

## Decisiones y ambigüedades
- EJEC-18c · fuente de verdad de «solo TEST»: el perfil Spring `local`/`test` de aportes (único donde `PasarelaSimuladaController` mapea `/qr/simulador/**`). Se buscó un endpoint/config de entorno o feature flag existente (`entorno|perfilActivo|featureFlag|interruptor` en los 15 OpenAPI; `environment|config.json` en `apps/backoffice`): no hay. Se usa como sonda la consulta EXISTENTE `listarPagosSimuladosDelGrupo` (sin grupo, con el UUID nulo: TEST responde 200 vacío, prod 404). No se creó ninguna bandera paralela ni endpoint nuevo.
- EJEC-18c · supuesto heredado de REV-18: `local` de desarrollo también ve el simulador (mismo perfil que TEST). A confirmar con Pablo.
- EJEC-18b: los derivados que `generateOpenApiClients` reescribe localmente en `clientes/dart/*` de OTROS servicios y los ejemplos de Prism de operaciones ajenas NO se commitearon (fuera de alcance; el CI los regenera). Quedaron en `git stash` y en el scratchpad de la sesión.
- A1 (DECISION_REQUIRED, Pablo): pagar desde el backoffice una cuota SIN pago. No se implementa; el lote confirma los pagos con orden simulada abierta. Ver PLAN.
- A2 (Pablo): en P-06 la obligación queda PAGADO por el saldo; el aviso confirma la orden. La app solo dice «confirmado por la pasarela» con aviso PROCESADO leído del servidor.
- A3: la persona puede simular la confirmación de SU pago (BILLETERA_OPERAR + pertenencia), nunca la de otro.
