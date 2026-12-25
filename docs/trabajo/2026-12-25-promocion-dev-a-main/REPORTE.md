# Reporte — Promover dev a main

> **AVANCE: 5 / 7 — 71,4 %** (2 DESCARTADO: H1.S1.M4 y H1.S1.M6). La promoción directa dev → main se reemplazó por dev → test → main; según la orquestadora lo decidió el usuario. #972 queda abierto sin cambios hasta que el pase a main de la sesión D1 (session_017i5ct7uoYJBLounR2rYA4U) llegue a main y se cierre como superado. No se mergeó nada a main.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Ramas: `claude/promocion-dev-a-main-20261225` (PR #972 → main), `claude/promocion-plan-20261225` (este plan → dev)
- Peldaño de evidencia: promoción en `WRITTEN` (CI pendiente). Arreglo del guard en `TESTED` (7 corridas locales del script real).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Rama desde main con merge de dev; árbol = dev; sin reescribir historial | `git diff --quiet origin/dev HEAD` · `git merge-base --is-ancestor origin/main HEAD` | PASS: 0 y 0 · `evidencia/H1.S1-rama-y-pr.txt` |
| H1.S1.M2 | PR de promoción abierto | `gh api pulls/972` | PASS: #972 open, base=main, head=dceb31b4 |
| H1.S1.M3 | CI del primer HEAD leído y causa nombrada | `gh api commits/dceb31b4/check-runs` + log del job 159807147792 | FAIL del CI explicado: `sin_capturas.sh` → 328 capturas, todas presentes en origin/dev; 15 jobs skipped · `evidencia/H1.S1.M3-ci-dceb31b4.txt` |
| H1.S1.M5 | El guard no cuenta las capturas que dev ya tiene, sin aflojarlo para capturas nuevas | 7 corridas locales del script | PASS · `evidencia/H1.S1.M5-pruebas-sin-capturas.txt` |

## A medias
### H1.S1.M6 — CI completo de #972 con el arreglo
- Qué anda: #973 abierto a dev; #972 integra ese commit (9375d26a = dev + 11 líneas de `sin_capturas.sh`). Al 01:40 UTC hay 12 checks en success, entre ellos «Detectar impacto», «Formato», «Los cinco corredores», «Portal del socio» y «Contratos» (`evidencia/H1.S1.M6-ci-9375d26a-0140.txt`).
- Qué no anda: OSV-Scanner en rojo. Las versiones son las mismas del OSV verde de #960, pero las 4 excepciones de `.github/osv-scanner.toml` vencieron el 2026-12-21 y el 21–22 de diciembre se publicaron avisos nuevos: 235 vulnerabilidades en total. Le pega a dev igual; resolverlo es una decisión de seguridad. Además, #973 no está en dev, así que el árbol de #972 difiere de dev en un archivo. Quedan jobs corriendo.
- Actualización 02:33 UTC: #974 y #973 ya están en dev (c5175224); #972 mergeó dev y su HEAD 576a385be vuelve a tener exactamente el árbol de dev (`git diff --quiet origin/dev HEAD` → 0). El CI nuevo está corriendo.
- (antes) Qué faltaba: que entraran a dev #973 (este arreglo) y #974 (la orquestadora renueva las excepciones de OSV/Trivy hasta 2027-01-24 y sube Tomcat a 10.1.62, por decisión del usuario según la orquestadora). Después: mergear dev en la rama de #972, comprobar que su árbol vuelve a ser igual al de dev y leer el CI completo.
- Dónde quedó: ramas `claude/promocion-dev-a-main-20261225` (9375d26a) y `claude/sin-capturas-promocion-20261225` (19899620).

## Pendiente
| H1.S1.M4, H1.S1.M6 | DESCARTADO | Reemplazadas por la promoción vía test (pases a test y a main de la sesión D1, session_017i5ct7uoYJBLounR2rYA4U). Según la orquestadora lo decidió el usuario; esta sesión no lo recibió directamente |
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO — DECISION_REQUIRED | Que el usuario confirme el merge de #972 sabiendo que publica la landing (`pages-landing.yml`) y que saltea test |

## Evidencia
```text
$ git log -1 --format="%h parents=%p"
dceb31b48 parents=38e5fe977 a1839f59f
$ git diff --quiet origin/dev HEAD; echo $?
0
$ git log --no-merges --format="%an" origin/dev..origin/main | sort | uniq -c
     20 dependabot[bot]
```
- Artifact de capturas: ninguno (sin cambio visual propio).

## No cubierto
- No se ejecutó nada localmente: el árbol es el de dev, ya verificado en el CI de #960. Lo que corre ahora es el CI del PR sobre ese árbol.
- No se sabe si algún entorno fuera del repo (Coolify) despliega desde main. Hay que preguntarlo antes del merge.

## Desvíos del plan
- Se agregaron H1.S1.M5 y H1.S1.M6, que aparecieron en el CI. El arreglo es de `scripts/ci/`: es un guard de CI y no afloja la regla 95.7 (una captura que dev no tiene sigue fallando).
- El plan va a dev en una rama aparte (`claude/promocion-plan-20261225`) para que el árbol de #972 sea exactamente el de dev.

## Riesgos residuales
- Las pruebas de la consulta automática del CU-10 fallan de vez en cuando en cualquier PR: las clases `@SpringBootTest` dejan planificadores activos sobre la misma base de prueba (`evidencia/H1.S1.M6-cu10-intermitente.txt`). El arreglo es de `servicios/nucleo-financiero`.
- OSV-Scanner va a fallar en cualquier PR que toque dependencias (dev, test o main) hasta que se migre a Spring 7 / Kafka 4, se actualicen los paquetes npm con aviso nuevo o se renueven las excepciones con su justificación. Lo decide Pablo.
- Los 20 bumps de dependabot que solo estaban en main se descartan; dependabot los va a volver a proponer contra la main nueva.
- test queda detrás de main mientras #940 y #961 sigan abiertos.

## Decisiones y ambigüedades
- 2026-12-25 04:55 UTC: el camino cambió a dev → test → main. Lo informó la orquestadora como decisión del usuario; esta sesión solo recibió de él «Promover dev a main». Confirmarlo con el usuario.
- Se saltea test por pedido explícito del usuario («Promover dev a main»). A confirmar al mergear.
