> **AVANCE: 13 / 16 — 81,3 %. CI de #614 sigue en ROJO, solo por `scripts/ci/sin_capturas.sh` (hallazgo 1, DECISION_REQUIRED de Pablo / dueño del guard): los 56 archivos que rechaza son los 42 WebP del contrato y los 14 maestros, no capturas. Hallazgos 2, 3 y 4 resueltos y verificados; hallazgo 5 sin cambio (lo indica el veredicto).**

## R1-excepcion-2 — Pablo: «Permitir esa carpeta» (maestros PNG) (2026-12-06)

- **Decisión (Pablo, 2026-12-06 ~03:25 UTC, sesión del orquestador, respuesta a la pregunta sobre los 14 maestros):** «Permitir esa carpeta». Excepción a exactamente `herramientas/iconos-3d/maestros/`, solo `.png`; cualquier otra imagen del repo sigue fallando. Comentada en #614.
- **Aplicado:** `EXCEPCION_MAESTROS='^herramientas/iconos-3d/maestros/[^/]+\.png$'` (sin subcarpetas). Nada más cambia en la guarda.
- **Prueba:** repo sintético + repo real (exit 0). Salida literal: `evidencia/r1-excepcion-maestros.txt`. Peldaño: guard TESTED; CI del head: ver comentario `LISTO PARA R1`.

## R1-excepcion — decisión de Pablo sobre el hallazgo 1 (2026-12-06)

- **Decisión (Pablo, 2026-12-06 ~03:00 UTC, sesión del orquestador):** opción recomendada = excepción ACOTADA en `scripts/ci/sin_capturas.sh` solo para la carpeta de íconos de categorías; la regla sigue igual en el resto del repo. Comentada en #614.
- **Aplicado:** `EXCEPCION_ICONOS='^packages/diseno_flutter/assets/categorias/(2\.0x/|3\.0x/)?[^/]+\.webp$'` (solo `.webp` minúscula, esa carpeta más `2.0x/` y `3.0x/`). El guard no tiene tamaño máximo; el tope 60 KB sigue en el bucle `identify` de L4. `origin/dev` mergeado (merge, sin conflictos).
- **Prueba (no existe test de la guarda; se ejercitó el script en un repo temporal sintético):** WebP en la carpeta → exit 0; PNG en la carpeta → exit 1; WebP fuera → exit 1; WebP en subcarpeta no prevista → exit 1. Salida literal: `evidencia/r1-excepcion-sin-capturas.txt`.
- **NO resuelto, fuera de la decisión:** sobre el repo real el guard sigue en **exit 1** por los **14 maestros PNG** de `herramientas/iconos-3d/maestros/` (no son WebP ni están en la carpeta exceptuada; la decisión dice que un PNG sigue fallando). CI de #614 seguirá roja. Nuevo `DECISION_REQUIRED` para Pablo: (a) sumar `maestros/` a la excepción, o (b) sacar los maestros del repo (se regeneran con Blender, pero `generar.sh --desde-maestros` y el contrato los usan). No se amplió la excepción por mi cuenta.
- Peldaño: guard **TESTED** en repo sintético; CI del head sin verificar en verde (R0.M1 sigue BLOQUEADO por lo anterior).

# Reporte — R0-fix · arreglos del veredicto R0 (FAIL) de #614

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) (sección «R0-fix») · Rama: `claude/mkt-iconos-3d` (sin force, sin merge)
- Veredicto: `docs/trabajo/2026-12-05-marketplace-socios/veredictos/R0-614.md` en `origin/claude/mkt-rev-614`.
- Conteo: 8 microtareas L4F (7 HECHO, L4F.M8 A MEDIAS) + 8 R0 (6 HECHO, R0.M1 BLOQUEADO, R0.M8 A MEDIAS) = 13 / 16.
- Peldaño (regla 30): assets y script **VERIFIED_FUNCTIONAL + prueba visual** (render real con Blender 4.0.2, medidos con PIL, mirados en claro y oscuro). CI de #614: **FAIL** (guard). Flutter no se re-ejecutó en esta sesión (ver «No cubierto»).

## Completado (R0)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| R0.M2 | `generar.sh [muestras] [lado] [carpeta] [clave...]` y `exportar.py renders <carpeta> [clave...]` regeneran solo las claves pedidas | render de 5 claves + `git status --short`; `generar.sh --desde-maestros` | PASS · solo cambian las 20 rutas de las 5 claves; la derivación desde maestros queda byte a byte igual (`git status` vacío antes del render); clave inexistente → `claves desconocidas: ['nope']` |
| R0.M3 | Hallazgo 2: `moda_calzado` = remera + zapatilla. Sin el toro del cuello ni el gancho (ya no es asa de bolso); el escote se redondea dentro del contorno (desaparece la lengüeta); ribete de cuello `o700` apoyado en la cara frontal; franjas de manga en la cara frontal (`y=-0.31`, ahora visibles); zapatilla `g500` con suela `crema`, franjas y cordones («calzado») | `generar.sh 96 1600 … moda_calzado …` | PASS · `evidencia/r0-generar.log` (`Saved` ×5, `exit=0`, 15 m 23 s); 3 resoluciones: 3 824 / 8 510 / 13 384 B; tiras miradas (abajo) |
| R0.M4 | Hallazgo 3: piezas `ink` → `slate` en tecnologia (cuerpo y parlante), educacion_libreria (birrete), deportes (costuras), movilidad_repuestos (ruedas); regeneradas esas 4 | contraste de píxeles renderizados vs `roles.oscuro.bg` | PASS · zona más oscura (p10) antes → después: tecnologia 2,28 → 3,21 · educacion_libreria 2,36 → 3,03 · deportes 2,12 → 2,80 · movilidad_repuestos 2,15 → 2,76 (`evidencia/r0-contraste-tokens-pubspec.txt`) |
| R0.M5 | Hallazgo 4: la hoja oscura usa `roles.oscuro.bg` / `roles.oscuro.text` de `tokens.json` (son exactamente los valores que antes estaban como literal) | `grep -nE '0x[0-9A-Fa-f]{2}' exportar.py` | PASS · sin salida |
| R0.M6 | Hallazgo 5: pubspec sin cambio (el veredicto confirma que no hace falta; el ajuste del texto del contrato lo hace la orquestadora) | `git diff origin/dev...HEAD -- packages/diseno_flutter/pubspec.yaml` | PASS · una sola entrada `- assets/categorias/` |
| R0.M7 | Las 42 variantes: 14 `icono_clave` × 96/192/288, ≤ 60 KB, WebP RGBA, alfa [0,255], 4 esquinas transparentes, sin archivos extra | `python3 herramientas/iconos-3d/verificar.py .` (nuevo, versionado) | PASS · `PASS: 42  FAIL: 0  extra: []`, exit 0 (`evidencia/r0-pil.txt`) |

## A medias
### R0.M8 — Push, CI de #614 y comentario
- Qué anda: commits `9ae78245b` (script) y `922d9abd2` (re-render) empujados sin force; este reporte en un commit posterior; comentario en #614 con hallazgo → commit → evidencia.
- Qué no anda: CI sobre `922d9abd2` (run `47512793941`): «Detectar impacto del cambio» `failure` en `sin_capturas.sh` (56 archivos, exit 1); 14 jobs `skipped`; «Bóveda, seguridad, carriles y despliegue coherentes» `success` (`evidencia/r0-ci-922d9abd2.txt`). Clasificación (regla 80.4): no es `PRODUCT_BUG` ni `TEST_BUG` ni `ENVIRONMENT`: es la política del guard aplicada a assets de producto → decisión.
- Qué falta exactamente: lo de R0.M1 (decisión) y relanzar la CI de #614.
- Dónde quedó: rama `claude/mkt-iconos-3d`, árbol limpio.
### L4F.M8 — igual que antes (misma causa).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| R0.M1 | BLOQUEADO — `DECISION_REQUIRED` | Pablo / dueño de `scripts/ci/sin_capturas.sh` decide si los assets de un paquete y los maestros entran al allowlist (propuesta exacta del veredicto: `\|^packages/[^/]+/assets/\|^herramientas/iconos-3d/maestros/`), en un PR propio a `dev`. La orden de esta sesión prohíbe editar el guard. Se verificó lo que sí estaba en manos de L4: el PR no versiona ninguna captura ni hoja de contacto (las hojas van a `L4/evidencia/*.png`, ignoradas por `.gitignore:92`; los renders crudos a `.renders/`, ignorado). No hay ruta del allowlist que admita assets de un paquete Flutter sin romper el contrato; cambiarles la extensión o moverlos a `goldens/` sería burlar el guard. Regla 65: no falta un contrato ajeno que se pueda simular, falta una decisión de gobierno. |

## Evidencia (R0)
- `evidencia/r0-m1-sin-capturas.txt`: imágenes agregadas por carpeta (14 maestros + 14 + 14 + 14 WebP), `git check-ignore` de hojas y renders, `sin_capturas.sh origin/dev` → exit 1.
- `evidencia/r0-generar.log`: render Blender de las 5 claves, exit 0, pesos de los 15 WebP.
- `evidencia/r0-pil.txt`: las 42 variantes medidas con PIL, `PASS: 42  FAIL: 0`.
- `evidencia/r0-contraste-tokens-pubspec.txt`: contraste de tokens (ink 1,15:1 / slate 1,93:1 vs `oscuro.bg`) y de píxeles renderizados, `grep` sin `ink` ni literales, diff del pubspec, `git status` tras el render.
- `evidencia/r0-ci-922d9abd2.txt`: check-runs del head y log del job que falla.
- Inspección visual (miradas con Read, regenerables con `exportar.py`; los PNG no se versionan): antes, `moda_calzado` a 540 px en claro/oscuro se veía como cartera con asa y lengüeta en el escote. Después: tira de los maestros y de los WebP reales 3.0x y 1x→40 px de las 5 claves sobre `crema`, `oscuro.bg` y `oscuro.surface`: remera con ribete y franjas + zapatilla verde con suela clara; teléfono, birrete, costuras y ruedas con borde visible en oscuro; hoja oscura completa (14 a 200 y a 40 px) coherente: misma cámara, luz, margen y sombra.

## No cubierto
- **Flutter**: no se corrió `flutter test` en esta sesión (sin Flutter en el contenedor). R0 no toca `pubspec.yaml` ni ningún `.dart`, y las 15 rutas reemplazadas conservan nombre, formato y medidas (R0.M7). La CI de Flutter sigue sin correr (job `skipped` por el guard).
- Las 9 claves no afectadas no se re-renderizaron (bytes intactos).
- El contraste de tokens de slate contra `oscuro.surface` es 1,69:1; el ícono no es la única fuente de información (el carrusel muestra el nombre), como dice el veredicto.

## Desvíos del plan
- R0.M4: el CA decía «contraste del token slate vs `roles.oscuro.bg` ≥ 2:1»; medido, el token da 1,93:1 (el 2,01:1 del veredicto es contra `n950`, no contra el fondo real de la app). Se corrigió el CA para medir lo que ve la persona, los píxeles renderizados con luz, y ahí da 2,76–3,21:1. No se subió la luz `contra` (la otra opción del veredicto) porque obligaba a re-renderizar las 14 y cambiar el look de las 9 que no tenían el problema.
- R0.M3: además del arreglo exacto del veredicto, el escote se redondea con el contorno entero (`redondear(remera + cuello)`): la lengüeta salía de redondear la remera sola, que filetea el lado recto del cuello. El ribete es una banda que sigue el escote en lugar del `toro(0.3, …)` propuesto, porque el toro sobresalía del borde superior (z 2,25 > 2,15).

## Riesgos residuales
- Mientras no se decida R0.M1, #614 no puede mergear y ningún job de Flutter valida el paquete en CI.

## Decisiones y ambigüedades
- Hallazgo 1 escalado como `DECISION_REQUIRED` (confirmar con Pablo).
- A1 (las 14 claves, PROPUESTA) sigue abierta.

---

# Reporte — L4-fix · Íconos 3D al «Contrato de assets» (H1.S1.M4)

> Avance de L4-fix (antes de R0): 7 / 8. CI de #614 sigue en ROJO por `scripts/ci/sin_capturas.sh` (56 `.png/.webp` fuera de su allowlist): es política del guard, fuera de la lista L4; decide Pablo. `flutter test` completo: 231 verdes y 16 rojos PREEXISTENTES en `test/capturas` (los mismos 16 en `origin/dev`); las suites que corre la CI, 231/231 verde.**

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-iconos-3d` (PR #614, sin merge)
- Contrato que manda: «Contrato de assets de los íconos 3D» y bloque L4 de `LOTES-OLA-1.md` (`origin/claude/marketplace-ola1-plan`).
- Peldaño de evidencia: **TESTED** para los assets (bucle `identify` del DoD + test Flutter que resuelve las 14 claves en 1x/2x/3x desde el bundle real del paquete). No `VERIFIED` en app: ningún widget los consume todavía (eso es L3/H1.S5.M1).
- Trabajo anterior de la rama (render original, revisión de las formas): [evidencia/anterior-REPORTE.md](./evidencia/anterior-REPORTE.md).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| L4F.M1 | `modelar.py`/`exportar.py`/`generar.sh` usan las 14 `icono_clave` del contrato | `python3` (ast) compara `ICONOS` con la lista del contrato | PASS · `iguales True` |
| L4F.M2 | 14 maestros 1080×1080 RGBA en `herramientas/iconos-3d/maestros/<clave>.png`, contenido intacto | `identify` + `sha256sum` antes/después | PASS · `evidencia/identify.txt` (14 × `1080x1080 srgba`; sha256 idénticos 14/14) |
| L4F.M3 | 42 WebP regenerados desde el maestro en la ruta del contrato | bucle `identify` del bloque L4 | PASS · `evidencia/identify.txt`: 42 `PASS`, `FAIL: 0`; el más pesado `3.0x/almacen.webp` 15 638 B (tope 61 440) |
| L4F.M4 | `assets/categorias/` contiene solo los 42 WebP (sin `<codigo>/`, `fuente/` ni `LICENCIA.md`); procedencia en `herramientas/iconos-3d/PROCEDENCIA.md` | `find packages/diseno_flutter/assets/categorias -type f \| wc -l` | PASS · `42` |
| L4F.M5 | `pubspec.yaml` declara una sola entrada `- assets/categorias/` | `flutter test test/unidad test/widget test/goldens test/a11y` | PASS · `evidencia/flutter-test-suites-ci.txt` (`+231: All tests passed!`, exit 0). DoD corregido, ver «Desvíos» |
| L4F.M6 | Flutter resuelve `AssetImage('assets/categorias/<clave>.webp', package: 'aportaya_diseno')` a 96/192/288 px para las 14 claves, ≤ 60 KB, y el manifiesto tiene 14 entradas `.webp` con variantes {1x, 2x, 3x} | `flutter test test/assets_categorias_test.dart` (paquete temporal, fuente en `verificar_assets_test.dart.txt`) | PASS · `evidencia/flutter-test-assets.txt` (`+43: All tests passed!`) |
| L4F.M7 | Hojas de contacto claro/oscuro regeneradas desde los maestros y miradas, más una tira de los WebP 1x reales sobre los dos fondos | inspección (abajo) | PASS · PNG en `evidencia/hoja-{claro,oscuro}.png` (ignorados por `.gitignore`, no se versionan) |

## A medias
### L4F.M8 — Push, CI de #614 y comentario
- Qué anda: commits empujados sin force a `claude/mkt-iconos-3d`; comentario final en #614 con SHAs y evidencia.
- Qué no anda: el job `Detectar impacto del cambio` falla en `bash scripts/ci/sin_capturas.sh`. Reproducido local: «el cambio agrega 56 captura(s)», exit 1 (`evidencia/sin-capturas.txt`). Son los 42 WebP del contrato y los 14 maestros que el contrato pide en `herramientas/iconos-3d/`. El resto de los jobs depende de ese y queda en *skipped*.
- Qué falta exactamente: que el dueño del guard sume a `ALLOWLIST` de `scripts/ci/sin_capturas.sh` `|^packages/diseno_flutter/assets/categorias/|^herramientas/iconos-3d/maestros/` (o, si no se quieren maestros en git, solo la primera y sacar `maestros/` del repo: se regeneran con Blender). L4 no puede tocar `scripts/ci/` (regla de reparto de LOTES-OLA-1).
- Dónde quedó: rama `claude/mkt-iconos-3d`, compila, suites de la CI de `diseno_flutter` en verde en local.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| — | ninguna | — |

## Evidencia
- `evidencia/identify.txt` — bucle `identify` literal del DoD (42 líneas), chequeo de lado y tope por archivo, `find` = 42, `identify` de los 14 maestros.
- `evidencia/regenerar-desde-maestros.log` — `generar.sh --desde-maestros`, exit 0.
- `evidencia/flutter-test.txt` — `flutter test` completo del paquete: `00:42 +231 -16: Some tests failed.`; los 16 son de `test/capturas/catalogo_capturas_test.dart`.
- `evidencia/flutter-test-capturas-linea-base.txt` — los mismos 16 rojos en un worktree de `origin/dev` @ `ee240a5be`, sin el cambio de L4: `00:07 +0 -16`.
- `evidencia/flutter-test-suites-ci.txt` — `test/unidad test/widget test/goldens test/a11y`: `+231: All tests passed!`.
- `evidencia/flutter-test-assets.txt` — resolución de las 14 claves × 3 densidades + manifiesto: `+43: All tests passed!`.
- `evidencia/sin-capturas.txt` — el guard en local, exit 1, 56 archivos.
- `evidencia/anterior-*` — plan, reporte, log de render e identify del trabajo anterior de esta rama (movidos desde `evidencia/l4-*`).

```text
$ for c in almacen ... servicios; do for d in "" 2.0x/ 3.0x/; do identify -format "%f %wx%h %b\n" packages/diseno_flutter/assets/categorias/${d}$c.webp; done; done
almacen.webp 96x96 4078B
almacen.webp 192x192 9444B
almacen.webp 288x288 15638B
tecnologia.webp 96x96 2806B
... (42 líneas, todas 96/192/288, ver identify.txt)
FAIL: 0
```

### Revisión de las hojas (miradas)
- Los 14 con la clave nueva debajo, en el orden de la semilla (10 → 140). Misma cámara, luz, material y margen; la familia se lee igual que en el render original (las formas no cambiaron: los maestros son byte a byte los mismos).
- Tira de los WebP 1x reales (96 px) sobre `crema` y sobre `#07130D`: bordes de alfa limpios, sin halo blanco ni negro, sombra de contacto suave en claro; en oscuro la sombra casi no se ve, lo que no molesta.
- A 40 px se siguen reconociendo los 14; los más flojos siguen siendo `tecnologia` (teléfono angosto; en oscuro el cuerpo `ink` se funde y la silueta la da la pantalla), `belleza_cuidado` (piezas finas) y la pesa de `deportes`. `servicios` (engranaje + tilde) sigue abierto como decisión de Pablo.

## No cubierto
- El carrusel real en la app (3 viewports × 2 temas): es de L3 (H1.S5.M1).
- Re-render con Blender: no hay Blender en este contenedor; los WebP se derivaron del maestro (lo pedido). El camino `generar.sh` con Blender solo se revisó por lectura y por `ast` (claves); no se ejecutó en esta sesión.
- La CI de #614 más allá del job de impacto: el resto queda *skipped* mientras el guard falle.

## Desvíos del plan
- L4F.M5: el DoD decía `flutter test` → `All tests passed!`. El `flutter test` completo no puede dar verde en ningún clon: `test/capturas` compara contra PNG que el `.gitignore` excluye («NO son goldens de comparación», se generan con `--update-goldens`). Se corrigió el DoD a las suites que corre la CI más la línea base en `origin/dev` que demuestra que los 16 rojos son preexistentes y ajenos. No se generaron esas capturas para forzar el verde.
- Para correr Flutter se instaló Flutter 3.44.8 (la versión fijada en `ci.yml`) en `/opt/flutter` y se generó `lib/tokens/tokens.dart` como hace el script `build` del paquete (archivo ignorado por git).
- Los `docs/trabajo/2026-12-05-marketplace-socios/evidencia/l4-*` que había agregado esta misma rama se movieron a `L4/evidencia/anterior-*`: la carpeta `evidencia/` compartida vuelve al estado de la base. No se tocó ningún archivo preexistente fuera de la lista L4.

## Riesgos residuales
- 14 maestros PNG (~11 MB) versionados sin LFS; si el guard no los admite, la alternativa es sacarlos del repo y depender de Blender para regenerar.
- `blocker_gate.py` puede seguir marcando `H9.S1.M5 [BLOQUEADO]` de otro trabajo (`2026-12-04-corr-b-alta`): fuera del alcance.

## Decisiones y ambigüedades
- A1 (lista de 14 categorías): PROPUESTA hasta el OK de **Pablo**; se usaron las claves del contrato tal cual.
- Allowlist de `sin_capturas.sh` para los assets de producto y los maestros: decide **Pablo** (dueño del guard).
- Metáfora de `servicios`: decide **Pablo**.
- `pubspec.yaml` declara solo `- assets/categorias/`: Flutter toma las variantes de `2.0x/` y `3.0x/` sin declararlas (lo demuestra el test del manifiesto: variantes {1x, 2x, 3x} para las 14).
