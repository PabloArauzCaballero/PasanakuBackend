# Plan — CORR-C: marketplace visible y usable en el celular (H3 del plan maestro)

- Fecha: 2026-12-04 · Repos afectados: PasanakuBackend (monorepo: `apps/movil`, `packages/diseno_flutter`, `servicios/publicidad`, bóveda y `sql/`, `seeders/dev`, `despliegue/ensayos`, cliente Dart de publicidad) · Rama: `claude/corr-c-marketplace` desde `origin/dev` · PR #588
- Predecesor: plan maestro `docs/trabajo/2026-12-04-correcciones-pre-build/PLAN.md` (rama `claude/correcciones-pre-build`), hito H3, decisión D1 y ambigüedad A5. Revisión REV-C (FAIL) en `origin/claude/rev-c-marketplace`.
- Resultado observable: (a) quien ocupa un cupo firmado en un grupo vivo ve «Traspasar mi cupo» en la pantalla de su grupo y llega al traspaso (CU-64); (b) desde la barra principal, «Tienda» abre el catálogo real de aliados (`publicidad`), con detalle y la compra apagada con su motivo.
- Kill-test: abrir un grupo donde soy titular de un cupo y no encontrar «Traspasar mi cupo»; o abrir «Tienda» y no ver las ofertas que el servidor tiene a la venta.

## Alcance
- IN: acceso al traspaso en la vista del grupo; entrada «Tienda» en la barra (cambio mínimo en `navegacion/shell.dart` y `navegacion/rutas.dart`); `BarraPestanas` con QR centrado para 5 destinos (REV-C R-C-02); catálogo de aliados: tabla `publicidad.publicacion_comercial`, semilla sintética de demostración, `listarCatalogoDeAliados` / `verPublicacionDeAliado` (publicidad 1.1.0), cliente Dart, pantallas de tienda y detalle; diseño del contrato de compra.
- OUT: `pantallas/identidad/**` (CORR-B); billetera, recarga y cobro (CORR-A); shell de escritorio (CORR-D); **la compra** (decisión de Pablo: build siguiente); el plan maestro.

## Hallazgos (descubrimiento)
- `AccesoAlTraspaso` (`apps/movil/lib/pantallas/pasanaku/acceso_al_traspaso.dart`) existía y tenía test, pero **nadie lo instanciaba**. `94b25c7a9` (2026-10-30) lo reemplazó en la vista del grupo por `AccesoALaSubasta`; `d445f620e` (2026-11-21) retiró la subasta (410) y su acceso sin reponer el del traspaso. Ruta (`rutas_operacion.dart:17`) y contrato `traspasarCupo` (`grupos.yaml:519`, `GruposController.java:189`) vigentes.
- Tienda: `publicidad.yaml` no tenía catálogo para el participante ni precio en `sql/10_tablas/14_publicidad_campanas/`. `planes/21 …` §1.1: `CommercialPublication` reusa `anuncio`/`pieza_creativa` de M14. Ni `publicidad` ni `nucleo-financiero` tienen compra con débito; `nucleo-financiero` sí tiene retención CU-13 (`retenerSaldo`, `cerrarRetencion`, `vencerLasCaducadas`), base del diseño de compra.
- El esquema sale de `docs/entidades/*.puml` + `docs/Restricciones.md` con `scripts/generar_ddl.py`; TEST reaplica `sql/aplicar.sql`; `seeders/dev` no llega a TEST salvo por un guion de `despliegue/ensayos/` (patrón `SIEMBRAS_DE_TEST`).

## Decisiones de Pablo (2026-12-04, vía orquestadora)
- A5/P1: **pago contra entrega** con saldo RETENIDO; se paga al aliado al confirmar la entrega; si no entrega, se libera sola. **Sin comisión** por ahora (parámetro con fuente). Sale de la **billetera personal**, nunca del pozo.
- **Retención de 7 días.** **Devolución después de pagar: la paga el aliado**, descontada de su próxima liquidación.
- **El catálogo entra en TestFlight 4; la compra va en el build siguiente.** Botón de compra deshabilitado con «Muy pronto podrás comprar con tu saldo». Semillas de aliados **sintéticas y declaradas como demostración**.

## Ambigüedades registradas
- A-C1 (RESUELTA por las decisiones de arriba).
- A-C2 (**CONFIRMADA por Pablo, 2026-12-04**): la Tienda **reemplaza a «Movimientos»** en la barra móvil (REV-C R-C-09). Con 5 destinos no hay geometría que deje el QR al centro y todo ≥ 48 px a 320 (3×48 + QR + 3×48 = 344 > 296 px). El extracto sigue a un toque desde Inicio («Movimientos · Ver extracto»). Alternativa para Pablo: 5 destinos sin el QR central (el escáner queda en Grupos → «Unirse a un grupo»).
- A-C3 (confirmar con Pablo): SUSPENDIDO sigue mostrando «Traspasar mi cupo» porque el servidor no mira el estado del grupo para traspasar (REV-C lo dejó «a confirmar»).

## H1 — Mercado de turnos visible desde el grupo
**CA:** Dado un participante con su cupo firmado en un grupo vivo, cuando abre su grupo, entonces ve «Traspasar mi cupo» y llega al traspaso de su cupo; sin cupo propio, con el cupo reservado o con el grupo terminado no lo ve.
**DoD:** test de widget sobre `SeccionDelGrupo` con el contrato de `obtenerDetalleDelGrupo` (doble HTTP); `dart analyze --fatal-infos`.
**Estado:** HECHO (peldaño TESTED; falta TestFlight)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventario del marketplace (app y backend) | lista con rutas y causa | `evidencia/h3-inventario.md` | HECHO |
| H1.S1.M2 | Reponer `AccesoAlTraspaso` en `VistaDelGrupo` + test de visibilidad | se ve con cupo propio; no sin cupo | `flutter test test/pasanaku/traspaso_desde_el_grupo_test.dart …` → `evidencia/h1-traspaso-rojo-verde.txt` | HECHO |

## H2 — Tienda alcanzable desde la navegación principal
**CA:** Dado un participante con sesión, cuando toca «Tienda» en la barra, entonces abre la tienda de aliados como pestaña y puede volver a las otras.
**DoD:** tests de widget de la barra; `dart analyze --fatal-infos`; capturas miradas.
**Estado:** HECHO (peldaño TESTED + capturas miradas en flutter test; falta TestFlight)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Rama `/alianzas/tienda` (enchufe `pantallas/alianzas/rutas.dart`) + destino «Tienda» + ícono | la barra muestra «Tienda» y navega | `flutter test test/widget/tienda_en_la_barra_test.dart test/widget/pestanas_test.dart …` → `evidencia/h4-app-tienda-tests.txt` | HECHO |
| H2.S1.M2 | Pantalla «Próximamente» | — | — | DESCARTADO (reemplazada por el catálogo real, H4.S1.M5, por decisión de Pablo 2026-12-04) |
| H2.S1.M3 | Diseño del contrato de compra con las decisiones de Pablo | asientos, idempotencia, carrera entrega/vencimiento, evento de liberación, reversa | `evidencia/propuesta-contrato-tienda.md` | HECHO |

## H6 — Correcciones de la revisión REV-C (FAIL al #588)
**CA:** los siete hallazgos corregidos o anotados, con evidencia.
**DoD:** tests dirigidos, test geométrico, capturas miradas.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | R-C-01: puerta solo con mi cupo FIRMADO y grupo no terminado | un test por caso | `evidencia/rev-r-c-01-traspaso.txt` (11 verdes) | HECHO |
| H6.S1.M2 | R-C-02: QR centrado con 5 destinos; escala de etiquetas por columna | desvío < 0,5 px en 320/360/412 | `evidencia/rev-r-c-02-barra.txt` (46 verdes + analyze) | HECHO |
| H6.S1.M3 | R-C-03: capturas 320/360/412 × claro/oscuro × 1×/2× + detalle, miradas | 16 PNG mirados | `evidencia/rev-r-c-03-capturas.txt` + `evidencia/capturas/` | HECHO |
| H6.S1.M4 | R-C-04: diseño corregido (carrera, evento, idempotencia) + 7 días y devolución | escrito | `evidencia/propuesta-contrato-tienda.md` | HECHO |
| H6.S1.M5 | R-C-05..07: tutorial con Tienda; texto honesto; aserción del error accionable | corregidos | `evidencia/rev-r-c-01-traspaso.txt`, `evidencia/h4-app-tienda-tests.txt` | HECHO |
| H6.S1.M6 | Coordinación CORR-D: Tienda en `navegacion/escritorio/destinos_de_escritorio.dart` | anotado (el archivo vive en #589, no en `dev`) | sección «Coordinación» del REPORTE | HECHO |

## H7 — Correcciones de la revisión REV-C, pasada 2 (FAIL a `113c263bd`)
**CA:** CI del PR sin rojos propios; barra con el QR centrado y ningún destino por debajo de 48 px; la moneda de la base igual a la del contrato; las Bajas corregidas o anotadas.
**DoD:** los guiones de la bóveda de CI en local; tests dirigidos; `gh pr checks 588`.
**Estado:** HECHO (CI: 16 pass, 2 skipping, 1 fail preexistente en `dev`)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | R-C-08: CU-138 en la bóveda (13 secciones, gherkin ↔ `CU138CatalogoDeAliadosTest`, cita R-PUB-07), `operationId` con `# CU-138`, cifras (367 tablas, 207 restricciones, 117 casos, 342 entidades), catálogo de datos regenerado | verificadores en verde | `evidencia/rev-r-c-08-boveda.txt` + `evidencia/rev-r-c-08-ci.txt` | HECHO |
| H7.S1.M2 | R-C-09: barra de 4 destinos (Inicio · Grupos · [QR] · Tienda · Perfil); `BarraPestanas` vuelve a lo de `dev`; guía de área táctil a 320 | QR centrado y todo ≥ 48 px | `evidencia/rev-r-c-09-barra.txt` (41/41), `evidencia/h4-app-tienda-tests.txt` (77/77), `evidencia/rev-r-c-09-regresion-movimientos.txt` (54/54) | HECHO |
| H7.S1.M3 | R-C-10: `CHECK (moneda = 'BOB')` + esquema `PrecioDelCatalogo` (`enum [BOB]`); test rechaza USD, EUR y minúsculas | la base rechaza | `evidencia/h4-backend-tests.txt` (CU138 5/5) | HECHO |
| H7.S1.M4 | R-C-11: el nombre del aliado se documenta como razón social del socio verificado (contrato, repositorio, ficha) | dice lo que es | revisión | HECHO |
| H7.S1.M5 | R-C-12: «Muy pronto vas a poder comprar con tu saldo» | voseo | `evidencia/h4-app-tienda-tests.txt` | HECHO |
| H7.S1.M6 | R-C-13: plazos de entrega vs retención de 7 días anotado en la propuesta | anotado | `evidencia/propuesta-contrato-tienda.md` §4 | HECHO |

## H8 — Merge con `dev` (condición del PASS de REV-C, pasada 3) y R-C-14
**CA:** el PR deja de estar en conflicto, la barra confirmada por Pablo (Inicio · Grupos · [QR] · Tienda · Perfil) sigue igual y el CI no tiene rojos propios.
**DoD:** `git merge origin/dev` (sin rebase ni force push) resuelto según `p3-resolucion-del-merge.diff`; tests de la app y de publicidad; guiones de la bóveda; `gh pr checks 588`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Resolver el merge: `rutas.dart` (rama Tienda con observers), `seccion_del_grupo.dart` (último de `principal`), `planes/00` (117/342/207/62), semilla del catálogo renumerada a `dev/21` (dev trajo su `dev/20`), Tienda en «Tu plata» del menú de escritorio | sin conflictos, verde | `evidencia/h8-merge-app-tests.txt` (106), `evidencia/h8-merge-escritorio-tests.txt` (20), `evidencia/h8-merge-boveda.txt`, `evidencia/h4-backend-tests.txt` | HECHO |
| H8.S1.M2 | R-C-14: «Ver extracto» a la vista en una cuenta sin movimientos (el flag `conMovimientos` es de la columna de escritorio, no de la lista) | test | `pantalla_de_saldo_test.dart` caso «vacío» (en la tanda de 106) | HECHO |
| H8.S1.M3 | CI del PR sin rojos propios (Release iOS = BR-22, no cuenta) | sin rojos propios | `evidencia/h8-merge-ci.txt` (16 pass, 2 skipping, 1 fail BR-22; MERGEABLE) | HECHO |

## H4 — Catálogo real de aliados (entra en TestFlight 4)
**CA:** Dado un participante con sesión, cuando abre «Tienda», entonces ve las publicaciones vigentes de aliados ACTIVOS con precio en Bs y su detalle, con cargando, vacío, error y sin permiso; la compra está apagada con su motivo.
**DoD:** esquema con deriva en verde; semilla idempotente; tests del servicio con matriz negativa; cliente Dart; tests de widget de los estados; prueba contra TEST.
**Estado:** A MEDIAS (todo verificado salvo la prueba contra TEST, H4.S1.M6)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Ficha + tabla `publicidad.publicacion_comercial` (puml, md, R-PUB-07) | sin deriva | `evidencia/h4-deriva.txt`, `evidencia/h4-esquema-y-semilla.txt` | HECHO |
| H4.S1.M2 | Semilla sintética `seeders/dev/21-catalogo-aliados-demo.json` + guion de TEST | segunda corrida no inserta | `evidencia/h4-esquema-y-semilla.txt` («cambios: 0») | HECHO |
| H4.S1.M3 | `listarCatalogoDeAliados` / `verPublicacionDeAliado` (publicidad 1.1.0) + implementación | 200/400/401/403/404 | `evidencia/h4-backend-tests.txt` | HECHO |
| H4.S1.M4 | Cliente Dart de publicidad (versionado como los demás) | compila | `evidencia/gates-dart.txt` | HECHO |
| H4.S1.M5 | Tienda y detalle en la app con sus estados | estados probados | `evidencia/h4-app-tienda-tests.txt` (76 verdes) | HECHO |
| H4.S1.M6 | Prueba contra TEST: desplegar, correr `despliegue/ensayos/catalogo_aliados_test.sh`, ver la pestaña | 5 ofertas en TEST | salida del guion + captura del teléfono | HECHO — guion corrido en TEST (5 ofertas, «cambios: 0» en la segunda) y pestaña «Tienda» vista con sesión real (cuenta sintética SINT-E2E-A, app web de TEST, 390×844): catálogo y categorías desde TEST (`evidencia/h4-catalogo-en-test.txt`; captura inspeccionada, no versionada por `.gitignore:97`) |

## H5 — Compra con retención (build siguiente)
**CA:** Dado un participante con saldo, cuando compra una publicación, entonces su saldo queda retenido 7 días; si el aliado confirma la entrega se le paga, y si no, la retención se libera sola.
**DoD:** evidencia completa de las reglas 91.6 y 98.8 (`evidencia/propuesta-contrato-tienda.md` §3).
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `comprarAAliado` (retención CU-13 `COMPRA_A_ALIADO`, 7 días) | doble envío → mismo `compraId` | test de idempotencia con base real | HECHO — ejecutada en el plan sucesor `docs/trabajo/2026-12-04-corr-c-h5-compra/` (misma fila, HECHO con su evidencia); PR #604 mergeado en dev el 2026-12-05 |
| H5.S1.M2 | `pagarAlAliado` solo servicio (núcleo 1.9.0), comisión desde `tarifas` (hoy 0) | un asiento cuadrado | test de asientos + cuadre desde el mayor | HECHO — ejecutada en el plan sucesor `docs/trabajo/2026-12-04-corr-c-h5-compra/` (misma fila, HECHO con su evidencia); PR #604 mergeado en dev el 2026-12-05 |
| H5.S1.M3 | Confirmación de entrega (BOLA) con marca `ejecucion_pendiente` + evento `retencion_liberada` | carrera resuelta, stock devuelto una vez | test de concurrencia + reloj + evento repetido | HECHO — ejecutada en el plan sucesor `docs/trabajo/2026-12-04-corr-c-h5-compra/` (misma fila, HECHO con su evidencia); PR #604 mergeado en dev el 2026-12-05 |
| H5.S1.M4 | Botón «Comprar con mi saldo» con hoja de confirmación | doble envío bloqueado | test de widget | HECHO — ejecutada en el plan sucesor `docs/trabajo/2026-12-04-corr-c-h5-compra/` (misma fila, HECHO con su evidencia); PR #604 mergeado en dev el 2026-12-05 |

## H3 — Gates y entrega
**CA:** el cambio pasa los gates y queda en el PR #588 sin mergear.
**DoD:** salidas en `evidencia/`; `gh pr view 588`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Gates estáticos | sin hallazgos | `evidencia/gates-dart.txt`, `evidencia/h4-backend-tests.txt` (spotless, barrido, arquitectura) | HECHO |
| H3.S1.M2 | PR a `dev` sin merge | abierto | `evidencia/pr.txt` | HECHO |

## Desvíos registrados
- La ruta es `/alianzas/tienda` (enchufe existente), no `/tienda`.
- No hay `flock(1)` en la Mac: envoltorio `fcntl.flock` con plazo (`flock_t.py`) que corta y suelta el candado si se vence. La orquestadora mató una corrida colgada (34 min en `hooks_runner/objective_c`); desde entonces, tandas chicas con plazo.
- `generateJooq` necesita base viva: se levantó una efímera propia (puerto 55433) con `sql/aplicar.sql` y se borró al terminar.
- `PublicidadController` ya tenía 298 líneas (límite del barrido: 300). Para sumar el catálogo se movieron tres armados de respuesta existentes (`socio`, `consumo`, `liquidada`) a `MapeoDePublicidad`, siguiendo el patrón de `MapeoDePublicidad.campana`. Sin cambio de comportamiento: `PublicidadControllerWebTest` en verde.
- `tienda_en_la_barra_test.dart` cambió de aserciones porque cambió el requisito (catálogo real en vez de «Próximamente»); la prueba de que no se puede comprar pasó a `tienda_test.dart`.
- H4 entró en el mismo #588 y no en un PR aparte: el contenido de la pestaña ES el catálogo; partirlo obligaba a publicar una pantalla «Próximamente» descartable.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Choque con CORR-D (#589) en `shell.dart`, `rutas.dart` y `seccion_del_grupo.dart` | conflicto de merge | `AccesoAlTraspaso` en una sola línea; cambios del shell mínimos y declarados |
| La semilla de demo no llega sola a TEST | la Tienda se ve vacía en TestFlight | guion `despliegue/ensayos/catalogo_aliados_test.sh` (idempotente) a correr por ssh tras el despliegue |
| Un golden de Linux dibuja la barra | rojo en CI | ninguno la dibuja con sesión; `pasanaku-flutter-linux` no está en la Mac |
