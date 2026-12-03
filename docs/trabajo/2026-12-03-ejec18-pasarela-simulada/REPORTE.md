# Reporte — EJEC-18 · Botones de pasarela simulada (recibir y cargar pagos) solo en TEST/dev

> **AVANCE: 17 / 17 — 100 %.** Regresión final de aportes en verde (466/466), `ci_pasos.sh` 15/15, `yarn lint` OK, `merge-tree` limpio.

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec18-pasarela-simulada` (desde `origin/claude/nice-mayer-29szbv` `0709782d3`)
- Relevo: EJEC-18 (cortada por límite de uso) → EJEC-18b retomó desde `a408133f5`; el código venía commiteado como WIP y el PLAN/REPORTE no se habían actualizado: EJEC-18b los puso al día contra la evidencia en disco y corrió los gates de cierre.
- Peldaño de evidencia: backend aportes `TESTED` (dirigidos contra PostgreSQL real + doble de pasarela + doble de grupos); app móvil y backoffice `TESTED` + prueba visual 3 viewports × 2 temas inspeccionada, contra HTTP simulado del contrato (declarado). Trabajo: `TESTED` (no `VERIFIED`: ningún front habló con aportes corriendo y no se siguió un pago simulado por Kafka hasta nucleo-financiero).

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

## A medias
ninguna

## Pendiente
ninguna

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
- H4.S1.M1: el webhook simulado CONCILIA un pago que ya se pagó con saldo (A2); la prueba del mayor ejercita el consumo del aporte en nucleo-financiero, no un asiento propio del aviso (el aviso no mueve plata). No se levantó el stack completo con Kafka para seguir un pago simulado de punta a punta.
- Los front (app y backoffice) se probaron contra HTTP simulado del contrato, no contra aportes corriendo.
- Todo lo verificado es contra el DOBLE de la pasarela; nada prueba un proveedor real (P-04).
- La pertenencia «pago → persona» se probó contra el doble declarado de `grupos`, no contra `grupos` corriendo.

## Desvíos del plan
- EJEC-18b agregó H1.S1.M6 (404 por HTTP en `production`), H1.S1.M7 y H3.S1.M4 (dos defectos hallados al verificar); total 14 → 17.
- D4/D5 en el PLAN.
Ver PLAN §«Desvíos registrados» (D1 una sola clase implementa `QrApi`; D2 `alcance` explícito; D3 vista en el caso de uso).

## Riesgos residuales
- Backoffice: el pago se muestra por los primeros 8 caracteres del id; dos pagos con el mismo prefijo se verían iguales (con UUID aleatorios es improbable; en la captura sintética los tres comparten prefijo a propósito).
- Backoffice: con 404 (sin pasarela simulada) sigue arriba el rótulo «Entorno de prueba»; el aviso de abajo aclara que no hay simulador. Cosmético.
- `PagosSimuladosRepositorio.FILAS = 500`: un grupo con más de 500 pagos simulados no se lista entero (igual que `maxItems` del contrato).
- El doble guarda las órdenes en memoria: tras reiniciar aportes, los pagos viejos dejan de mostrar el botón (se informa como 404/vacío, no como error).

## Decisiones y ambigüedades
- EJEC-18b: los derivados que `generateOpenApiClients` reescribe localmente en `clientes/dart/*` de OTROS servicios y los ejemplos de Prism de operaciones ajenas NO se commitearon (fuera de alcance; el CI los regenera). Quedaron en `git stash` y en el scratchpad de la sesión.
- A1 (DECISION_REQUIRED, Pablo): pagar desde el backoffice una cuota SIN pago. No se implementa; el lote confirma los pagos con orden simulada abierta. Ver PLAN.
- A2 (Pablo): en P-06 la obligación queda PAGADO por el saldo; el aviso confirma la orden. La app solo dice «confirmado por la pasarela» con aviso PROCESADO leído del servidor.
- A3: la persona puede simular la confirmación de SU pago (BILLETERA_OPERAR + pertenencia), nunca la de otro.
