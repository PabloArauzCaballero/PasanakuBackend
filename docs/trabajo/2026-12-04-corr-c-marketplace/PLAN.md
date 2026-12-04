# Plan — CORR-C: marketplace visible y usable en el celular (H3 del plan maestro)

- Fecha: 2026-12-04 · Repos afectados: PasanakuBackend (monorepo; solo `apps/movil` y `packages/diseno_flutter`) · Rama: `claude/corr-c-marketplace` desde `origin/dev`
- Predecesor: plan maestro `docs/trabajo/2026-12-04-correcciones-pre-build/PLAN.md` (rama `claude/correcciones-pre-build`), hito H3, decisión D1 y ambigüedad A5.
- Resultado observable: (a) quien ocupa un cupo ve «Traspasar mi cupo» en la pantalla de su grupo y llega al traspaso (CU-64); (b) desde la barra principal hay una entrada «Tienda» que abre la tienda de aliados con un estado honesto.
- Kill-test: abrir un grupo donde soy titular de un cupo y no encontrar «Traspasar mi cupo»; o no encontrar «Tienda» en la barra.

## Alcance
- IN: reponer el acceso al traspaso en la vista del grupo; entrada «Tienda» en la barra (cambio mínimo en `navegacion/shell.dart` y `navegacion/rutas.dart`); pantalla de la tienda; ícono `tienda` en `IconosDeMarca`; tests de widget; propuesta de contrato de la tienda (DECISION_REQUIRED).
- OUT: `pantallas/identidad/**` (CORR-B); billetera, recarga y cobro (CORR-A); shell de escritorio (CORR-D); backend (no se crea contrato ni tabla de catálogo: ver A-C1); el plan maestro.

## Hallazgos (descubrimiento)
- `AccesoAlTraspaso` (`apps/movil/lib/pantallas/pasanaku/acceso_al_traspaso.dart`) existe y tiene test, pero **no se instancia en ningún lado**. Historia: `94b25c7a9` (2026-10-30) lo reemplazó en la vista del grupo por `AccesoALaSubasta`; `d445f620e` (2026-11-21) retiró la subasta (410) y su acceso sin reponer el del traspaso. La ruta `/pasanaku/grupos/:g/cupos/:c/traspaso` (`rutas_operacion.dart:17`) y el contrato `traspasarCupo` (`grupos.yaml:519`, `GruposController.java:189`) siguen vigentes.
- Tienda: `publicidad.yaml` solo tiene operaciones de backoffice (socios, anunciantes, campañas, piezas, liquidación) y del motor de anuncios (entrega, clic, conversión, «interno»). **No hay catálogo de productos con precio para el participante**, ni columna de precio en `sql/10_tablas/14_publicidad_campanas/`. No existe cliente Dart de publicidad en `clientes/dart`. Ni `publicidad` ni `nucleo-financiero` tienen compra o canje con débito de saldo.
- `planes/21 …` §1.1 y §3: `CommercialPublication`, `Voucher*` y `Partnership` son M16, **no modelado**, y su carril «no puede abrir antes de que M14 esté cerrado». La maqueta (`docs/Views/Maqueta-Crecimiento/app/mis-vales.html`, `README.md`) describe **vales de descuento** canjeados en el comercio (el comercio asume el beneficio), no compras pagadas con saldo.
- Docker no responde en la Mac (`docker images` → 500 del daemon): si un golden cambiara no se podría regenerar. Ningún golden dibuja la barra del shell con sesión (`transiciones_golden_test` usa sesión anónima).

## Ambigüedades registradas
- **A-C1 (DECISION_REQUIRED, Pablo):** D1 dice «productos con precio pagados con el saldo digital»; la maqueta dice «vales de descuento canjeados en la tienda física». Son modelos de dinero distintos. Sin esa decisión no se puede nombrar el contrato del catálogo ni el del pago: es una decisión de negocio (regla 65, excepción), no un bloqueo de ejecución. Supuesto tomado: la tienda se muestra con un estado «Próximamente» honesto; propuesta de contrato en el REPORTE.
- **A-C2 (confirmar con Pablo y CORR-D):** la barra pasa de 4 a 5 destinos (3 a la izquierda del QR, 2 a la derecha; `BarraPestanas` admite 3–5). Supuesto: aceptable como cambio mínimo; CORR-D lo integra en el shell de escritorio.

## H1 — Mercado de turnos visible desde el grupo
**CA:** Dado un participante titular de un cupo ocupado, cuando abre su grupo, entonces ve «Traspasar mi cupo» y al tocarlo llega al traspaso de ese cupo; quien no tiene cupo propio no lo ve.
**DoD:** test de widget sobre `SeccionDelGrupo` con el contrato de `obtenerDetalleDelGrupo` (doble HTTP) en verde; `dart analyze --fatal-infos`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventario del marketplace (app y backend) | lista con rutas y causa | `evidencia/h3-inventario.md` | HECHO |
| H1.S1.M2 | Reponer `AccesoAlTraspaso` en `VistaDelGrupo` + test de visibilidad | se ve con cupo propio; no sin cupo | `flutter test test/pasanaku/traspaso_desde_el_grupo_test.dart test/pasanaku/acceso_al_traspaso_test.dart test/pasanaku/detalle_del_grupo_test.dart` en verde | EN CURSO |

## H2 — Tienda de aliados alcanzable desde la navegación principal
**CA:** Dado un participante con sesión, cuando toca «Tienda» en la barra, entonces ve la tienda de aliados con un estado honesto («Próximamente», sin precios ni botón de pago inventados) y puede volver a las otras pestañas.
**DoD:** tests de widget de la barra y de la pantalla en verde; `dart analyze --fatal-infos`; `yarn lint`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Ruta `/alianzas/tienda` (rama propia, enchufe `pantallas/alianzas/rutas.dart`) + destino «Tienda» en la barra + ícono | la barra muestra «Tienda» y navega a `/alianzas/tienda` | `flutter test test/widget/tienda_en_la_barra_test.dart test/widget/pestanas_test.dart test/unidad/enchufe_de_rutas_test.dart test/unidad/destinos_de_enlaces_test.dart` | TODO |
| H2.S1.M2 | Pantalla de la tienda con estado «Próximamente» que orienta | sin precios ni pago; ofrece volver a Grupos; claro y oscuro | `flutter test test/widget/tienda_en_la_barra_test.dart` (casos de pantalla) | TODO |
| H2.S1.M3 | Propuesta de contrato de catálogo y pago (A5 / A-C1) | asiento, idempotencia, reversa y liquidación al aliado escritos | sección en `REPORTE.md` | TODO |

## H3 — Gates y entrega
**CA:** el cambio pasa los gates estáticos y queda en un PR a `dev` sin mergear.
**DoD:** salidas en `evidencia/`; `gh pr view`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Gates estáticos | sin hallazgos | `dart analyze --fatal-infos` + `yarn lint` → `evidencia/gates.txt` | TODO |
| H3.S1.M2 | PR a `dev` sin merge | PR abierto | `gh pr view <n>` | TODO |

## Desvíos registrados
- 2026-12-04: la ruta es `/alianzas/tienda` y no `/tienda`: el dominio `alianzas` ya tenía su enchufe vacío (`pantallas/alianzas/rutas.dart`, importado por `navegacion/rutas.dart`). Se sigue ese patrón; el único cambio al router es pasar `rutasAlianzas` del nivel superior a una rama propia del shell.
- 2026-12-04: no hay `flock(1)` en la Mac; se usa un envoltorio con `fcntl.flock` sobre el mismo `/tmp/pasanaku-flutter.lock` (mismo candado del kernel).
- 2026-12-04: `tokens.dart` no está versionado; se generó en el worktree con `node packages/tokens/scripts/a-dart.mjs` y se copió a `packages/diseno_flutter/lib/tokens/` (ignorado por git).

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Choque con CORR-D en `shell.dart` | conflicto de merge | cambio mínimo y declarado en el PR |
| Un golden dibuja la barra | rojo en CI de Linux, sin docker local | verificado que ninguno la dibuja con sesión |
| Se percibe la tienda como «no hecha» | expectativa de Pablo | DECISION_REQUIRED explícita con propuesta de contrato |
