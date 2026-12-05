# Reporte — L3 · la tienda nueva en la app (Ola 1 del marketplace)

> **AVANCE: 18 / 19 — 94,7 %.** (contra el doble del contrato 1.3.0; arreglos del veredicto R0-618 H1 y H2 cerrados; N1 DESCARTADO aparte, no suma. **CI en rojo:** «Release iOS (macOS)» cae en `deep_link_test 02`, el intermitente previo cuyo arreglo está en #656. L3.S6.M5 queda BLOQUEADO con DECISION_REQUIRED para Pablo.)

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola1-L3-app` (base `origin/claude/marketplace-ola1-plan` @ `70e287c7d`)
- Peldaño de evidencia alcanzado: **`TESTED` contra un DOBLE del contrato 1.3.0 + prueba visual** (24 capturas miradas).
  No es `VERIFIED`: L1 y L2 (backend) se implementan en paralelo y TEST responde 501 a lo nuevo; nada se declara
  verificado contra TEST (regla 65.4.1).
- Cierra del PLAN compartido: H1.S5.M1 – H1.S5.M5 (a nivel `TESTED` contra doble; el «E2E contra TEST» que el PLAN
  compartido pide en H1.S5.M5 queda PENDIENTE, ver abajo).

## Completado
| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| L3.S0.M1 | Flutter 3.44.8 (el de la CI) y clientes Dart 1.3.0 generados | `flutter --version` · `./gradlew generateOpenApiClients` | PASS · [l3-s0-m1-entorno.txt](evidencia/l3-s0-m1-entorno.txt) |
| L3.S1.M1 (H1.S5.M1) | `CarruselDeCategorias`: scroll X solo con el dedo, botón por categoría con `selected`/foco/toque anunciados, respaldo plano si falta el ícono 3D, tocar la elegida la quita, movimiento reducido instantáneo, 48 dp y contraste en los dos temas | `flutter test test/widget/carrusel_de_categorias_test.dart` | PASS · [l3-s1-moleculas-widget.txt](evidencia/l3-s1-moleculas-widget.txt) |
| L3.S1.M2 | `Estrellas` (lectura: promedio CADENA leído en décimas, nunca double; «Sin reseñas todavía»; fuera de contrato no se dibuja) y `ElegirEstrellas` (reusa el átomo `EstrellasCalificacion`, etiqueta visible, error vivo) | `flutter test test/widget/estrellas_test.dart` | PASS (18/18 las dos) |
| L3.S1.M3 | Goldens de las dos moléculas en claro y oscuro, línea base Linux, deterministas | dos corridas + md5 | PASS · [l3-s1-m3-goldens-moleculas.txt](evidencia/l3-s1-m3-goldens-moleculas.txt) |
| L3.S2.M1 | Dominio: filtros inmutables, precio del contrato desde «50», «50,5», «1.250,00» sin double, rango en centavos, búsqueda ≥ 2 letras, orden por lista blanca, cursor opaco con compatibilidad 1.1.0, traducción AP-CU140/141/142 y 501 | `flutter test test/alianzas/dominio_de_la_tienda_test.dart` | PASS (en [l3-dod-app.txt](evidencia/l3-dod-app.txt)) |
| L3.S2.M2 (H1.S5.M2) | Buscador: a los 299 ms no pide, a los 300 ms pide `q=cafe`; 1 letra no manda `q`; carrusel ordenado por `orden` manda `categoria`; hoja de filtros manda `precioMin=5.00`, `precioMax=10.50`, `entregaMaxDias=3`, `calificacionMin=4`, `orden=PRECIO_ASC`; mínimo > máximo se marca en el campo y no se pide; chips activos que se quitan de a uno | `flutter test test/alianzas/tienda_filtros_test.dart` | PASS |
| L3.S2.M3 (H1.S5.M3) | Tarjeta: imagen con respaldo, título, estrellas, precio «Bs 1.250,00», entrega y el comercio como nodo tocable propio («Ver el comercio …») que navega a `/alianzas/tienda/socios/<id>`; grilla 1/2/3 columnas con filas de igual alto | mismo archivo | PASS |
| L3.S3.M1 (H1.S5.M4) | Página del socio: cabecera (iniciales si no hay logo), estadísticas con reparto por estrellas (número escrito + frase por barra), ventas, entrega promedio, activas, grilla; cargando, datos, sin reseñas/entregas, sin ofertas, 404 «no está» igual para todo motivo, 500 con reintento, 501 «todavía no disponible»; «Sugerirle algo» solo con compra entregada de ese socio | `flutter test test/alianzas/socio_test.dart` | PASS |
| L3.S4.M1 (H1.S5.M5) | «Mis compras»: cuatro estados, estado de cada compra en texto, «Calificar» SOLO si `puedeCalificar` y entregada (una LIBERADA marcada «puede» por el servidor no lo muestra), «Ver más» por cursor, 501 y sin red | `flutter test test/alianzas/mis_compras_test.dart` | PASS |
| L3.S4.M2 | Hoja de calificar: sin estrellas no se manda; doble toque = 1 POST; cuerpo exacto; 422 AP-CU141-03 al campo con lo escrito intacto; 409 AP-CU141-01/02 y 404 explicados; tras 503 el reintento usa la MISMA `Idempotency-Key` | `flutter test test/alianzas/calificar_test.dart` | PASS |
| L3.S4.M3 | Hoja de sugerir: tipo, estrellas y texto viajan; texto vacío se marca; 409 AP-CU142-01 explicado; 422 AP-CU142-03 al campo | mismo archivo | PASS |
| L3.S5.M1 | 24 goldens de pantalla (tienda, socio, Mis compras, calificar × 360×800, 768×1024, 1280×800 × claro/oscuro) con fuentes reales, mirados uno por uno | `flutter test test/goldens/alianzas` | PASS (dentro de las 318 de [l3-s5-m2-regresion-app.txt](evidencia/l3-s5-m2-regresion-app.txt)) |
| L3.S5.M3 | PR #618 a `dev` con la CI completa en verde en `a269af3a3`, incluido «App — goldens (Linux)» (el árbitro) y el simulador iOS; sin merge | `gh api …/commits/a269af3a3/check-runs` | PASS · [l3-s5-m3-ci-pr618.txt](evidencia/l3-s5-m3-ci-pr618.txt) |
| L3.S5.M2 | Gates: format, analyze `--fatal-infos`, barrido de reglas propias, suites completas de la app y del paquete, scripts de la CI | ver evidencia | PASS · [l3-dod-app.txt](evidencia/l3-dod-app.txt), [l3-s5-m2-regresion-app.txt](evidencia/l3-s5-m2-regresion-app.txt), [l3-s5-m2-regresion-diseno.txt](evidencia/l3-s5-m2-regresion-diseno.txt) |
| L3.S6.M0 | Merge de `origin/dev` (#613 y #609 adentro), sin conflictos, árbol limpio | `git merge origin/dev` · `git status` | PASS (merge `36a98e3de`) |
| L3.S6.M1 (R0-618 H1) | Un precio de 25 cifras en «Desde» + «Ver resultados» ya no lanza: la hoja queda abierta, el campo dice «El importe puede tener hasta 12 cifras antes de la coma.» y no se pide. `precioDelContrato` sin `int.parse`, tope 12 cifras enteras (DECIMAL(14,2)); ceros a la izquierda quitados como texto | `flutter test test/alianzas/dominio_de_la_tienda_test.dart test/alianzas/tienda_filtros_test.dart` + mutante | PASS, mutante muerto · [l3-s6-m1-h1-precio-tope.txt](evidencia/l3-s6-m1-h1-precio-tope.txt) |
| L3.S6.M2 (R0-618 H2) | `problemaDelRango('99999999999999999.00','1.00')` ya no es `null`: `centavosDe` en `BigInt`, sin desborde e independiente del tope de H1; mínimo 17 cifras vs máximo 1 no viaja | mismo comando + mutante `int` | PASS, mutante muerto · [l3-s6-m2-h2-rango-bigint.txt](evidencia/l3-s6-m2-h2-rango-bigint.txt) |
| L3.S6.M4 | Gates del veredicto re-corridos tras los arreglos: format, analyze `--fatal-infos` (alcance L3 y paquete), `flutter test test/alianzas test/goldens/alianzas` **+85** (81 + 4 nuevas), moléculas +22 | ver evidencia | PASS · [l3-s6-m4-gates-r1.txt](evidencia/l3-s6-m4-gates-r1.txt) |

**DESCARTADO (no suma):** L3.S6.M3 (R0-618 N1, carrusel a 3 renglones con texto agrandado) — `nit` que el veredicto
declara no bloqueante; el encargo de arreglos cubre bloqueantes y ALTA/MEDIA, y cambiaría goldens del carrusel que L4
también mueve. Queda para Pablo / orquestadora.

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| L3.S6.M5 | BLOQUEADO (DECISION_REQUIRED, Pablo) | CI de #618: «Release iOS (macOS)» en rojo en los dos intentos por el intermitente previo del deep link en caliente (7/21 corridas, 5 ramas). Se destraba de una de dos formas: mergear #656 en `dev` y después `dev` en esta rama, o que Pablo acepte el rojo como conocido. Evidencia en [l3-s6-m5-ci-release-ios.txt](evidencia/l3-s6-m5-ci-release-ios.txt) |
| (H1.S5.M5 del PLAN compartido) E2E contra TEST | TODO | L1 y L2 desplegados en TEST. Lo corre la mergeadora en H1.S5.M6. |

## Evidencia
```text
$ cd packages/diseno_flutter && flutter test test/widget/carrusel_de_categorias_test.dart test/widget/estrellas_test.dart
00:01 +18: All tests passed!
$ cd apps/movil && dart format --set-exit-if-changed lib test   → EXIT=0
$ dart analyze --fatal-infos                                     → No issues found!
$ flutter test test/alianzas                                     → 00:13 +57: All tests passed!
$ flutter test test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion test/alianzas
02:55 +1375: All tests passed!
$ flutter test test/a11y      → +6: All tests passed!
$ flutter test test/goldens   → 00:48 +318: All tests passed!
$ (packages/diseno_flutter) test/unidad test/widget +213 · test/a11y +16 · test/goldens +24 · analyze sin issues · verificar_frontend TODO OK
$ python3 scripts/verificar_{boveda,seguridad,carriles,maqueta,criterios}.py · verificar_narrativas → EXIT=0 los seis
$ disjunción: 78 archivos cambiados, fuera de «archivos L3»: []
```
Índice de `evidencia/`: `l3-s0-m1-entorno.txt`, `l3-s1-moleculas-widget.txt`, `l3-s1-m3-goldens-moleculas.txt`,
`l3-dod-app.txt`, `l3-s5-m2-regresion-app.txt`, `l3-s5-m2-regresion-diseno.txt`, `l3-disjuncion.txt`, `l3-s5-m3-ci-pr618.txt`. Las capturas son
los goldens versionados en `apps/movil/test/goldens/alianzas/imagenes/` (24) y
`packages/diseno_flutter/test/goldens/goldens/{carrusel_de_categorias,estrellas}/` (4).

- Artifact de capturas: **ninguno aparte** — las capturas de la prueba visual son las goldens de test versionadas bajo
  `*/goldens/` (permitidas por la regla 95.7.1 y por `scripts/ci/sin_capturas.sh`, que da OK), comparadas en verde por el
  job «App — goldens (Linux)»: https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/47485881419/job/145577487967

### Doble declarado (regla 65) — tres niveles ejercitados
`apps/movil/test/alianzas/doble_de_la_tienda.dart`: respuestas con la forma exacta de los esquemas 1.3.0, datos SINTÉTICOS.
- **Correcto:** catálogo con categoría y calificación, categorías, perfil con reparto, Mis compras, reseña y sugerencia creadas.
- **Límite:** página vacía (tienda vacía y «nada coincide»), sin reseñas, sin entregas, 50 ítems en tres páginas por cursor,
  texto filtrado (`textoFiltrado: true`), una letra en el buscador, una LIBERADA con `puedeCalificar: true`.
- **Inválido:** 400 AP-CU140-03, 409 AP-CU141-01/02, 422 AP-CU141-03/AP-CU142-03, 409 AP-CU142-01, 404, 500, 501, 503
  (reintento con la misma clave), red caída, precio fuera de contrato, mínimo > máximo.

## No cubierto
- **Arreglos R0-618 (H1/H2)**: verificados contra el doble y en unidad; no se re-corrió la suite completa de la app
  (1375 + 318 goldens) tras el merge de `dev` ni tras los arreglos, solo el alcance del veredicto (alianzas + moléculas,
  +85 y +22). La CI del PR lo corre. El tope de 12 cifras no está en el contrato (N3/A-R0-1): si L1 elige otro tope,
  `cifrasEnterasDelPrecio` se ajusta.
- **Todo lo nuevo contra el backend real**: L1/L2 no están en TEST. Pendiente de verificar contra lo real: que el servidor
  acepte los parámetros tal como los manda el cliente generado (en particular `orden` omitido para RECIENTES), que
  `proximoCursor` vuelva atado al orden, la forma real del 501 transitorio y el E2E calificar → reseña publicada.
- **Íconos 3D reales**: el lote L4 no está mergeado; los goldens y pruebas fijan el respaldo a propósito (`AssetBundle`
  sin `assets/categorias/`). Cuando L4 declare los assets, el carrusel en la app real los mostrará; no hay golden de eso.
- **Teclado** sobre las hojas (calificar/sugerir/filtros): las hojas restan `viewInsets` y se desplazan, pero NO se probó
  ni con `viewInsets` simulado ni con el teclado real de un dispositivo (skill `pasanaku-app-movil-ux` §3).
- **Lector de pantalla real** (TalkBack/VoiceOver): se verificó semántica con `matchesSemantics` y guías automáticas
  (tamaño de toque, etiquetas, contraste), no con un lector.
- **Imágenes de red** de las ofertas y logos: los datos del doble no traen URL; el respaldo sí está probado.
- **macOS goldens** (`goldens-macos.yml`): no se generaron; el árbitro declarado es Linux.

## Desvíos del plan
- Tienda **vacía sin filtros** no muestra buscador, carrusel ni chips (solo el vacío que orienta). Motivo: con todo arriba,
  el vacío quedaba bajo el pliegue y la prueba existente `test/widget/tienda_en_la_barra_test.dart` (fuera de mi lista)
  ya no lo alcanzaba; además ofrecer filtros sobre nada no sirve. Se agregó la prueba «la tienda sin ofertas no ofrece
  buscar ni filtrar».
- Las hojas de la tienda se abren con `mostrarHojaDeLaTienda` (local, `showDragHandle: false`) en vez de
  `HojaDeConfirmacion.mostrar`: el helper compartido dibuja **dos asas** (la del tema y la propia). Ver riesgos.
- La fila de «Mis compras» lleva la pastilla de estado en su propio renglón: al lado del título desbordaba 29 px con
  «Cancelada, saldo devuelto» a 360 dp (lo detectó la prueba, no un ojo).
- El rango de precio cuenta como **un** filtro en «Filtros (n)», no dos.
- Goldens del paquete en `test/goldens/goldens/<molécula>/` (la ruta que fija la lista), no en `imagenes/` (la convención
  del paquete), para no tocar una carpeta compartida.

## Riesgos residuales y deuda
- **Defecto previo compartido** (no es de L3, no se tocó): `HojaDeConfirmacion.mostrar` + `showDragHandle: true` del tema
  (`packages/diseno_flutter/lib/tema_de_superficies.dart:41`) = doble asa en **toda** hoja que use el helper, incluida la
  de compra (`hoja_de_compra.dart`). Arreglo sugerido para el dueño de `moviles/`: pasar `showDragHandle: false` en el helper.
- `test/capturas/tienda_capturas_test.dart` (fuera de la lista, la CI no lo corre) fotografía la tienda vieja: si alguien
  regenera esas capturas, cambian.
- El átomo `EstrellasCalificacion` anuncia «Calificación» fijo; `ElegirEstrellas` lo envuelve con su etiqueta. Unificar
  la etiqueta en el átomo es deuda del dueño de `atomos/`.
- La primera página de «Mis compras» decide si aparece «Sugerirle algo» (A-L3-2).

## Decisiones y ambigüedades
| # | Pregunta | Supuesto tomado | Confirma |
|---|---|---|---|
| A-R0-1 | ¿Cuál es el precio máximo filtrable? (R0-618 H1/N3) | 12 cifras enteras = DECIMAL(14,2) (regla 91.1.1), en `cifrasEnterasDelPrecio`. Fijar `maxLength`/rango en `publicidad.yaml` (`PrecioMin`/`PrecioMax`) y el rechazo AP-CU140-02 en L1 está **fuera del lote L3** (contrato congelado) | Orquestadora / L1 |
| A-R0-2 | ¿La tienda vacía sin filtros debe ocultar buscador y carrusel? (R0-618 N2) | Se mantiene como está (desvío ya declarado abajo); es decisión de producto, no defecto | Pablo |
| A-L3-1 | ¿Cómo se entra a «Mis compras»? | Botón de ícono en la cabecera de la tienda + ruta `/alianzas/tienda/mis-compras` | Pablo |
| A-L3-2 | ¿Cómo sabe la app si ofrecer «Sugerir»? | Primera página de «Mis compras» con una entregada de ese socio; un campo `puedeSugerir` en `PerfilPublicoDeSocio` lo resolvería (brecha de contrato para la orquestadora) | Pablo / orquestadora |
| A-L3-3 | ¿Qué mostrar ante el 501 transitorio? | «Esto todavía no está disponible…» + «Ver toda la tienda» (quita filtros) | Pablo |
| A-L3-4 | Mensajes AP-CU140/141/142 | Viven en `alianzas/dominio/errores_de_la_tienda.dart` porque `dominio/errores.dart` no está en la lista; conviene moverlos al catálogo global | Orquestadora |
