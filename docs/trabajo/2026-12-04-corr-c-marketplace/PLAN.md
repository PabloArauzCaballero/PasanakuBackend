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

## Decisión de Pablo (2026-12-04, vía orquestadora) — resuelve A5 y A-C1
- Pago contra entrega: al comprar, el saldo queda RETENIDO; se le paga al aliado cuando confirma la entrega; si no entrega, la retención se libera sola.
- Sin comisión por ahora; el cálculo queda preparado como parámetro con fuente (`concepto_tarifa`), nunca un valor inventado.
- Sale de la billetera personal, nunca de la parte del pozo.
- Corte autorizado por la orquestadora: este PR lleva la visibilidad; catálogo real (H4) y compra (H5) en PRs siguientes, sin presentar nada a medias como hecho.

## Ambigüedades registradas
- **A-C1 (RESUELTA 2026-12-04, ver arriba):** D1 dice «productos con precio pagados con el saldo digital»; la maqueta dice «vales de descuento canjeados en la tienda física». Son modelos de dinero distintos. Sin esa decisión no se puede nombrar el contrato del catálogo ni el del pago: es una decisión de negocio (regla 65, excepción), no un bloqueo de ejecución. Supuesto tomado: la tienda se muestra con un estado «Próximamente» honesto; propuesta de contrato en el REPORTE.
- **A-C2 (confirmar con Pablo y CORR-D):** la barra pasa de 4 a 5 destinos (3 a la izquierda del QR, 2 a la derecha; `BarraPestanas` admite 3–5). Supuesto: aceptable como cambio mínimo; CORR-D lo integra en el shell de escritorio.

## H1 — Mercado de turnos visible desde el grupo
**CA:** Dado un participante titular de un cupo ocupado, cuando abre su grupo, entonces ve «Traspasar mi cupo» y al tocarlo llega al traspaso de ese cupo; quien no tiene cupo propio no lo ve.
**DoD:** test de widget sobre `SeccionDelGrupo` con el contrato de `obtenerDetalleDelGrupo` (doble HTTP) en verde; `dart analyze --fatal-infos`.
**Estado:** HECHO (peldaño TESTED; falta prueba en TestFlight)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventario del marketplace (app y backend) | lista con rutas y causa | `evidencia/h3-inventario.md` | HECHO |
| H1.S1.M2 | Reponer `AccesoAlTraspaso` en `VistaDelGrupo` + test de visibilidad | se ve con cupo propio; no sin cupo | `flutter test test/pasanaku/traspaso_desde_el_grupo_test.dart test/pasanaku/acceso_al_traspaso_test.dart test/pasanaku/detalle_del_grupo_test.dart` en verde → `evidencia/h1-traspaso-rojo-verde.txt` (rojo con dev, 34 verdes con el cambio) | HECHO |

## H2 — Tienda de aliados alcanzable desde la navegación principal
**CA:** Dado un participante con sesión, cuando toca «Tienda» en la barra, entonces ve la tienda de aliados con un estado honesto («Próximamente», sin precios ni botón de pago inventados) y puede volver a las otras pestañas.
**DoD:** tests de widget de la barra y de la pantalla en verde; `dart analyze --fatal-infos`; `yarn lint`.
**Estado:** HECHO (peldaño TESTED; la tienda muestra «Próximamente» hasta H4)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Ruta `/alianzas/tienda` (rama propia, enchufe `pantallas/alianzas/rutas.dart`) + destino «Tienda» en la barra + ícono | la barra muestra «Tienda» y navega a `/alianzas/tienda` | `flutter test test/widget/tienda_en_la_barra_test.dart test/widget/pestanas_test.dart test/unidad/enchufe_de_rutas_test.dart test/unidad/destinos_de_enlaces_test.dart` | HECHO (`evidencia/h2-tienda-tests.txt`, 62 verdes) |
| H2.S1.M2 | Pantalla de la tienda con estado «Próximamente» que orienta | sin precios ni pago; ofrece volver a Grupos; claro y oscuro | `flutter test test/widget/tienda_en_la_barra_test.dart` (casos de pantalla) | HECHO (`evidencia/h2-tienda-tests.txt`) |
| H2.S1.M3 | Diseño del contrato de catálogo y compra con la decisión de Pablo | asientos, idempotencia, reversa, liberación y liquidación al aliado escritos, reusando CU-13 | `evidencia/propuesta-contrato-tienda.md` | HECHO (`evidencia/propuesta-contrato-tienda.md`) |

## H4 — Catálogo real de aliados (PR siguiente)
**CA:** Dado un participante con sesión, cuando abre «Tienda», entonces ve las publicaciones vigentes de aliados ACTIVOS (sintéticos y declarados en TEST) con precio en Bs, y su detalle, con cargando, vacío, error y sin permiso.
**DoD:** esquema aplicado con deriva en verde; seeder idempotente (segunda corrida pegada); tests del servicio con matriz negativa; cliente Dart regenerado; tests de widget de los cuatro estados; prueba contra TEST.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Ficha M16 + tabla `publicidad.publicacion_comercial` en la fuente de verdad | deriva en verde | verificación de deriva pegada | TODO |
| H4.S1.M2 | Semilla de aliados sintéticos de TEST, separada de la base | segunda corrida no inserta | salida de las dos corridas | TODO |
| H4.S1.M3 | `listarCatalogoDeAliados` y `verPublicacionDeAliado` en `publicidad.yaml` 1.1.0 + implementación | 200 paginado; 401/403/422 | `./gradlew --no-daemon :servicios:publicidad:test --tests '*Catalogo*'` | TODO |
| H4.S1.M4 | Cliente Dart de publicidad (generación + `generar-clientes.sh`) | compila | `dart analyze --fatal-infos` | TODO |
| H4.S1.M5 | Catálogo y detalle en la app con cuatro estados | estados probados | `flutter test test/alianzas/` | TODO |

## H5 — Compra con retención (PR posterior)
**CA:** Dado un participante con saldo, cuando compra una publicación, entonces su saldo queda retenido; si el aliado confirma la entrega se le paga, y si no, la retención se libera sola.
**DoD:** evidencia completa de las reglas 91.6 y 98.8 (ver `evidencia/propuesta-contrato-tienda.md` §3).
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `comprarAAliado` (retención CU-13 motivo `COMPRA_A_ALIADO`) | doble envío → mismo `compraId` | test de idempotencia con base real | TODO |
| H5.S1.M2 | `pagarAlAliado` solo servicio en núcleo 1.9.0, con comisión desde `tarifas` (hoy 0) | un asiento cuadrado | test de asientos + cuadre desde el mayor | TODO |
| H5.S1.M3 | Confirmación de entrega por el aliado (BOLA) y liberación por vencimiento | carrera resuelta por un solo `UPDATE` | test de concurrencia + reloj | TODO |
| H5.S1.M4 | Botón «Pagar con mi saldo» con hoja de confirmación | doble envío bloqueado | test de widget | TODO |

## H3 — Gates y entrega
**CA:** el cambio pasa los gates estáticos y queda en un PR a `dev` sin mergear.
**DoD:** salidas en `evidencia/`; `gh pr view`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Gates estáticos | sin hallazgos | `dart analyze --fatal-infos` + `yarn lint` → `evidencia/gates.txt` | HECHO (`evidencia/gates-dart.txt`) |
| H3.S1.M2 | PR a `dev` sin merge | PR abierto | `gh pr view <n>` | HECHO (#588 OPEN, `evidencia/pr.txt`) |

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
