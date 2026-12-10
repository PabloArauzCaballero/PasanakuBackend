> **AVANCE: 5 / 5 — 100,0 %** (plan dec7). En los planes de fondo quedan abiertas 5 filas del rediseño (H5.S3.M1, H6.S2.M10, H6.S3.M5, H6.S4.M6, H9.S1.M1) y 2 de dec5 (H1.S1.M3 pasó a HECHO; H1.S1.M8 sigue A MEDIAS): todas exigen un iPhone/teléfono o una persona.

# Reporte — dec7 rediseño bancario (unificación dec5 + dec6)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec7-rediseno-20261210` (desde `origin/pablo/tren2-20261210`)
- Peldaño de evidencia: **TESTED** para la app (suite completa en verde) y **VERIFIED_FUNCTIONAL_ONLY → con prueba visual** para «Crear grupo» (capturas de 3 anchos × 2 temas miradas, en el arnés de test; no en dispositivo). No es `REGRESSION_VERIFIED` del producto completo: no se corrieron los servicios Java salvo `testBarrido`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `dec6-rediseno-h6` y `dec6-rediseno-resto` mergeados sobre tren2; conflictos resueltos (`organismos_crear_grupo.dart`, `desvanecido_inferior.dart`, `PLAN.md`, `revision-final.md`) | `flutter analyze` (apps/movil) | «No issues found!» |
| H1.S1.M2 | «Crear grupo» unificado: pasos de dec5 (`pasos_crear_grupo.dart`) + pie de dec6 (`acciones_de_crear_grupo.dart`); eliminado el pie duplicado `crear_grupo_pie.dart` | `flutter test` de `pantalla_crear_grupo`, `crear_grupo_plan`, `crear_grupo_etapa`, `h6_dec5_capturas`, `ejec3_capturas` | 23 en verde; 18 capturas (3 pasos × 360/412/768 × claro/oscuro) miradas: sin cortes, barra de pasos, vista previa, monto y pie anclado correctos, ambos temas |
| H1.S1.M3 | Suite completa de la app y del paquete de diseño | `flutter test -j 1` (app) · `flutter test test/unidad test/widget`, `test/a11y`, `test/goldens` (diseño) | app `+2324 ~1: All tests passed!`; diseño +455, +16, +56 (`evidencia/movil-suite.txt`, `evidencia/diseno-suite.txt`) |
| H1.S1.M4 | Filas del rediseño: las cerrables ya estaban cerradas por dec5/dec6; las restantes declaradas con motivo; dec5 H1.S1.M3 pasa a HECHO (tests del traspaso en la suite) | `python .claude/hooks/plan_status.py` | ver PLAN |
| H1.S1.M5 | Gates + `origin/dev` mergeado | `verificar_criterios.py`, `verificar_matriz_negativa.py`, `catalogo_de_datos.py --escribir`, `spotlessApply`, `generateOpenApiClients`, `testBarrido` | criterios: «Sin divergencias»; matriz exit 0; catálogo, spotless y generadores sin diff; `testBarrido` exit 0 (`evidencia/testBarrido.txt`) |

## A medias
### H5.S3.M1 — perfil de rendimiento · H6.S2.M10 / H6.S3.M5 — marco sobre cámara real · H6.S4.M6 — splash nativo y biometría · H9.S1.M1 — galería
- Qué anda: todo lo verificable en Linux (doble del perfil por cuadro, estados de permiso, tema de sistema, galería final privada publicada por dec6).
- Qué no anda: nada roto.
- Qué falta exactamente: `flutter run --profile` en el iPhone de Pablo; marco de guía sobre la cámara real; splash nativo y biometría reales; compartir la galería y abrirla en un teléfono. Todo exige dispositivo o persona (no hay doble que lo sustituya).
- Dónde quedó: esta rama; compila y pasa la suite.

## Pendiente
Ninguno propio. (H1.S1.M8 de dec5 sigue A MEDIAS por la persona que comparte la galería.)

## Evidencia
```text
flutter analyze            → No issues found!
flutter test (app, -j 1)   → 09:35 +2324 ~1: All tests passed!
diseño unidad+widget/a11y/goldens → +455 / +16 / +56 All tests passed!
python3 scripts/verificar_criterios.py → Sin divergencias entre la boveda y el codigo.
./gradlew testBarrido → exit 0
```
Archivos en `evidencia/`. Las capturas PNG no se versionan (`scripts/ci/sin_capturas.sh`); se generaron con `--update-goldens` sobre `test/capturas/rediseno/h6_dec5_capturas_test.dart`.

## No cubierto
- Dispositivo real (iPhone/Android), cámara, splash nativo, biometría.
- Suites Java de los servicios y goldens de la app fuera de la suite (sí corrieron dentro de `flutter test`).
- Los 60 tests de `packages/diseno_flutter/test/capturas` fallan si se corren sin `--update-goldens` (son generadores de capturas, no comparan); no se corren en el CI.

## Desvíos del plan
- Flutter 3.44.8 no estaba instalado: se descargó a un directorio temporal; los tokens Dart y los clientes Dart se generaron localmente (están en `.gitignore`).
- Docker: Postgres 16 local (imagen de `mirror.gcr.io`) para que `generateJooq` pudiera correr `testBarrido`.
- El primer merge se disparó por error sobre `main` desacoplado; se abortó y se rehizo sobre la rama correcta (sin efecto en el repositorio).

## Riesgos residuales
- Las dos reescrituras de «Crear grupo» eran equivalentes en UX; se conservó una sola decomposición. Si dec5/dec6 se mergean por separado a `dev`, repetirá el conflicto.

## Decisiones y ambigüedades (a confirmar con Pablo)
1. De tres extracciones del pie de crear grupo se conserva `AccionesDeCrearGrupo`; se elimina `PieDelAsistenteDeGrupo`.
2. `DesvanecidoInferior` conserva el token en vez del literal.
3. `revision-final.md` (dec5) y `revision-final-dec6.md` se conservan ambas.
