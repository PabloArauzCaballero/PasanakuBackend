# Plan — CORR-D2: escritorio para el resto de las pantallas de la web del participante

- Fecha: 2026-12-04 · Repos afectados: PasanakuBackend (monorepo), solo `apps/movil` y `packages/diseno_flutter` · Predecesor: CORR-D (`docs/trabajo/2026-12-04-corr-d-web-escritorio/`, PR #589 mergeado).
- Rama: `claude/corr-d2-escritorio-resto` desde `origin/dev` (`e01b749e0`). PR draft a `dev`, sin merge.
- Resultado observable: en la web con ventana ≥ 1024 px, ninguna pantalla del participante queda en el marco «como en un teléfono» salvo las de cámara: las pantallas con sesión fuera del shell llevan el menú lateral fijo y columna de lectura; las de entrada (portada, tour, ingreso, alta, MFA, contrato, bienvenida, invitación) se ven en una columna de entrada centrada, sin marco y sin menú. A 412 px (y en tablet 600–1023, y en la app nativa) todo queda exactamente igual que hoy.
- Kill-test: a 1280 px, `/ingreso` sigue midiendo 430 de ancho (marco) o muestra `MenuLateral`; o a 412 px `/ingreso` deja de medir 412.

## Inventario real (fase 1)
`evidencia/inventario-rutas.txt` (grep del router). Rutas fuera del shell que hoy siguen en el marco a 1280:

| Ruta | Acceso (`acceso_a_rutas.dart`) | Composición de escritorio elegida |
|---|---|---|
| `/portada`, `/tour`, `/ingreso`, `/registro` | soloSinSesion | columna de entrada |
| `/registro/pautas`, `/registro/subida`, `/registro/estado` | pública | columna de entrada |
| `/identidad/mfa`, `/identidad/contrato`, `/identidad/bienvenida` | pública | columna de entrada |
| `/pasanaku/unirse/:codigo` (invitación) | pública | columna de entrada |
| `/registro/camara`, `/registro/prueba-de-vida` | pública | **marco** (OUT, ver AD6) |
| `/sesion/verificacion` | privada | menú + lectura |
| `/identidad/verificar` | privada | menú + lectura |
| `/pasanaku/escanear` | privada | menú + lectura (está en el menú: hoy el clic en «Escanear invitación» hace desaparecer el menú) |

Ya tenían escritorio por CORR-D: el shell entero (incluye traspaso, transparencia, retiro, turno, sorteo, reclamo, puntaje, solicitudes, invitar, reglamento, cobro, tienda: columna de lectura 720 con menú), `/notificaciones/…`, `/alianzas/…` y `/identidad/requerida`.

## Alcance
- IN: clasificación de composición por ruta; columna de entrada; menú en las 3 privadas de arriba; tests de widget a 1280 y 412 (+768 marco); foco/teclado y contraste AA; claro y oscuro; capturas.
- OUT: tablet 600–1023 (AD2); iPad/teléfono nativos (AD3); backend, Kong (`infra/gateway`, `servicios/**`, `docs/trabajo/2026-12-02-kong-*`); cámara del alta (AD6); grilla de la tienda (AD7); contenido interno de cada pantalla (no se tocan archivos de `pantallas/**`).
- Ambigüedades registradas (confirmar con Pablo):
  - AD5 — Composición de las pantallas sin sesión. CORR-D dejó escrito que portada/alta/invitación no llevan menú (ofrecería destinos a los que no se puede ir). Supuesto: columna centrada de 480 px a todo el alto, sobre `surface2` con bordes finos, con la pantalla del celular adentro tal cual (su `MediaQuery` mide 480). No se suma panel de marca: la portada ya trae su banda de marca y se duplicaría.
  - AD6 — `/registro/camara` y `/registro/prueba-de-vida` siguen en el marco: la vista de cámara y el juez de pose están pensados en vertical y solo se verifican en dispositivo real.
  - AD7 — Tienda de aliados: ya está en el shell con menú y lectura (CORR-D). Su grilla de escritorio tocaría `pantallas/alianzas/**`, donde otra sesión agrega el botón de compra (`claude/corr-c-h5-compra`, que hoy no existe en `origin`: `git ls-remote` solo muestra `claude/corr-c-marketplace`). Sin ver su diff no se puede descartar el choque: queda para después.
  - AD8 — `/pasanaku/unirse/:codigo` con sesión también va en columna de entrada (sin menú): la clasificación es por ruta, no por sesión.

## H1 — Inventario
**CA:** Dado el router de `dev`, cuando se revisan las rutas fuera del shell, entonces cada una queda listada con su composición.
**DoD:** `evidencia/inventario-rutas.txt` + tabla de arriba.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventario de rutas en el marco | cada ruta fuera del shell con su composición | `git grep -n "path:"` (salida en `evidencia/inventario-rutas.txt`) | HECHO |

## H2 — Composición de escritorio para el resto
**CA:** Dada la web a 1280, cuando se abre cualquier ruta del inventario, entonces se ve con la composición de la tabla; dada la web a 412 (o 768), entonces se ve exactamente como hoy.
**DoD:** `flutter test test/widget/escritorio_resto_test.dart` en verde + regresión `test/widget/escritorio_*_test.dart test/widget/menu_lateral_test.dart test/widget/shell_por_ancho_test.dart`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `composicionDe(enrutador)` → marco / conMenu / entrada (en `shell_a_la_vista.dart`; `rutaConEscritorio` queda como `!= marco`) | dado cada camino del inventario, cuando se clasifica, entonces da la composición de la tabla | `flutter test test/widget/escritorio_resto_test.dart --plain-name "clasificación"` | HECHO (`evidencia/h2s1m1.txt`, «+22: All tests passed!») |
| H2.S1.M2 | Menú + lectura en `/sesion/verificacion`, `/identidad/verificar`, `/pasanaku/escanear` | dado 1280, cuando se abre `/pasanaku/escanear`, entonces hay `MenuLateral` y el contenido ≤ 720; dado 412, no hay menú y mide 412 | `flutter test test/widget/escritorio_resto_test.dart --plain-name "con menú"` | HECHO (`evidencia/h2s1m2.txt`, «+6: All tests passed!»; con `dev` 3 en rojo) |
| H2.S1.M3 | Columna de entrada (sin menú, sin marco) en las rutas de entrada | dado 1280, cuando se abre `/ingreso`, entonces mide 480, sin `MenuLateral`; dado 412, mide 412; dado 768, marco de 430 | `flutter test test/widget/escritorio_resto_test.dart --plain-name "entrada"` | HECHO (`evidencia/h2s1m3.txt`, «+31»; regresión de escritorio «+100: All tests passed!») |
| H2.S1.M4 | Teclado, foco y contraste AA en la columna de entrada, claro y oscuro | dado 1280 en `/ingreso`, cuando se pulsa Tab, entonces el foco cae en un control de la columna; `textContrastGuideline` pasa en claro y oscuro | `flutter test test/widget/escritorio_resto_test.dart --plain-name "a11y"` | HECHO (`evidencia/h2s1m4.txt`, «+9: All tests passed!») |

## H3 — Verificación y entrega
**CA:** Dado el cambio, cuando se corren gates y se miran capturas, entonces todo en verde y sin hallazgos bloqueantes.
**DoD:** salidas en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Capturas 1280/1440/768/412 × claro/oscuro de las rutas del inventario, miradas | sin hallazgos bloqueantes | `flutter test test/capturas/escritorio_resto --update-goldens` + `evidencia/revision-visual.md` | HECHO («+104: All tests passed!», 9 miradas) |
| H3.S1.M2 | Gates: `flutter analyze`, `flutter test` de `apps/movil` y `packages/diseno_flutter`, `yarn lint` | todo en verde | `evidencia/gates.txt` | HECHO (analyze «No issues found!» ×3; movil +1318/+294/+6; diseño +195/+20/+16; `yarn lint` 10/10; capturas sin referencia clasificadas) |
| H3.S1.M3 | PR draft a `dev` con avance en el cuerpo | PR abierto, draft | `gh api repos/.../pulls/603` → `draft: true` | HECHO (#603, `evidencia/pr.json`) |
| H3.S1.M4 | REPORTE.md + comentario final en el PR | reporte con 3 secciones; comentario publicado | `report_gate` sin bloqueo; `gh api .../comments` | HECHO (REPORTE.md; comentario en #603) |

Goldens: no hay Docker en el entorno (`evidencia/entorno.txt`): los goldens versionados no se regeneran acá; los juzga el job «App — goldens (Linux)» del PR. Las capturas de H3.S1.M1 son de revisión, no versionadas.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Pantallas que leen `MediaQuery.sizeOf` dentro de la columna | maquetan con el ancho del monitor | la columna reescribe `MediaQuery.size` a 480 × alto |
| Choque con CORR-C (tienda) | conflicto de merge | no se tocan `pantallas/alianzas/**` (AD7) |
| Sin navegador real | peldaño máximo VERIFIED_FUNCTIONAL_ONLY | tests de widget + capturas miradas; Pablo revisa en TEST |
