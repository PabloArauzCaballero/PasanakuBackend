# Reporte — EJEC-18 · Botones de pasarela simulada (recibir y cargar pagos) solo en TEST/dev

> **AVANCE: 14 / 15 — 93,3 %.** Falta H3.S1.M3 (capturas del backoffice).

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec18-pasarela-simulada` (desde `origin/claude/nice-mayer-29szbv` `0709782d3`)
- Relevo: EJEC-18 (cortada por límite de uso) → EJEC-18b retomó desde `a408133f5`; el código venía commiteado como WIP y el PLAN/REPORTE no se habían actualizado: EJEC-18b los puso al día contra la evidencia en disco y corrió los gates de cierre.
- Peldaño de evidencia: backend aportes `TESTED` (dirigidos contra PostgreSQL real + doble de pasarela + doble de grupos); app móvil `TESTED` + prueba visual (capturas inspeccionadas); backoffice `TESTED` sin prueba visual (`VERIFIED_FUNCTIONAL_ONLY` no alcanza: falta H3.S1.M3). Trabajo: `TESTED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Contrato: 4 operaciones nuevas «solo local/test» bajo `/qr/simulador/` y sus esquemas; compila | `./gradlew :servicios:aportes:compileJava` | PASS (`evidencia/H1-S1-M2-dirigidos.txt`, la compilación es la primera etapa) |
| H1.S1.M2 | `CU100SimularPagosDePasarela` reusa `CU100EmitirAvisoDePagoSimulado` (firma → CU-100 real); idempotencia por orden; objeto chequeado | `./gradlew :servicios:aportes:integrationTest --tests '*CU100SimularPagosDePasarela*' --tests '*CU100AvisoSimulado*' --tests '*CU100PasarelaSimulada*'` | PASS 17/17 (`evidencia/H1-S1-M2-integracion.txt`) |
| H1.S1.M3 | Rutas HTTP en `PasarelaSimuladaController`: 200 dueño, 404 ajeno sin cuerpo, 401, 403 por rol, 400 cuerpo, 422 `AP-CU100-13` | `./gradlew :servicios:aportes:webTest --tests '*PagosSimuladosWebTest*' --tests '*AvisoSimuladoWebTest*'` | PASS 13/13 (`evidencia/H1-S1-M3-webTest.txt`) |
| H1.S1.M4 | En production/staging/sin perfil/modo real no existe ni el controlador ni el caso de uso nuevo | `./gradlew :servicios:aportes:test --tests '*PasarelaSimuladaPerfil*' --tests '*ArquitecturaTest*'` | PASS 5/5 + 8/8 (`evidencia/H1-S1-M4-perfil.txt`) |
| H1.S1.M5 | Derivados regenerados por generador (postman, catálogo de operaciones, ejemplos) sin divergencia | `bash evidencia/ci_pasos.sh` | PASS (`evidencia/H4-S1-M2-ci-pasos.txt`) |
| H1.S1.M6 | (EJEC-18b) 404 observado por HTTP: con perfil `production` las 5 rutas `/qr/simulador/**` dan 404 aun con todos los permisos; el mismo test con perfil `test` falla (no es vacuo) | `./gradlew :servicios:aportes:webTest --tests '*PasarelaSimuladaEnProduccionWebTest*' --tests '*PagosSimuladosWebTest*' --tests '*AvisoSimuladoWebTest*'` | PASS 14/14 (`evidencia/H1-S1-M6-webTest-produccion.txt`); kill-test ROJO (`H1-S1-M6-killtest-perfil-test.txt`) |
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
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M3 | TODO | capturas 360/768/1280 claro/oscuro de `/operacion/pagos-simulados` (EJEC-18b en curso) |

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
Ver `evidencia/`. Base local: PostgreSQL 16 (contenedor `ejec18-pg`, 127.0.0.1:5433, `sql/aplicar.sql` exit 0) para `generateJooq`; Testcontainers con `postgres:16` de `mirror.gcr.io`.

## No cubierto
- H4.S1.M1: el webhook simulado CONCILIA un pago que ya se pagó con saldo (A2); la prueba del mayor ejercita el consumo del aporte en nucleo-financiero, no un asiento propio del aviso (el aviso no mueve plata). No se levantó el stack completo con Kafka para seguir un pago simulado de punta a punta.
- Los front (app y backoffice) se probaron contra HTTP simulado del contrato, no contra aportes corriendo.
- Todo lo verificado es contra el DOBLE de la pasarela; nada prueba un proveedor real (P-04).
- La pertenencia «pago → persona» se probó contra el doble declarado de `grupos`, no contra `grupos` corriendo.

## Desvíos del plan
Ver PLAN §«Desvíos registrados» (D1 una sola clase implementa `QrApi`; D2 `alcance` explícito; D3 vista en el caso de uso).

## Riesgos residuales
- El doble guarda las órdenes en memoria: tras reiniciar aportes, los pagos viejos dejan de mostrar el botón (se informa como 404/vacío, no como error).

## Decisiones y ambigüedades
- A1 (DECISION_REQUIRED, Pablo): pagar desde el backoffice una cuota SIN pago. No se implementa; el lote confirma los pagos con orden simulada abierta. Ver PLAN.
- A2 (Pablo): en P-06 la obligación queda PAGADO por el saldo; el aviso confirma la orden. La app solo dice «confirmado por la pasarela» con aviso PROCESADO leído del servidor.
- A3: la persona puede simular la confirmación de SU pago (BILLETERA_OPERAR + pertenencia), nunca la de otro.
