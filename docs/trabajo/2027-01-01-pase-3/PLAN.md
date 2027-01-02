# Plan — guía del tercer pase a TEST

> AVANCE: 17/17.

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

## H3 — Cambios pedidos por la revisión (sobre f491997a50)
**CA:** Dada la base con otro volumen, cuando se corre el paso 4-B, entonces dice `PARAR`, protegida o no; y el ensayo queda en rojo con cualquier `MAL`.
**DoD:** corrida del ensayo. **Estado:** HECHO

### H3.S1 — Los puntos de la revisión
**CA:** cada punto queda ensayado. **DoD:** `probar_guia.sh` y la corrida.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | El doble solo tapa los montajes de Prometheus | Otro volumen con los mismos datos da `PARAR` | `volumen.sh` con el doble de antes y el nuevo | HECHO |
| H3.S1.M2 | 4-B con la base ya protegida compara con `pg-antes.txt` | Archivo viejo sin falso `PARAR`; otro volumen, `PARAR` | `probar_guia.sh`, `volumen.sh` | HECHO |
| H3.S1.M3 | Un corte de `cerrar` sin `init` o con «no se pudo proteger» es `MAL` | Veredicto `MAL` | `probar_guia.sh`, cortes | HECHO |
| H3.S1.M4 | El flujo de Actions termina en rojo con cualquier `MAL` | Rojo y verde según las salidas | el paso corrido contra dos juegos de salidas | HECHO |

| ID | Microtarea (aparecida en el camino) | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M5 | El corte de `volver` no depende de un reloj | `bien` en la corrida | `cortes.txt` | HECHO |

## H4 — El pase se mueve al código 1917a0e26d
**CA:** Dada una base con los meses cortados a la medianoche de La Paz, el 2027-01-02, cuando se corre el pase con el código nuevo, entonces aplica, y la vuelta atrás también.
**DoD:** corrida del ensayo en verde; `fijar.sh` corrido. **Estado:** HECHO

### H4.S1 — Guía, ensayo y códigos
**CA:** la guía y el ensayo hablan del código nuevo. **DoD:** `probar_guia.sh` y la corrida 53220922885.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Guía al código nuevo (D-1, reenvío apagado, columnas, particiones, estado de TEST) | `piezas` da `SEGUIR` con 1917a0e26d | `probar_guia.sh` | HECHO |
| H4.S1.M2 | La vuelta atrás conserva los tres archivos del arreglo | El código de antes con ellos aplica sobre la base | `caso-real.sh` | HECHO |
| H4.S1.M3 | La copia del 3-B usa los candados de la base viva | El 3-B da `SEGUIR` en el recorrido | `recorrido.sh` | HECHO |
| H4.S1.M4 | Ensayo completo con fecha 2027-01-02 | Sin `MAL` | corrida 53220922885 | HECHO |
| H4.S1.M5 | Fijar los códigos y subir | `fijar.sh` en `SEGUIR` | salida de `fijar.sh` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El ensayo necesita Docker, apagado en la Mac | No corre en local | Corre en GitHub Actions (H2) |
