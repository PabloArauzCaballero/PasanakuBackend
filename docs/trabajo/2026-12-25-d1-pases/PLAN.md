# Plan — Preparar los pases de `dev` a `test` y de `test` a `main` (D1)

- Fecha: 2026-12-25 · Repos: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-24-pase-test/` (ramas de los PR #1001 y #1003, ajenas: se reusan, no se tocan)
- Resultado observable: la orquestadora puede fusionar los dos pases con riesgos, variables, respaldo y vuelta atrás ya ensayados, y una persona con acceso al servidor puede seguir una sola guía.
- Kill-test: levantar una base con el esquema y las semillas de `test` (5b391ffd8), aplicarle el `dev` del momento y encontrar una fila perdida no declarada, un servicio que no arranca o una vuelta atrás que falla.

## Alcance
- IN: `docs/trabajo/2026-12-25-d1-pases/**`; ensayo en Docker de este contenedor; ramas y PR de los pases cuando la orquestadora avise.
- OUT: cualquier servidor; fusionar; ramas y PR ajenos; código de producto; abrir PR o gastar CI antes del aviso; `.github/.trivyignore`, `osv-scanner.toml`, versión de Tomcat.
- Ambigüedades: «`dev` completo» lo declara la orquestadora. El commit que corre hoy en TEST no se puede comprobar desde acá: se ensaya desde 5b391ffd8 (lo que dice la rama) y se cita el ensayo ajeno desde 63f1ed691.

## H1 — Saber qué frena cada pase
**CA:** Dado el estado del momento, cuando la orquestadora mira la matriz, entonces sabe por condición qué falta, quién la cierra y si frena TEST o producción.
**DoD:** las 21 filas con evidencia citada; riesgos de `main` con comandos.
**Estado:** EN CURSO

### H1.S1 — Matriz y riesgos
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Matriz de las 21 condiciones | 21 filas, cada una con evidencia propia | `grep -cE '^\| [0-9]+ \|' MATRIZ-CONDICIONES.md` → 21 | HECHO |
| H1.S1.M2 | Riesgos de `main`: landing | dice qué se publicaría y cómo evitarlo | `git diff origin/main origin/dev -- landing` citado en RIESGOS-MAIN.md | HECHO |
| H1.S1.M3 | Riesgos de `main`: 40 commits de dependencias | dice qué retrocede y qué avisos de seguridad cambia | comparación de versiones en `evidencia/` | HECHO |
| H1.S1.M4 | Primer informe a la orquestadora | mensaje entregado | respuesta de `send_message` | TODO |

## H2 — Pase ensayado de verdad
**CA:** Dada una base como la de `test`, cuando se aplica `dev`, entonces no se pierde nada no declarado, arrancan los 17 servicios y se puede volver atrás.
**DoD:** salidas literales en `evidencia/`.
**Estado:** TODO

### H2.S1 — Datos
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Base de partida 5b391ffd8 con semillas | conteo por tabla guardado | `evidencia/base-antes.txt` | TODO |
| H2.S1.M2 | Respaldo restaurado y comparado | mismas filas y contenido | diff vacío | TODO |
| H2.S1.M3 | Esquema de `dev` aplicado | ninguna tabla pierde filas salvo lo declarado | comparación antes/después | TODO |
| H2.S1.M4 | Deriva cero | sin diferencias contra base limpia salvo lo declarado | diff de catálogos | TODO |
| H2.S1.M5 | Semillas dos veces | la segunda no inserta | conteos iguales | TODO |

### H2.S2 — Servicios y vuelta atrás
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | 17 servicios de `dev` arrancan sobre la base pasada | 17 `UP` | readiness de cada uno | TODO |
| H2.S2.M2 | Vuelta atrás: respaldo restaurado y código 5b391ffd8 | servicios viejos `UP` y una operación real responde | readiness + operación | TODO |
| H2.S2.M3 | Tiempo sin servicio | minutos medidos por tramo | marcas de hora | TODO |

## H3 — Lo que necesita quien opera
**CA:** Dada una persona con acceso, cuando sigue la guía, entonces cada paso tiene comando y comprobación.
**DoD:** guía y tabla de variables sin valores secretos.
**Estado:** TODO

### H3.S1 — Variables y guía
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Diferencia de variables para TEST | toda variable nueva con secreta/valor/efecto | diff de compose reproducible | TODO |
| H3.S1.M2 | Diferencia para producción beta | ídem | ídem | TODO |
| H3.S1.M3 | Guía única | pasos numerados con comprobación | revisión contra el ensayo | TODO |

## H4 — Pases abiertos
**CA:** Dado el aviso de la orquestadora, cuando se abre cada PR, entonces no tiene conflictos y su CI está en verde.
**DoD:** PR y checks.
**Estado:** TODO

### H4.S1 — PR
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Reensayo con el `dev` final | H2 repetido sobre ese commit | evidencia con el sha | TODO |
| H4.S1.M2 | Rama y PR a `test` | sin conflictos, CI verde | `gh api .../pulls/N` | TODO |
| H4.S1.M3 | Rama y PR a `main` | TEST verificado antes; sin datos de ejemplo publicados | ídem | TODO |
| H4.S1.M4 | REPORTE.md | tres secciones y avance en la primera línea | `python3 .claude/hooks/report_gate.py` | TODO |

## Riesgos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `dev` cambia después del ensayo | evidencia vencida | repetir H2 sobre el commit final |
| Dos PR a `test` compiten (#1001, #1003) | pase de un commit viejo | avisar a la orquestadora; no se tocan |
| Variables guardadas en Coolify no visibles | un servicio no arranca | la guía las comprueba antes |
