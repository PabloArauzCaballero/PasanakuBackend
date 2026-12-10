> **AVANCE: 7 / 9 — 77,8 %.** (plan de esta sesión; en el plan de fondo del rediseño: 111 / 126 microtareas HECHO, 88,1 %, según `python3 .claude/hooks/plan_status.py`)

# Reporte — dec6 rediseño bancario, filas abiertas de H5, H7, H8 y H9

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Plan de fondo: [2026-10-21-rediseno-bancario/PLAN.md](../2026-10-21-rediseno-bancario/PLAN.md) · Rama: `claude/dec6-rediseno-resto-20261210` (desde `origin/pablo/tren-20261209` + merge de `dec5-rediseno` + merge de `origin/dev`)
- Peldaño de evidencia, por área: **app móvil y diseño: `VERIFIED_FUNCTIONAL_ONLY`→ con prueba visual real (capturas miradas) en Linux; no hay dispositivo.** Web y backoffice: `VERIFIED` contra el simulado (doble declarado). Microcopy: `TESTED`. Galería: `WRITTEN`/publicada, sin abrirla en un teléfono. El peldaño del trabajo es el más bajo de las áreas en alcance: **`TESTED` con prueba visual** (no se declara «cerrado»: quedan 2 filas por dispositivo).
- Entorno: Flutter 3.44.8 / Dart 3.12.2 clonado desde la tag; `yarn` 4.18 por corepack; Docker con `sudo dockerd` y `postgres:16` de `mirror.gcr.io/library` solo para `generateJooq`.

## Completado
| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Entorno + línea base | `flutter analyze` (apps/movil) | «No issues found!» · `evidencia/h1-m1-analyze.txt` |
| H8.S2.M2 | Peor caso de las 57 pantallas con datos: 342 capturas, 0 excepciones; hallazgo corregido (píldora de estado cortada con «…») | `flutter test test/capturas/rediseno/capturas_test.dart --update-goldens --dart-define=FASE=dec6 --dart-define=ESTADOS=peorCaso` + `chip_estado_largo_test` | `+342: All tests passed!` · 7 pruebas verdes (rojo antes) · `evidencia/h8-s2-m2-peor-caso.txt` |
| H8.S1.M4 | 64 goldens mirados uno por uno; 2 defectos corregidos (lámina ASO con aviso de error, cinta DEBUG) | `flutter test test/goldens/h7_aso_laminas_test.dart test/goldens/h7_s2_m3_mi_turno_hoja_test.dart --update-goldens` | `+18: All tests passed!` · `evidencia/revision-goldens.md` |
| H8.S3.M1 | Recorrido web real 3 viewports × 2 temas | `node herramientas/recorrer_web.cjs dec6 <w> <h> <tema>` ×6 | 6 × `exit=0`, 0 errores de consola · `evidencia/h8-s3-m1-recorrido-web.txt` |
| H8.S3.M2 | Backoffice real con tokens compartidos, sin roturas | `npx playwright test e2e/tableros-por-rol.e2e.ts e2e/shell.e2e.ts` | `19 passed` · `evidencia/h8-s3-m2-backoffice.txt` |
| H8.S2.M3 | Rúbrica final por flujo (10 flujos) con capturas; 5 hallazgos corregidos con prueba | `python3 scripts/verificar_frontend.py movil\|diseno`; suites | sin FALLA; diseño `+527`, app `+2310 ~1` · `evidencia/revision-final.md` |
| H7.S1.M1 | **Decisión autónoma:** 3 errores con pista (AP-CU13-01, AP-CU21-04, AP-CU69-04) | `flutter test test/unidad/errores_con_pista_test.dart …` | 26 pruebas verdes · `evidencia/textos-antes-despues.md` |
| H1.S1.M9 | Cierre: merge `origin/dev`, gates a mano, un PR a `dev` | ver `evidencia/gates-antes-del-pr.txt` | `testBarrido spotlessApply` BUILD SUCCESSFUL; `verificar_criterios`, `verificar_matriz_negativa` rc=0; generadores sin diff |

## A medias
### H5.S3.M1 — perfil de rendimiento de Inicio (`fixing-motion-performance`)
- Qué anda: `RepaintBoundary` en héroe y barra; el doble declarado del costo por cuadro (`test/rendimiento/costo_por_cuadro_test.dart`, correcto/límite/inválido) corre dentro de la suite completa de la app en verde (`evidencia/h8-movil-suite.txt`).
- Qué no anda: nada roto.
- Qué falta exactamente: `flutter run --profile` en el iPhone (cuadros > 16 ms, rasterizado, gama baja). Exige dispositivo; es una de las excepciones permitidas. El doble no lo sustituye.
- Dónde quedó: `claude/dec6-rediseno-resto-20261210`, compila.

### H9.S1.M1 — galería final
- Qué anda: galería publicada como artifact privado https://claude.ai/artifact/8vSBWto39ERKVmxRJGLygf: 57 pantallas × claro/oscuro, peor caso, vacío y error de las principales, recorrido web, 3 tableros del backoffice y 6 láminas de tienda. Probada una vez en local a 412 y 1180 px: 0 errores de consola y sin scroll horizontal (se corrigió un desborde de las miniaturas al mirarla).
- Qué no anda: no se abrió en un teléfono ni en el visor de claude.ai; es privada, solo la abre quien Pablo habilite.
- Qué falta exactamente: compartirla desde Compartir y abrirla en un celular (el CA «el enlace abre en el celular» exige una persona).
- Dónde quedó: artifact publicado; las fuentes de la galería están en el scratchpad de la sesión y no se versionan (las capturas no se versionan: `sin_capturas.sh`).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| (ninguna fila de esta sesión en TODO) | — | — |

## Evidencia
Índice en `docs/trabajo/2026-12-10-dec6-rediseno-resto/evidencia/` y `docs/trabajo/2026-10-21-rediseno-bancario/evidencia/` (`revision-final.md`, `revision-goldens.md`, `textos-antes-despues.md`).
```text
$ flutter analyze (apps/movil)                         → No issues found!
$ flutter test -j 2 (apps/movil, completa)             → +2310 ~1: All tests passed!   (el ~1 ya existía)
$ flutter test test/a11y test/goldens test/unidad test/widget (diseno_flutter) → +527: All tests passed!
$ matriz de capturas completa (FASE=dec6)              → +1734: All tests passed!  (registro.tsv: 0 excepciones)
$ ./gradlew testBarrido spotlessApply                  → BUILD SUCCESSFUL in 2m 26s
```

## No cubierto
- Dispositivo real: hápticos, cámara, biometría, rendimiento (H5.S3.M1) y abrir la galería en un teléfono (H9.S1.M1).
- Las 1.734 capturas no se miraron una por una (se miraron 57 pantallas en 360 dp claro, 32 en oscuro, 24 pantallas × 3 estados y los 64 goldens); 412 y 600 dp se validaron por el registro sin excepciones.
- Backoffice: 12 de 52 capturas y solo los tableros; las demás secciones no se fotografiaron y las suites `visual-*.e2e.ts` no se corrieron.
- No se midió contraste con una herramienta nueva: se usan `test/a11y` y la mirada.
- Datos reales: todo es sintético o del contrato; los ejemplos «adverso» del contrato son valores generados con el nombre del campo.

## Desvíos del plan
- El checkout principal tenía `gradlew.bat` modificado (CRLF) y no se podía cambiar de rama sin descartarlo: se trabajó en un `git worktree` (`/home/user/wt-dec6`), sin tocar el archivo.
- `bd:aplicar` intenta levantar todo el stack (imágenes que el entorno no tiene): se levantó solo `postgres` y se aplicó `sql/aplicar.sql` con el mismo `psql` que usa la tarea, solo para que `generateJooq` pudiera correr `testBarrido`.
- Hallazgos de dec5 que no eran míos pero ponían el gate de frontend en rojo (literal de color en `desvanecido_inferior.dart`, `organismos_crear_grupo.dart` de 246 líneas) se corrigieron porque el gate es condición de cierre.
- Una regresión propia (el chip envuelto desbordaba 7 px el carrusel de alto fijo de Inicio) la halló la suite completa y se corrigió con `ChipEstado.unaLinea` antes del PR.

## Riesgos residuales
- `ChipEstado` ahora envuelve por defecto: cualquier contenedor de alto fijo que ponga un estado largo puede desbordar. Hoy solo el carrusel de Inicio lo era y usa `unaLinea`. La suite y la matriz de peor caso no encontraron otro.
- Los goldens se generan solo en Linux con Flutter 3.44.8; en otra plataforma fallarán.

## Decisiones y ambigüedades
- **H7.S1.M1 — a confirmar con Pablo:** (1) se aplicaron las tres pistas con la opción recomendada; (2) el CA «≥ 1 mejora por pantalla» se interpretó como «ninguna pantalla con patrón prohibido y ningún error sin pista»; (3) AP-CU69-04 no lleva plazo (parámetro sin fuente, regla 97.5.4): confirmar la política real de reenvío con negocio.
- Los ejemplos `vacio` de grupos/aportes traen «Con deuda vigente» con «Bs 0,00»: confirmar con el dueño del contrato si es el ejemplo deseado.
