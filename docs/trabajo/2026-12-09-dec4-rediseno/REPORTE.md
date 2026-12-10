> **AVANCE: 105 / 126 — 83,3 %.** (`plan_status.py`, plan 2026-10-21-rediseno-bancario; `A MEDIAS` cuenta como no hecha. Al inicio de la sesión, tras mergear dec3: 102/126.)

# Reporte — dec4 rediseño bancario

- Fecha: 2026-12-09 · Rama: `claude/dec4-rediseno-20261209` · Plan: [PLAN.md](./PLAN.md)
- Peldaño de evidencia: TESTED en la suite completa (app +2292, diseño +496); VERIFIED visual en las pantallas cerradas (capturas miradas, locales: el repo no versiona PNG de evidencia).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| merge | dec3-a, b2 y c mergeados (conflictos de goldens, `encabezado_de_saldo`, registro, REPORTE resueltos; el PLAN sin conflicto) | `flutter analyze` ambos paquetes | «No issues found» |
| H6.S2.M4 | «Invitar al grupo» con capturas 3 vp × 2 temas | `scripts/test_capturas.sh … h6_dec4_capturas_test.dart` | PASS, [evidencia](./evidencia/h6-s2-m4-invitar-capturas.txt) |
| H6.S3.M2 | Punto del tour con resorte | `flutter test test/widget/barra_de_puntos_resorte_test.dart` | +3, mutante probado |
| H6.S4.M2 | Identidad sin Card/ListTile crudos | grep + capturas | PASS |
| (suite) | Suite completa tras el merge | `flutter test -j 2` (app) / test a11y goldens unidad widget (diseño) | +2292 / +496, 0 fallos |

## A medias
### H6.S3.M5 — cámara, pautas, prueba de vida
- Qué anda: estados de permiso y pautas en marca; corregido «Buscando tu cara…» con permiso denegado (test rojo → verde).
- Qué no anda: nada roto.
- Qué falta: marco de guía sobre cámara real (teléfono).
- Dónde quedó: rama dec4, compila.
### H6.S4.M3 — baja
- Qué anda: pantalla sobria con hoja de confirmación. Qué no anda: «Confirmar baja» solo cierra la hoja; no hay operación de baja propia en identidad. Falta: CU-09 en identidad y decisión de negocio sobre saldo/cupos. Dónde quedó: sin cambios de código.
### H6.S4.M6 — candado, splash, errores de sistema
- Anda: configuración inválida y bloqueo de plataforma con marca, tema claro/oscuro y referencia; candado ya tenía marca y huella/PIN. Falta: splash nativo (dispositivo/Xcode). Dónde quedó: compila, 6 tests nuevos.
### H8.S1.M4 — goldens
- Anda: 64 PNG regenerados en Linux, 21 miradas antes/ahora. Falta: mirar los 43 restantes. Ver [evidencia](./evidencia/h8-s1-m4-goldens.txt).
### Filas A MEDIAS previas (sin cambios)
H5.S3.M1, H6.S1.M3, H6.S2.M3/M6/M7/M8/M9/M10, H6.S3.M3/M4, H7.S1.M1: siguen como en el PLAN; las que dependen de Pablo (`DECISION_REQUIRED`) o de dispositivo no se tocaron.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H8.S2.M2 | TODO | peor caso de todas las pantallas; sesión dedicada |
| H8.S2.M3 | TODO | rúbrica final; depende de cerrar las filas de arriba |
| H8.S3.M1 | TODO | recorrido web real con Playwright: requiere pila completa levantada (Docker) |
| H8.S3.M2 | TODO | capturas del backoffice afectado por tokens |
| H6.S3.M5… | ver arriba | |

## Evidencia
Carpeta [evidencia/](./evidencia/). Comandos y salidas literales recortadas en cada `.txt`.

## No cubierto
Dispositivo real (cámara, resorte, splash, hoja de compartir), Gradle `testBarrido` y `spotlessApply` (no se tocó Java/Kotlin: sin superficie), perfil de rendimiento, Playwright web.

## Desvíos del plan
Capturas locales y no en `evidencia/` versionada: `.gitignore` y `scripts/ci/sin_capturas.sh` prohíben PNG nuevos. `test_capturas.sh` corre todo `test/capturas`; se filtró con `--plain-name`.

## Riesgos residuales
Goldens regenerados en bloque (43 sin mirar uno a uno). `foto_de_perfil_editable.dart` usa ListTile crudo (fuera de alcance). Tests de `test/capturas` fallan en dev y aquí por falta de cuadros generados (ENVIRONMENT, no gate).

## Decisiones y ambigüedades
- Test `error_alta_desplazamiento`: umbral absoluto 300 → relativo al scroll (<200 px): TEST_BUG por cabecera nueva; más estricto que antes. Confirmar con quien mantiene el alta.
- Baja de cuenta sin backend: confirmar con Pablo/identidad (CU-09). Sin D de D1–D32 aplicable a estas filas.
