> **AVANCE: 5 / 5 — 100 %.**

# Reporte — El CI del frontend en partes, sin perder una prueba (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h9`, desde `dev` (`ebbd719f3`); reemplaza a #1093
- Peldaño de evidencia alcanzado: `TESTED` en local y en GitHub ([corrida 51779760176](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/51779760176)), salvo iOS, que seguía en curso

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las tres partes terminan en verde, cada una con su mock y su servidor | `correr_e2e_backoffice.sh 1`, `2` y `3` | 6, 369 y 289 pruebas; 0 rojas |
| H1.S1.M2 | Suman la suite entera, prueba por prueba | `sumar_e2e.py` sobre las tres | 664 de 664; con una quitada, rojo y con su nombre |
| H1.S1.M3 | La app se prueba una vez por corrida, no dos | `paquetes_de_f2.sh` | solo la app queda fuera de f2 y f3 |
| H1.S1.M4 | Un cliente Dart sin su código generado da rojo | `clientes_dart_completos.py --self-test` | verde |
| H1.S1.M5 | El flujo es válido | `actionlint` | sin errores nuevos; queda el aviso anterior por la etiqueta `ios-sim-mac` |

## Lo medido, en la corrida 51762294649
| Paso | Minutos |
|---|---|
| f0d, clientes Dart (se repetía en cuatro trabajos) | 9 |
| f2, con las pruebas de la app adentro | 8,5 |
| Las mismas pruebas de la app, otra vez | 5,5 |
| f6, E2E del backoffice | 27,5 |
| El trabajo entero | 58 |

`barrido-3x2` ocupa 10 de los 27,5 minutos y Playwright reparte por archivo: por eso va solo. En el CI medido, las partes suman
594, 571 y 412 segundos de pruebas.

**Medido en la corrida 51779760176, sin caché:** de los clientes Dart al control obligatorio, 24 minutos (11:58 a 12:22), en
lugar de 58. Las tres partes de los E2E: 10 a 12 minutos cada una. «Los cinco corredores» (38 minutos)
deja de esperar a «Formato» (10), del que no usa nada. «Formato» sigue siendo obligatorio.

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
```text
parte 1: 6 passed (10.0m) · parte 2: 369 passed (9.8m) · parte 3: 289 passed (7.6m)
suma 664 · lista de Playwright 664
OK · corrio la suite entera, una vez cada prueba
con una prueba quitada:
suma 663 · lista de Playwright 664
no corrio en ninguna parte: autenticador-obligatorio.e2e.ts › SUPER_ADMIN: clave, correo y autenticador…
```
La corrida de antes también tenía 664. Los clientes Dart generados dos veces por separado dan el mismo contenido, así que la
clave de la caché es estable.

- Artifact de capturas: `backoffice-capturas-<sha>-parte-<n>`, uno por parte, en la corrida 51779760176.

## No cubierto
- La corrida 51779760176 es del mismo cambio encima de #1069, no de esta rama.
- El acierto de la caché: se ve en la segunda corrida.
- Los dos trabajos de iOS seguían en curso o en cola al escribir esto.
- `build_runner` y Flutter no están en este entorno.

## Desvíos del plan
- El plan se escribió con el código en curso.

## Riesgos residuales
- Hasta cuatro corredores a la vez en lugar de uno. Los minutos totales son parecidos.
- `playwright.config.ts` ya tenía un reintento. No se tocó: el control final avisa si una prueba pasó recién al reintentar.

## Decisiones y ambigüedades
- Las capturas y los informes cambian de nombre: ahora llevan el número de parte.
- Goldens espera solo a los clientes Dart. Los trabajos de iOS esperan a las piezas, no a los E2E, para no gastar el corredor de
  macOS con código que no compila.
