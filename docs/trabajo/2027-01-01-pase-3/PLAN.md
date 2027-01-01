# Plan — guía del tercer pase a TEST

> AVANCE: 12/12.

- Fecha: 2027-01-01 · Repo: PasanakuBackend · Rama: `claude/f1-pase-test-3-20270101` (de `claude/f1-pase-test-2-20261231`) · Predecesor: segundo pase (`a2d579fdc6` instalado).
- Resultado observable: quien opera el servidor tiene una guía y guiones que llevan TEST de `a2d579fdc6` a `origin/dev`, con sus frenos.
- Kill-test: un bloque de la guía que todavía espere el punto de partida del segundo pase.

## Alcance
- IN: `docs/trabajo/2026-12-25-d1-pases/` (guía, hoja corta, guiones), `despliegue/host/` (guardián de la IP de la base y su prueba), esta carpeta.
- OUT: tocar servidores, fusionar, comentar en GitHub, abrir PR, código de servicios, `guiones/PASE` (se fija al final).
- Ambigüedades: si el #1290 entra al pase (no toca el servidor; lo decide la orquestadora).

## H1 — La guía del tercer pase
**CA:** Dado TEST con `a2d579fdc6` abierto, cuando se sigue la guía, entonces cada freno compara contra ese punto de partida.
**DoD:** `extraer.py` y `bash -n` en verde, pruebas propias en verde, ensayo de `fijar.sh` e `instalar.sh` en una copia descartable.

### H1.S1 — Diferencia y guía
**CA:** la diferencia real queda escrita y reflejada en la guía. **DoD:** los comandos de cada fila.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Diferencia `a2d579fdc6..origin/dev` | Esquema, semillas, variables, eventos, contratos, tareas, permisos, app, con archivos | `git diff a2d579fdc6 origin/dev` y `listar_topicos.py` en las dos puntas | HECHO |
| H1.S1.M2 | Punto de partida nuevo en guía y guiones | Nada exige `eec2132979` ni las tablas del segundo pase | `extraer.py` y prueba de los bloques | HECHO |
| H1.S1.M3 | Quitar o volver comprobación lo del segundo pase, sumar lo nuevo | Sin frenos más flojos | prueba de los bloques y `piezas` sobre `origin/dev` | HECHO |
| H1.S1.M4 | Copiar `prometheus.yml` con respaldo | Copia solo si difiere, guarda antes, vuelve si no arranca | prueba con docker simulado | HECHO |
| H1.S1.M5 | Hoja corta del tercer pase sin código final | `fijar.sh` la completa | ensayo de `fijar.sh` en copia descartable | HECHO |

### H1.S2 — La base arranca después de un reinicio
**CA:** Dado otro contenedor con la IP de la base, cuando arranca el servidor, entonces se detiene solo ese, sube la base y vuelve a subir. **DoD:** prueba con docker simulado.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Guion y unidad de systemd | Idempotente; nunca borra | `bash -n`, `shellcheck` | HECHO |
| H1.S2.M2 | Prueba correcto, límite e inválido | Los tres niveles en verde | `probar_ip_de_la_base.sh` | HECHO |
| H1.S2.M3 | Paso de instalación en la guía | Escrito, no ejecutado | `grep` en la guía | HECHO |

## H2 — El ensayo con servidor simulado queda limpio
**CA:** Dado el tercer pase fijado, cuando corre la batería en GitHub Actions, entonces no hay `MAL` y los `PARAR` de `preparar` son solo los del simulador.
**DoD:** la corrida, con sus salidas. **Estado:** HECHO

### H2.S1 — Causas
**CA:** cada falla tiene dueño (simulador, flujo de Actions o guía). **DoD:** comparación con el segundo pase.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Variables, almacén y Prometheus del simulador | Reflejan TEST de hoy | corrida | HECHO |
| H2.S1.M2 | La serie de cortes corta y dice `bien` o `MAL` | Con cortes reales | `cortes.txt` | HECHO |
| H2.S1.M3 | El paso de Actions no muere por un `PARAR` de `preparar` | `revision.sh` corre | `revision.txt` | HECHO |

| ID | Microtarea (aparecida en el camino) | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M4 | Repetir el paso 4-B después de un corte | La base vuelve a su nombre y queda protegida | corte repetido en 5 corridas | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El ensayo necesita Docker, apagado en la Mac | No corre en local | Corre en GitHub Actions (H2) |
