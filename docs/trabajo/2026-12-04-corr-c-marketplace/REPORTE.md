> **AVANCE: 30 / 32 — 93,8 %.** H5.S1.M1–M4 cerradas por el plan sucesor `2026-12-04-corr-c-h5-compra/` (PR #604 mergeado); abierta H4.S1.M6 (catálogo ya aplicado en TEST; falta la captura con sesión) y H2.S1.M2 descartada.

# Reporte — CORR-C: marketplace visible y usable en el celular

> **AVANCE: 26 / 32 — 81,2 %.** Pasada 3 de REV-C: PASS. El merge con `dev` (`d3e236d3e`) está resuelto, el PR quedó MERGEABLE y el CI no tiene rojos propios (16 pass · 2 skipping · 1 fail «Release iOS» = BR-22, previo en `dev`; `evidencia/h8-merge-ci.txt`). (1 DESCARTADO aparte: H2.S1.M2 «Próximamente», reemplazada por el catálogo real.) CI del PR: 16 pass · 2 skipping · 1 fail **preexistente en `dev`** («Release iOS», deep link sin sesión; `evidencia/rev-r-c-08-ci.txt`).

- Fecha: 2026-12-04 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/corr-c-marketplace` · PR #588 a `dev` (sin merge)
- Peldaño por área:
  - App · mercado de turnos en el grupo: **TESTED** (rojo con `dev` → verde; filtro por estado con un test por caso).
  - App · barra y Tienda (catálogo y detalle): **TESTED** + 16 capturas reales miradas en `flutter test`. Sin dispositivo ni TestFlight.
  - Backend `publicidad` · catálogo: **TESTED** contra Postgres real (Testcontainers) + matriz de seguridad; esquema y semilla verificados sobre una base desechable. **No** probado contra TEST.
  - Compra con retención: **UNKNOWN**. Solo diseño. No se movió dinero.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Inventario y causa de por qué no se veía el mercado de turnos | `git log -G "AccesoAlTraspaso\(detalle"` y lecturas citadas | PASS · `evidencia/h3-inventario.md` |
| H1.S1.M2 | «Traspasar mi cupo» vuelve a la pantalla del grupo para el titular de un cupo y abre el traspaso de SU cupo; quien no tiene cupo no lo ve | `flutter test test/pasanaku/traspaso_desde_el_grupo_test.dart …` (con `seccion_del_grupo.dart` de `dev` y con el cambio) | rojo con `dev` (0 puertas), verde 34/34 con el cambio · `evidencia/h1-traspaso-rojo-verde.txt` |
| H2.S1.M1 | Pestaña «Tienda» (rama `/alianzas/tienda`); Perfil sigue encendido con Ayuda | `flutter test test/widget/tienda_en_la_barra_test.dart test/widget/pestanas_test.dart …` | PASS · `evidencia/h4-app-tienda-tests.txt` |
| H2.S1.M3 / H6.S1.M4 | Diseño de la compra con las decisiones de Pablo, corregido por REV-C (carrera entrega/vencimiento, evento de liberación, idempotencia en confirmar y cancelar, 7 días, devolución a cargo del aliado) | revisión | `evidencia/propuesta-contrato-tienda.md` |
| H6.S1.M1 | R-C-01: la puerta solo con mi cupo FIRMADO y el grupo no terminado | `flutter test test/pasanaku/traspaso_desde_el_grupo_test.dart test/pasanaku/acceso_al_traspaso_test.dart` | 11/11 · `evidencia/rev-r-c-01-traspaso.txt` |
| H6.S1.M2 | R-C-02: QR en el centro exacto con 4 y 5 destinos; escala de etiquetas por columna | `(diseno_flutter) flutter test test/widget/barra_pestanas_centro_test.dart …` + `dart analyze --fatal-infos` | 46/46 · `evidencia/rev-r-c-02-barra.txt` |
| H6.S1.M3 | R-C-03: 16 capturas (tienda 320/360/412 × claro/oscuro × 1×/2×; detalle 360 × claro/oscuro × 1×/2×) miradas | `flutter test test/capturas/tienda_capturas_test.dart --update-goldens` | 16/16 · `evidencia/capturas/` |
| H6.S1.M5 | R-C-05 tutorial con «Tienda»; R-C-06 texto honesto; R-C-07 aserción del error | tests de arriba | PASS |
| H6.S1.M6 | Coordinación con CORR-D anotada | — | sección «Coordinación» |
| H4.S1.M1 | Tabla `publicidad.publicacion_comercial` desde la bóveda (puml, ficha, R-PUB-07), sin deriva | `python3 scripts/generar_ddl.py && git diff --exit-code -- sql/` | exit 0 · `evidencia/h4-deriva.txt` |
| H4.S1.M2 | Semilla de demostración sintética + guion de TEST, idempotentes | `catalogo_aliados_test.sh` ×2 sobre una base desechable | 2.ª corrida «cambios: 0» · `evidencia/h4-esquema-y-semilla.txt` |
| H4.S1.M3 | `GET /publicidad/catalogo` y `/catalogo/{id}` (1.1.0) con `@Permiso("PARTICIPANTE")` | `./gradlew :servicios:publicidad:webTest :integrationTest … :test :testBarrido :spotlessCheck` | BUILD SUCCESSFUL · `evidencia/h4-backend-tests.txt` |
| H4.S1.M4 | Cliente Dart de publicidad versionado como los demás y en `generar-clientes.sh` | `dart analyze --fatal-infos` | No issues · `evidencia/gates-dart.txt` |
| H4.S1.M5 | Tienda y detalle contra el contrato: cargando, datos, vacío, error, sin permiso, precio inválido, «Ver más» (también con fallo), detalle, 404, compra apagada | `flutter test test/alianzas/tienda_test.dart …` (10 archivos) | 76/76 · `evidencia/h4-app-tienda-tests.txt` |
| H3.S1.M1 | Gates | `dart analyze`, `dart format`, `verificar_frontend.py`, spotless, barrido, arquitectura | PASS · `evidencia/gates-dart.txt` |
| H3.S1.M2 | PR #588 abierto, sin merge | `gh pr view 588` | OPEN · `evidencia/pr.txt` |

### Pasada 2 de REV-C (FAIL a `113c263bd`) → commit `02ab29f3e`
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H7.S1.M2 | R-C-09: barra de 4 destinos (Inicio · Grupos · [QR] · Tienda · Perfil). Con 5 no hay geometría que deje el QR al centro y todo ≥ 48 px a 320 (3×48 + QR + 3×48 = 344 > 296 px). `BarraPestanas` vuelve a lo de `dev`; el extracto, desde Inicio | `(diseno_flutter) flutter test test/widget/barra_pestanas_centro_test.dart …` (QR centrado, cada destino ≥ 48, `androidTapTargetGuideline` e `iOSTapTargetGuideline` a 320) · shell real a 320 en `tienda_en_la_barra_test` | 41/41 · 77/77 · regresión de lo que nombra «Movimientos» 54/54 · `evidencia/rev-r-c-09-*.txt` |
| H7.S1.M3 | R-C-10: `CHECK (moneda = 'BOB')` (R-PUB-07) y `PrecioDelCatalogo` con `enum [BOB]` en el contrato | `CU138CatalogoDeAliadosTest` rechaza USD, EUR y `bob` | 5/5 · `evidencia/h4-backend-tests.txt` |
| H7.S1.M4 | R-C-11: `aliado.nombre` documentado como razón social del socio verificado (la bóveda no modela un nombre comercial) | revisión | contrato, repositorio y ficha |
| H7.S1.M5 | R-C-12: «Muy pronto vas a poder comprar con tu saldo» | `tienda_test.dart` | PASS |
| H7.S1.M6 | R-C-13: plazos de entrega vs retención de 7 días, anotado para decidir antes de H5 | — | `evidencia/propuesta-contrato-tienda.md` §4 |
| H7.S1.M1 | R-C-08: CU-138 en la bóveda (13 secciones, gherkin ↔ `CU138CatalogoDeAliadosTest`, R-PUB-07), `operationId` con `# CU-138`, cifras (367 tablas, 207 restricciones, 117 casos, 342 entidades), notas de entidad del módulo 14 y catálogo de datos | los 12 guiones de los dos jobs de CI, en local | todos exit 0, sin deriva · `evidencia/rev-r-c-08-boveda.txt` · CI: «La bóveda y el esquema no divergen» y «Bóveda, seguridad…» en **pass** (`evidencia/rev-r-c-08-ci.txt`) |

### Merge con `dev` (pasada 3 de REV-C) y R-C-14
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H8.S1.M1 | `git merge origin/dev` (merge, sin rebase ni force push) con 6 conflictos resueltos según `p3-resolucion-del-merge.diff`. `dev` trajo su propia semilla `dev/20` (tipo de cambio), así que la del catálogo pasó a `seeders/dev/21-catalogo-aliados-demo.json` y conviven las dos. Tienda en «Tu plata» del menú de escritorio | tests de la app, de escritorio y de publicidad; 12 guiones de la bóveda + `generar_gateway.py --verificar` | 106/106 · 20/20 · BUILD SUCCESSFUL · todos exit 0 · `evidencia/h8-merge-*.txt` |
| H8.S1.M2 | R-C-14: «Ver extracto» se ve en una cuenta sin movimientos. No había defecto: `conMovimientos` marca la columna de escritorio, no si hay movimientos. Quedó cubierto por test | `pantalla_de_saldo_test.dart` («vacío») | PASS (dentro de las 106) |

A-C2 **confirmada por Pablo** (2026-12-04): barra Inicio · Grupos · [QR] · Tienda · Perfil, sin Movimientos.

## A medias
### H4 (hito) — Catálogo real de aliados
- Qué anda: esquema, semilla, endpoints, cliente y pantallas, todo con tests en verde y la base real en los tests de integración.
- Qué anda además (2026-12-07): el guion corrió en TEST tras el despliegue de 551ffc8: 5 ofertas publicadas, 5 con categoría, 3 socios con descripción; la segunda corrida da «cambios: 0»; la ruta `/api/v1/publicidad/catalogo` responde 401 sin sesión (`evidencia/h4-catalogo-en-test.txt`).
- Qué no anda: la pestaña no se vio con sesión: no hay cuenta sintética de participante en TEST.
- Qué falta exactamente (H4.S1.M6): que Pablo cree la cuenta sintética de participante en TEST; con ella, abrir «Tienda» en TestFlight (o en app.aportaya…sslip.io) y guardar la captura en `evidencia/`.
- Dónde quedó: rama `claude/corr-c-marketplace`, compila, gates en verde.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M6 | A MEDIAS | Cuenta sintética de participante en TEST (Pablo) para la captura de la pestaña |
| H5.S1.M1–M4 | TODO | Build siguiente (decisión de Pablo). Diseño listo en `evidencia/propuesta-contrato-tienda.md` |
| H2.S1.M2 | DESCARTADO | Pantalla «Próximamente» reemplazada por el catálogo real (decisión de Pablo 2026-12-04) |

## Evidencia
```text
$ (con seccion_del_grupo.dart de origin/dev) flutter test test/pasanaku/traspaso_desde_el_grupo_test.dart
Expected: exactly one matching candidate
  Actual: _KeyWidgetFinder:<Found 0 widgets with key [<'traspasar-mi-cupo'>]: []>
00:01 +2 -1: Some tests failed.
$ (con el cambio) flutter test traspaso_desde_el_grupo + acceso_al_traspaso + detalle_del_grupo + detalle_ux_del_grupo
00:05 +34: All tests passed!

$ (REV-C R-C-01) traspaso_desde_el_grupo + acceso_al_traspaso → 00:01 +11: All tests passed!
$ (diseno_flutter) barra_pestanas_centro/… → 00:16 +46: All tests passed! · dart analyze: No issues found!
$ flutter test test/capturas/tienda_capturas_test.dart --update-goldens → 00:09 +16: All tests passed!
$ flutter test (tienda, barra, pestañas, enchufe, destinos, deep link, grupo ×4) → 00:28 +76: All tests passed!
$ ./gradlew :servicios:publicidad:webTest :integrationTest (…) → BUILD SUCCESSFUL in 2m 25s
  CatalogoDeAliadosWebTest 6/6 · SeguridadWebTest 6/6 · CatalogoDeAliadosRepositorioTest 5/5 · CU110ListadoTest 2/2 · ArranqueTest 1/1
$ ./gradlew :servicios:publicidad:test :testBarrido :spotlessCheck → BUILD SUCCESSFUL in 1m 14s
$ psql -f sql/aplicar.sql (base desechable) → exit=0 · 0 lineas ERROR
$ catalogo_aliados_test.sh (1) → socios_demo=3 publicadas_demo=5 · (2) → cambios: 0 (idempotente)
  huerfanas_sin_socio 0 · pieza_de_otro_socio 0 · ids_duplicados 0 · sin_moneda_o_precio 0 · a_la_venta 5
$ python3 scripts/generar_ddl.py && git diff --exit-code -- sql/ → exit 0 (sin deriva)
$ (apps/movil) dart analyze --fatal-infos → No issues found! · dart format → 0 changed · verificar_frontend.py → TODO OK
```
`evidencia/`: `h3-inventario.md`, `h1-traspaso-rojo-verde.txt`, `rev-r-c-01-traspaso.txt`, `rev-r-c-02-barra.txt`, `rev-r-c-03-capturas.txt`, `capturas/` (16 PNG), `rev-tanda-b-navegacion.txt`, `h4-esquema-y-semilla.txt`, `h4-deriva.txt`, `h4-backend-tests.txt`, `h4-app-tienda-tests.txt`, `gates-dart.txt`, `gate-frontend.txt`, `propuesta-contrato-tienda.md`, `pr.txt`. (`h2-tienda-tests.txt` y `rev-correcciones-tests.txt` son de corridas anteriores: la primera es de la pantalla «Próximamente», la segunda quedó vacía cuando la orquestadora cortó una corrida colgada.)

### Gate de seguridad (regla 90.6) — catálogo
| Amenaza | Control | Test | Resultado |
|---|---|---|---|
| Sin sesión lee el catálogo | `@Permiso("PARTICIPANTE")` (`PublicidadController`) + guardia común | `CatalogoDeAliadosWebTest` 401 · `SeguridadWebTest` (recorre toda ruta) | PASS |
| Otro rol entra por la ruta del participante | `@Permiso("PARTICIPANTE")` | 403 con OPERADOR_PUBLICIDAD | PASS |
| Exponer datos del socio (documento, correo, teléfono) | la consulta no los lee (`CatalogoDeAliadosRepositorio`) | el cuerpo no contiene `numeroDocumento`, `email` ni `telefono` | PASS |
| Mostrar lo no moderado o de otro socio | JOIN a pieza APROBADA de un anunciante ACTIVO del mismo socio | `CatalogoDeAliadosRepositorioTest` «invalido…» | PASS |
| Cursor o límite manipulados | `ConstraintViolationException` → 400 AP-VAL-02; límite 1..50 por contrato | 400 con cursor a medias y con límite 51 | PASS |
| Revelar si una oferta existió | 404 igual para inexistente, vencida o retirada | detalle 404 | PASS |
| Precio fuera de contrato dibujado como cifra | `validarPrecio` en el dominio de la app | «inválido: precio fuera del contrato» | PASS |

Riesgo residual: el catálogo no filtra por segmento ni por consentimiento (todavía no hay segmentación); no contiene datos personales.

### Datos y esquema (regla 97.7)
Cambió la fuente de verdad (`14_publicidad_campanas.puml` + `.md`, `Restricciones.md` R-PUB-07). Salida de la aplicación, deriva, verificaciones y segunda corrida: arriba. Los datos de demostración son **sintéticos y declarados** (`"sintetico": true`, `apto_produccion: false`, nombres «de demostración», documentos `DEMO-ALIADO-`, dominios `.invalid`) y viven en `seeders/dev/`, separados de la semilla base.

### Dinero (regla 91)
Este PR **no mueve dinero**: el precio se muestra y la compra está apagada. Las cinco evidencias de la 91.6 se exigen en el PR de compra (H5), y están listadas en el diseño.

## No cubierto
- TestFlight / TEST real: ni el traspaso ni la Tienda se vieron en un teléfono contra TEST.
- Las capturas son de `flutter test` con las fuentes reales, no de un dispositivo. Con letra 2× las etiquetas de la barra crecen poco: el tope lo pone la columna más angosta («Grupos»), la misma lógica UX-M-14 de `dev`.
- Regresión completa de `apps/movil` y `yarn lint` de la raíz: no se corrieron (pedido: tandas chicas; sin `node_modules` en el worktree). Se corrió lo que `yarn lint` ejecuta para movil.
- Los 4 rojos de `test/capturas/movimiento/barra_de_pestanas_test.dart` en `rev-tanda-b-navegacion.txt` son capturas que solo escriben PNG con `--update-goldens` («non-existent file»): ENVIRONMENT, igual en `dev` (REV-C los clasificó igual).
- Goldens de Linux: la imagen `pasanaku-flutter-linux:3.44.8` no está en la Mac; ninguno de los goldens afectados dibuja la barra con sesión.
- Simulado: se agregaron solo los dos ejemplos del catálogo. El generador también creaba 9 ejemplos de otros servicios que faltaban desde antes (deuda ajena, revertida y no incluida).
- «El turno ya cobrado» no viene en el detalle del grupo: la puerta del traspaso no lo puede adelantar; lo dice el servidor al confirmar (AP-CU64-01).
- El último cambio de la app (mover un comentario de lugar en `catalogo_de_aliados.dart`) se hizo después de la tanda de 76 tests; después corrieron `analyze` y el formato, no los tests.

## Coordinación
- CORR-D (#589): agregar en `apps/movil/lib/navegacion/escritorio/destinos_de_escritorio.dart` el destino `(texto: 'Tienda', icono: IconosDeMarca.tienda, ruta: '/alianzas/tienda')` (el ícono ya viene en este PR). El archivo no está en `dev`: se integra al mergear.
- REV-D: `AccesoAlTraspaso` se monta desde **una sola línea** de `VistaDelGrupo` y decide solo si se muestra; quien integre la vista en columnas solo elige dónde va.

## Desvíos del plan
- Ruta `/alianzas/tienda` y no `/tienda`: se usó el enchufe ya existente `pantallas/alianzas/rutas.dart`; el único cambio al router es mover `rutasAlianzas` del nivel superior a una rama propia del shell (índice 4).
- Segunda pasada (REV-C FAIL + decisiones nuevas de Pablo): el catálogo (H4) entró en el mismo #588 y no en un PR aparte, porque el contenido de la pestaña ES el catálogo; partirlo obligaba a publicar una pantalla «Próximamente» descartable.
- No hay `flock(1)` en la Mac: envoltorio `fcntl.flock` con plazo (`flock_t.py`) que corta el grupo de procesos y suelta el candado si se vence. La orquestadora mató una corrida colgada (34 min en `hooks_runner/objective_c`); desde entonces, tandas chicas con plazo.
- `generateJooq` necesita una base viva: se levantó una efímera propia (puerto 55433) con `sql/aplicar.sql` y se borró al terminar.
- `PublicidadController` ya tenía 298 líneas (el barrido corta en 300). Para sumar el catálogo se movieron tres armados de respuesta existentes (`socio`, `consumo`, `liquidada`) a `MapeoDePublicidad`, con el patrón de `MapeoDePublicidad.campana`. Sin cambio de comportamiento: `PublicidadControllerWebTest` en verde.
- `tienda_en_la_barra_test.dart` cambió de aserciones porque cambió el requisito (catálogo real en vez de «Próximamente»); la prueba de que no se puede comprar pasó a `tienda_test.dart` (botón apagado con su motivo).
- En la tarjeta se sacó el ícono de la izquierda y en el detalle el nombre del producto bajó al cuerpo: las capturas a 320 px y 2× mostraban palabras partidas a la mitad.
- Para compilar en el worktree hubo que generar lo no versionado: `tokens.dart` (`node packages/tokens/scripts/a-dart.mjs`), clientes Dart (`./gradlew --no-daemon generateOpenApiClients`, BUILD SUCCESSFUL) y sus `.g.dart` (`apps/movil/scripts/generar-clientes.sh`). Nada de eso entra al commit.
- `pestanas_test.dart`: el índice esperado de «Perfil» pasa de 3 a 4 porque «Tienda» entra antes; se agregó la aserción de que el destino encendido es «Perfil». El requisito no se debilitó.

## Riesgos residuales
- Conflictos con #589 en `shell.dart`, `rutas.dart` y `seccion_del_grupo.dart`.
- En TEST la Tienda queda vacía hasta correr el guion de la semilla.
- `publicacion_comercial` no impide en la base que un socio publique con la pieza de otro (es una regla entre tablas); el catálogo lo filtra en la consulta. Un trigger queda para cuando exista la carga desde el portal del aliado.
- El texto de billetera `valesNoDisponible` («Los vales de alianzas todavía no están disponibles») es de CORR-A y habla de vales, un modelo que Pablo descartó. No se tocó; anotado para quien lleve billetera.

## Decisiones y ambigüedades
- **A5 / A-C1: RESUELTA por Pablo (2026-12-04, vía orquestadora):** retención y pago contra entrega, liberación automática si no entrega, sin comisión por ahora (parámetro con fuente), siempre desde la billetera personal y nunca del pozo. El diseño reusa CU-13 (`retenerSaldo`, `cerrarRetencion`, `vencerLasCaducadas`) y el molde del `pagarAlTercero` retirado.
- **Aplicadas en la segunda pasada (Pablo, 2026-12-04):** retención de 7 días; la devolución después de pagar la paga el aliado, descontada de su próxima liquidación; el catálogo entra en TestFlight 4 y la compra en el build siguiente; semillas sintéticas declaradas.
- **DECISION_REQUIRED (Pablo), para el PR de compra:** (1) plazo de liquidación al aliado (T+N); (2) qué hace el aliado ante `COMPRA_VENCIDA` si de verdad entregó; (3) consulta a cumplimiento: si pagarle a comercios exige reporte a la UIF o alta del aliado.
- **A-C2 (decisión tomada, a confirmar con Pablo y CORR-D):** la Tienda **reemplaza a «Movimientos»** en la barra móvil (REV-C R-C-09). El extracto sigue a un toque desde Inicio («Movimientos · Ver extracto»). Alternativa: 5 destinos sin QR central (el escáner queda en Grupos → «Unirse a un grupo»).
- **R-C-13 (Pablo, antes de H5):** acotar `entrega_estimada_dias < 7` o atar el vencimiento de la retención al plazo de la oferta.
- Durante la pasada 2, `generar_boveda.py` también reescribía notas de otros módulos y `docs/Index.md`, y `matriz_de_pruebas.py` la matriz entera: es deriva previa de `dev`, ajena a este PR. Se revirtió y no se incluye.
- **A-C3 (Pablo):** con el grupo SUSPENDIDO la puerta del traspaso se sigue mostrando, porque el servidor no mira ese estado para traspasar.
- Por qué no se veía el mercado de turnos: no dependía de estado ni de rol. La puerta `AccesoAlTraspaso` existía, con su test, pero no estaba en el árbol: la subasta la reemplazó (`94b25c7a9`, 2026-10-30) y al retirar la subasta (`d445f620e`, 2026-11-21) se borró su puerta sin reponer la del traspaso.

Procesos en background al cerrar: ninguno (los contenedores efímeros `corrc-pg-efimero` y `corrc-pg-jooq` se borraron al terminar cada corrida).
