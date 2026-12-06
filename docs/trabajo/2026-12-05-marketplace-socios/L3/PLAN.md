# Plan — L3 · la tienda nueva en la app (Ola 1 del marketplace)

- Fecha: 2026-12-05 · Repo: PasanakuBackend · Rama: `claude/mkt-ola1-L3-app` (desde `origin/claude/marketplace-ola1-plan`,
  el PR de la orquestadora todavía no está en `dev`) · Predecesor: [LOTES-OLA-1.md](../LOTES-OLA-1.md) §L3.
- Cierra del PLAN compartido: H1.S5.M1 – H1.S5.M5 (no H1.S5.M6, que es de la mergeadora).
- Resultado observable: una persona con sesión abre la pestaña Tienda y ve el carrusel de categorías con su ícono 3D
  (o el respaldo), busca con texto (espera 300 ms), filtra por precio, entrega, calificación y orden, ve tarjetas con
  imagen, precio, estrellas y el socio tocable; entra a la página del socio (cabecera, estadísticas, grilla); entra a
  «Mis compras», califica una compra entregada (producto y socio) y le sugiere algo al socio.
- Kill-test: en `flutter test test/alianzas`, escribir «cafe» y avanzar 299 ms no manda pedido; a los 300 ms el
  pedido lleva `q=cafe`. Si no, H1.S5.M2 no está hecho. Para H1.S5.M5: una compra `RETENIDA` no muestra «Calificar».
- Skills leídas (AGENTS.md, D4): `pasanaku-diseno`, `pasanaku-app-movil-ux`, `pasanaku-movimiento`,
  `pasanaku-ui-componentes` (SKILL.md completos). D1/D2: se aplican por las reglas 95 y 80 de la casa.

## Alcance
- IN (lista «archivos L3» de LOTES-OLA-1.md, exacta): `apps/movil/lib/pantallas/alianzas/`, `apps/movil/test/alianzas/`,
  `apps/movil/test/goldens/alianzas/`, `packages/diseno_flutter/lib/moleculas/{carrusel_de_categorias,estrellas}.dart`,
  sus pruebas de widget y golden, y `docs/trabajo/2026-12-05-marketplace-socios/L3/`.
- OUT: `packages/diseno_flutter/pubspec.yaml` y `assets/` (L4), `publicidad.yaml` y `clientes/` (congelados),
  `apps/movil/lib/dominio/errores.dart` (el catálogo global de mensajes: los códigos AP-CU140/141/142 se traducen
  dentro de `alianzas/dominio/`), `apps/movil/test/capturas/` (no está en la lista; ver Riesgos), el backend.
- Convención de goldens: la del paquete es `test/goldens/<x>_golden_test.dart` + `imagenes/`; uso las rutas que fija
  la lista («goldens/carrusel_de_categorias/», «goldens/estrellas/») para no tocar `imagenes/` compartida. En la app,
  `test/goldens/alianzas/` + `test/goldens/alianzas/imagenes/`.
- Ambigüedades registradas:
  - A-L3-1 · ¿Cómo se entra a «Mis compras»? Supuesto: botón de ícono en la cabecera de la tienda (con nombre accesible
    y tooltip) y ruta `/alianzas/tienda/mis-compras`. Confirma: Pablo.
  - A-L3-2 · «Sugerir» aparece si «Mis compras» tiene una entregada de ese socio (CU-142 §Interfaz). Supuesto: se mira
    la primera página de «Mis compras» (20); si la compra entregada está más atrás el botón no aparece (el servidor es
    quien decide igual). Confirma: Pablo / orquestadora (un campo `puedeSugerir` en el perfil lo resolvería).
  - A-L3-3 · 501 del backend (L1/L2 sin desplegar): se muestra «todavía no disponible» con la acción de quitar filtros.

## H1 — La tienda nueva en la app, contra el contrato publicidad 1.3.0 (doble declarado)
**CA:** Dado el contrato 1.3.0 servido por un doble con la forma real del JSON, cuando la persona usa la tienda, la
página del socio, «Mis compras», calificar y sugerir, entonces cada vista resuelve cargando, con datos, vacío que
orienta y error accionable, en claro y oscuro, con movimiento reducido respetado.
**DoD:** los comandos de «DoD» de L3 en LOTES-OLA-1.md con salida literal en `evidencia/`; goldens Linux verdes en el
job «App — goldens (Linux)»; capturas 3 viewports × 2 temas miradas.
**Estado:** HECHO contra el doble (el E2E contra TEST es de H1.S5.M6, tras L1/L2)

### H1.S0 — Entorno
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| L3.S0.M1 | Flutter 3.44.8 (el de la CI) y clientes Dart 1.3.0 generados | el cliente trae `listarCategoriasDeLaTienda` | `flutter --version` + `./gradlew generateOpenApiClients` EXIT=0 + `grep listarCategoriasDeLaTienda` | HECHO |

### H1.S1 — Moléculas del sistema de diseño (H1.S5.M1 y estrellas)
**CA:** las dos moléculas son tontas (reciben datos y callbacks), accesibles y funcionan en los dos temas.
**DoD:** `cd packages/diseno_flutter && flutter test test/widget/carrusel_de_categorias_test.dart test/widget/estrellas_test.dart` + goldens.
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| L3.S1.M1 | `CarruselDeCategorias`: scroll X, botón por categoría con `selected`, ícono `AssetImage(package: aportaya_diseno)` con respaldo | sin el asset se ve el respaldo y no hay excepción; tocar la seleccionada la quita | widget test verde | HECHO |
| L3.S1.M2 | `Estrellas` (lectura: promedio cadena, cantidad, sin reseñas) y `ElegirEstrellas` (entrada 1–5, reusa `EstrellasCalificacion`) | lectura «4,3 de 5, 12 reseñas» anunciado; sin depender del color (forma + número) | widget test verde | HECHO |
| L3.S1.M3 | Goldens de las dos moléculas en claro y oscuro, generados en Linux | dos corridas mismo resultado | `flutter test test/goldens/carrusel_de_categorias_golden_test.dart test/goldens/estrellas_golden_test.dart` | HECHO |

### H1.S2 — La tienda: buscador, carrusel, filtros y tarjeta (H1.S5.M2, H1.S5.M3)
**CA:** la consulta al cliente generado lleva `q` (tras 300 ms) y los filtros; la tarjeta muestra imagen, precio
cadena, estrellas y socio tocable.
**DoD:** `flutter test test/alianzas` verde.
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| L3.S2.M1 | Dominio: filtros (precio como cadena, nunca double; orden por lista), paginación por `proximoCursor` o cursor 1.1.0, mensajes AP-CU140/141/142 y 501 | precioMin > precioMax se rechaza en la app sin pedir | `flutter test test/alianzas/dominio_de_la_tienda_test.dart` | HECHO |
| L3.S2.M2 | Buscador con espera 300 ms, carrusel conectado, chips activos y hoja de filtros | 299 ms no pide; 300 ms pide `q=cafe`; aplicar filtros manda `precioMin`,`orden`… | `flutter test test/alianzas/tienda_filtros_test.dart` | HECHO |
| L3.S2.M3 | Tarjeta: imagen con respaldo, precio, estrellas, socio tocable (48 dp) que abre su página | tocar el socio navega a `/alianzas/tienda/socios/<id>` | `flutter test test/alianzas/tienda_filtros_test.dart` | HECHO |

### H1.S3 — Página del socio (H1.S5.M4)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| L3.S3.M1 | Cabecera (logo o iniciales), estadísticas (calificación con distribución, ventas, entrega promedio, activas) y grilla del catálogo del socio; 404 → vacío que orienta | 4 estados + 404 | `flutter test test/alianzas/socio_test.dart` | HECHO |

### H1.S4 — Mis compras, calificar y sugerir (H1.S5.M5)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| L3.S4.M1 | «Mis compras»: lista paginada, estado con texto, «Calificar» solo si `puedeCalificar` | RETENIDA no muestra «Calificar» | `flutter test test/alianzas/mis_compras_test.dart` | HECHO |
| L3.S4.M2 | Hoja de calificar: dos filas de estrellas + texto con contador; 409/404 explicados; 422 AP-CU141-03 al campo; lo escrito se conserva; doble envío bloqueado; misma clave al reintentar tras 5xx | un segundo toque no manda otro POST | `flutter test test/alianzas/calificar_test.dart` | HECHO |
| L3.S4.M3 | Hoja de sugerir: tipo, estrellas, texto; 409 AP-CU142-01 explicado; 422 AP-CU142-03 al campo | confirmación «Tu sugerencia le llegó a <socio>» | `flutter test test/alianzas/calificar_test.dart` | HECHO |

### H1.S5 — Verificación y entrega
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| L3.S5.M1 | Goldens de tienda, socio, Mis compras y calificar en 360×800, 768×1024, 1280×800 × claro/oscuro, MIRADOS | sin desbordes; legibles en los dos temas | `flutter test test/goldens/alianzas` | HECHO |
| L3.S5.M2 | Gates de la app: format, analyze, pruebas de la app completas, barrido de reglas | todo EXIT=0 | `dart format --set-exit-if-changed lib test && dart analyze --fatal-infos && yarn test:front && python3 scripts/verificar_frontend.py movil` | HECHO |
| L3.S5.M3 | PR a `dev` con CI verde (incluye «App — goldens (Linux)»), sin merge | checks en verde | `gh api .../check-runs` | HECHO |

### H1.S6 — Arreglos del veredicto R0 (PR #618, FAIL)
**CA:** Dado un precio fuera de DECIMAL(14,2) en la hoja de filtros, cuando la persona toca «Ver resultados», entonces
la hoja no lanza, marca el error en el campo y no se manda pedido; y un mínimo enorme frente a un máximo chico se
detecta como rango inválido sin desbordar.
**DoD:** las pruebas de ruptura R1a/R1b/R2/R3 del veredicto (incorporadas al lote) en verde; mutante (volver a
`int.parse`/`int` sin tope) mata al menos una; `flutter analyze --fatal-infos` y `flutter test` del alcance L3 en verde.
**Estado:** BLOQUEADO — M0–M2 y M4 HECHO, M3 DESCARTADO; M5 (CI completa en verde) BLOQUEADO con DECISION_REQUIRED, ver la fila

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| L3.S6.M0 | Merge de `origin/dev` (sin rebase), árbol limpio | `git status` limpio y sin conflictos | `git merge origin/dev` + `git status` | HECHO |
| L3.S6.M1 | H1: tope de 12 cifras enteras en `precioDelContrato`, sin `int.parse` | 20/25 cifras → `null`; la hoja marca el campo y no cierra | `flutter test test/alianzas/dominio_de_la_tienda_test.dart test/alianzas/tienda_filtros_test.dart` → `evidencia/l3-s6-m1-h1-precio-tope.txt` | HECHO |
| L3.S6.M2 | H2: `centavosDe` con `BigInt` (no depende del tope de H1) | `problemaDelRango('99999999999999999.00','1.00')` ≠ null; 17 cifras vs 1 no pide | ídem + mutante `int` → `evidencia/l3-s6-m2-h2-rango-bigint.txt` | HECHO |
| L3.S6.M3 | N1: 3 renglones en el carrusel con texto agrandado (>1,3) | nombre de 48 letras con ×2 sin «…» a 2 renglones | `flutter test test/widget/carrusel_de_categorias_test.dart` (paquete) | DESCARTADO — `nit` que el veredicto declara no bloqueante; el encargo de arreglos cubre bloqueantes y ALTA/MEDIA, y cambiaría goldens del carrusel que también toca L4. Decide: Pablo / orquestadora |
| L3.S6.M4 | Gates del veredicto re-corridos y comentario «LISTO PARA R1» | analyze/test/goldens EXIT=0 | comandos del veredicto, salida en `evidencia/l3-s6-m4-gates-r1.txt` | HECHO |
| L3.S6.M5 | CI completa de #618 en verde en el head, para el comentario «LISTO PARA R1» | todas las verificaciones no salteadas en `success` | `gh api repos/…/commits/<head>/check-runs` → `evidencia/l3-s6-m5-ci-release-ios.txt` | BLOQUEADO — DECISION_REQUIRED (Pablo). «App — navegación en simulador iOS» quedó verde en el único reintento. «Release iOS (macOS)» cae en los dos intentos en `deep_link_test 02` (enlace en caliente que no llega al enrutador en 10 s): es el intermitente previo, 7/21 corridas en 5 ramas, ajeno a L3 (ningún archivo de navegación, enlaces ni `ios/Runner` en el diff). La causa ya está demostrada (#628) y el arreglo está en #656 (`SceneDelegate.swift`, fuera del alcance L3). No se reintenta más, no se saltea ni se marca `continue-on-error`. Se destraba de una de dos formas: (a) mergear #656 en `dev` y después `dev` en esta rama (merge, sin rebase), o (b) que Pablo acepte el rojo como intermitente conocido. Contrato simulado: no aplica, porque falta la decisión de qué gate vale, no un insumo con contrato. |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| L1/L2 no desplegados: el backend real responde 501 a lo nuevo | No se verifica contra TEST | Doble del contrato en tres niveles (regla 65): correcto, límite (vacía, sin reseñas, 50 ítems), inválido (400 AP-CU140-0x, 409 AP-CU141-01/02, 404, 501, red caída). Declarado en el REPORTE. |
| L4 agrega los íconos y cambia el píxel del carrusel | Goldens de L3 en rojo al mergear L4 | Los goldens fijan el respaldo con un `AssetBundle` que no tiene los íconos; el ícono real se prueba aparte |
| `test/capturas/tienda_capturas_test.dart` (fuera de la lista) fotografía la tienda vieja | Sus capturas cambian si alguien las regenera | La CI no corre `test/capturas`; se anota para la orquestadora |
