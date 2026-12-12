> **AVANCE: 7 / 8 — 87,5 %.** (microtareas de este plan; el plan de fondo del rediseño queda en 3669 / 3997.)

# Reporte — dec6 rediseño bancario H6 (filas abiertas)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-rediseno-h6-20261210`
- Peldaño de evidencia: **TESTED** para todo lo de la app (pruebas dirigidas + suites completas en verde) con **prueba visual mirada** (72 capturas, ver `revision-capturas.md`); lo que corre contra dobles queda declarado. No se llega a REGRESSION_VERIFIED por el gate `testBarrido` (ver No cubierto).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Baseline: analyze limpio y pruebas de dec5 en verde | `flutter analyze --no-pub --fatal-infos` | «No issues found!» · 66 pruebas dirigidas verdes (`evidencia/h6-pruebas-dirigidas.txt`) |
| H1.S1.M2 | H6.S2.M3 y S2.M7 cerradas | pruebas dirigidas + capturas miradas | PASS |
| H1.S1.M3 | H6.S2.M8 traspaso lado a lado | `flutter test test/pasanaku/tarjeta_de_cesion_lado_a_lado_test.dart` | 4 PASS |
| H1.S1.M4 | H6.S3.M3 (biometría descartada) y S3.M4 (sin diferir campos) con supuesto | PLAN de fondo | registrado |
| H1.S1.M5 | H6.S4.M3 baja propia **contra doble** | `flutter test test/widget/pantalla_baja_test.dart` | 6 PASS |
| H1.S1.M6 | H6.S2.M6 libro del grupo **contra doble** | `flutter test test/pasanaku/libro_del_grupo_test.dart` | 5 PASS |
| H1.S1.M7 | H6.S1.M3 y H6.S2.M9 cerradas contra el doble existente | PLAN de fondo | registrado |

Suites: `flutter test` de `apps/movil` completa → exit 0; `packages/diseno_flutter` `test/unidad test/widget`, `test/goldens`, `test/a11y` → exit 0 (el `flutter test` sin filtro del paquete falla en generadores de capturas que no tienen archivo base: es lo que el CI no corre).

## A medias
### H1.S1.M8 — Cierre
- Qué anda: merge de `origin/dev` limpio, `verificar_frontend.py movil` OK, `verificar_criterios.py` sin divergencias, `verificar_matriz_negativa.py` corre, `catalogo_de_datos.py --escribir` sin diff, `spotlessApply` OK sin diff.
- Qué no anda: `./gradlew testBarrido` falla con `Connection to 127.0.0.1:5433 refused` (jOOQ necesita Postgres). Clase ENVIRONMENT.
- Qué falta exactamente: correrlo con Postgres arriba (CI). El diff de esta sesión no toca Java ni SQL.
- Dónde quedó: rama empujada, compila y analiza limpio.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H6.S2.M10 | A MEDIAS | teléfono real con cámara (marco sobre cámara) |
| H6.S3.M5 | A MEDIAS | teléfono real (marco de guía sobre cámara) |
| H6.S4.M6 | A MEDIAS | Xcode/Android: splash nativo, biometría real |

## Evidencia
`evidencia/h6-pruebas-dirigidas.txt`, `evidencia/h6-verificar-frontend.txt`, `revision-capturas.md`, capturas en `evidencia/capturas/` (no versionadas).

## No cubierto
- `testBarrido` (ver arriba). Goldens: no se regeneraron los de otras pantallas.
- Todo lo de **libro del grupo, baja propia, desglose del cobro y cuenta de retiro corrió contra DOBLES**; ningún servicio real lo publica todavía (dueños: contabilidad/transparencia, identidad, aportes, nucleo-financiero). El revelado animado se verificó por prueba, no por video. Nada en teléfono real ni lector de pantalla.

## Desvíos del plan
Se extrajeron `AccionesDeCrearGrupo` (dec5, 246 → 196 líneas) y `EntranteDeLaCesion` para pasar el gate de 200 líneas. Entorno: se instaló Flutter 3.44.8 y se generaron tokens/clientes (gitignored).

## Riesgos residuales
Cerrar filas «contra doble» puede leerse como completas: el PLAN de fondo dice en cada una qué falta contra lo real.

## Decisiones y ambigüedades (a confirmar con Pablo)
1. S3.M3: no guardar credencial biométrica; la biometría solo en el candado.
2. S3.M4: no diferir/fusionar campos del registro (Cumplimiento decide).
3. S4.M3: condición de baja = sin saldo y sin cupos activos.
4. S1.M3: destino del retiro = cuenta de cobro CU-18.
5. S2.M6: el pozo lo entrega el dueño del mayor ya resuelto (no se suma en la app).
