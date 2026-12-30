# Plan — Ensayo del pase de `dev` a `test`

- Fecha: 2026-12-24 · Repo: `pasanakubackend` · Predecesor: pase tren13 (#937, `5b391ffd8`)
- Rama: `claude/n4-pase-test-20261224` (nace de `origin/dev` `a1839f59f`)
- Resultado observable: el dueño abre un PR en borrador contra `test` y lee, con salida pegada, si el pase se puede subir, qué se rompe y con qué pasos.
- Kill-test: aplicar `sql/` de la rama sobre una base con el esquema de `5b391ffd8`; si falla, o las imágenes no quedan sanas, no se puede subir.

## Alcance
- IN: ensayo local en Docker (esquema, imágenes, stack), comparación de variables, rama de integración, `GUIA-PASE.md`, `REPORTE.md`.
- OUT: cambios de código de producto, fusiones, push a `dev`/`test`/`main`, despliegues, servidores reales. Lo roto se informa con reproducción.
- Ambigüedades registradas:
  - A1: las ramas `claude/n1-hilos-kafka-20261224` y `claude/n2-vigia-host-20261224` no existen en el remoto al empezar (`git ls-remote` vacío). Supuesto: no entran en este ensayo. Confirmar: Pablo.
  - A2: "en TEST corren contenedores de `63f1ed691` y el esquema es el de `5b391ffd8`" es un dato del encargo; no se comprueba contra el servidor (prohibido entrar).

## H1 — Compatibilidad de hoy (63f1ed691 sobre esquema 5b391ffd8)
**CA:** dado el código de `63f1ed691`, cuando corre sobre el esquema de `5b391ffd8`, entonces se sabe qué operaciones fallan, con archivo y línea.
**DoD:** stack levantado con esa combinación y las operaciones de las tablas cambiadas ejercitadas; salidas en `evidencia/`.

### H1.S1 — Combinación levantada y ejercitada
**CA:** el stack viejo arranca contra la base nueva. **DoD:** `docker ps` + humo + SQL/HTTP por tabla cambiada.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Inventariar usos en `63f1ed691` de las tablas cambiadas | cada tabla cambiada tiene sus usos con `archivo:línea` o "sin usos" | `git grep` sobre `63f1ed691` → `evidencia/h1-usos.txt` | HECHO |
| H1.S1.M2 | Construir las imágenes de `63f1ed691` | imágenes construidas | `docker images` | HECHO |
| H1.S1.M3 | Aplicar `5b391ffd8` y arrancar el stack viejo | servicios sanos | salida de salud | HECHO |
| H1.S1.M4 | Ejercitar las operaciones de las tablas cambiadas | cada riesgo tiene reproducción o descarte | `evidencia/h1-ejercicio.txt` | HECHO |

## H2 — Ensayo del pase de esquema
**CA:** dado una base `63f1ed691` con datos sintéticos, cuando se aplican `5b391ffd8` y luego `dev`, entonces no falla, no hay deriva y la segunda pasada no cambia nada.
**DoD:** salidas literales en `evidencia/`.

### H2.S1 — Aplicación en dos saltos
**CA:** igual al hito. **DoD:** igual.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Base `63f1ed691` + datos sintéticos | base con filas en las tablas cambiadas | conteos | HECHO |
| H2.S1.M2 | Aplicar `5b391ffd8` | exit 0 | log de `aplicar-esquema.sh` | HECHO |
| H2.S1.M3 | Aplicar `dev` | exit 0 | log de `aplicar-esquema.sh` | HECHO |
| H2.S1.M4 | Segunda pasada | sin cambios de esquema ni filas | diff de `pg_dump -s` y conteos | HECHO |
| H2.S1.M5 | Deriva y destructivos | deriva contra base limpia listada; destructivos marcados | diff contra base limpia de `dev` | HECHO |

## H3 — Variables
**CA:** el operador sabe qué variables agregar antes del pase. **DoD:** tabla generada de los tres compose.

### H3.S1 — Comparación
**CA:** igual. **DoD:** script de comparación.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Comparar `${VAR}` de los tres compose | lista de nuevas y obligatorias | `evidencia/h3-variables.txt` | HECHO |

## H4 — Rama de integración
**CA:** la rama contiene `dev` y todo lo de `test`, sin perder cambios. **DoD:** compilación, pruebas y controles locales.

### H4.S1 — Integrar y verificar
**CA:** igual. **DoD:** igual.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Fusionar `origin/test` en la rama | `git merge-base --is-ancestor origin/test HEAD` | exit 0 | HECHO |
| H4.S1.M2 | Demostrar que no se pierde nada de `test` | cada archivo tocado por `test` explicado | `evidencia/h4-nada-se-pierde.txt` | HECHO |
| H4.S1.M3 | #961 y #940: absorbidos o no | veredicto con prueba | `evidencia/h4-prs.txt` | HECHO |
| H4.S1.M4 | Compilar y probar | BUILD SUCCESSFUL o fallos listados | `./gradlew check` | HECHO — secuencia del CI con rc=0 → `evidencia/h4-ci-local.txt`; comprobado el 2026-12-30 en `claude/n4-pase-test-20261224` (la copia de `dev` había quedado sin actualizar; reporte traído a esta carpeta) |
| H4.S1.M5 | Controles locales | `testBarrido` y `verificar_criterios` corridos | salida | HECHO — `testBarrido` rc=0 y `verificar_criterios` sin divergencias → `evidencia/h4-ci-local.txt`; comprobado el 2026-12-30 en `claude/n4-pase-test-20261224` (la copia de `dev` había quedado sin actualizar; reporte traído a esta carpeta) |

## H5 — Imágenes y stack de la rama
**CA:** 17 servicios, esquema, kong, backoffice, web y movil-web construyen y quedan sanos; se ingresa y consulta por el gateway.
**DoD:** salud + ingreso sintético + consulta.

### H5.S1 — Construir y levantar
**CA:** igual. **DoD:** igual.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Construir las 22 imágenes, de a una | todas exit 0 | tabla de tiempos | HECHO — 22 imágenes → `evidencia/h5-stack.txt`, commit `99d4c2f0a3`; comprobado el 2026-12-30 en `claude/n4-pase-test-20261224` (la copia de `dev` había quedado sin actualizar; reporte traído a esta carpeta) |
| H5.S1.M2 | Levantar y medir salud | todos healthy | `docker ps` | HECHO — stack sano → `evidencia/h5-stack.txt`; repetido hoy sobre `dev` con 18 de 18 sanos; comprobado el 2026-12-30 en `claude/n4-pase-test-20261224` (la copia de `dev` había quedado sin actualizar; reporte traído a esta carpeta) |
| H5.S1.M3 | Ingreso sintético y consulta por el gateway | 200 con token; 401 sin él | salida enmascarada | HECHO — ingreso con token y 401 sin él → `evidencia/h5-stack.txt`; comprobado el 2026-12-30 en `claude/n4-pase-test-20261224` (la copia de `dev` había quedado sin actualizar; reporte traído a esta carpeta) |

## H6 — Entrega
**CA:** PR en borrador contra `test` con plan, reporte y guía. **DoD:** URL del PR.

### H6.S1 — Documentos y PR
**CA:** igual. **DoD:** igual.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | `GUIA-PASE.md` | respaldo, orden, comprobaciones, vuelta atrás | archivo | HECHO — `GUIA-PASE.md`; comprobado el 2026-12-30 en `claude/n4-pase-test-20261224` (la copia de `dev` había quedado sin actualizar; reporte traído a esta carpeta) |
| H6.S1.M2 | `REPORTE.md` | tres secciones + avance | `report_gate.py` | HECHO — `REPORTE.md`; comprobado el 2026-12-30 en `claude/n4-pase-test-20261224` (la copia de `dev` había quedado sin actualizar; reporte traído a esta carpeta) |
| H6.S1.M3 | PR borrador y aviso | URL | `gh api` | HECHO — PR #1003 en borrador (abierto al 2026-12-30). Los pases posteriores a TEST (#1233 a #1245) lo dejaron atrás: cerrarlo lo decide el dueño; comprobado el 2026-12-30 en `claude/n4-pase-test-20261224` (la copia de `dev` había quedado sin actualizar; reporte traído a esta carpeta) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Los build de Docker no salen por el proxy | no hay imágenes | CA y proxy inyectados en una copia del Dockerfile fuera del repo |
| RAM para 17 JVM | stack no sube | heap acotado con `servicios.override.yml` |
| Tiempo de 34+ construcciones | ensayo incompleto | solo las necesarias para H1; caché de Gradle compartida |
