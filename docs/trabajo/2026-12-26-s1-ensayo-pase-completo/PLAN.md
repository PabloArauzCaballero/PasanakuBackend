# Plan — Ensayo del pase completo a TEST, ida y vuelta

- Fecha: 2026-12-26 · Repo: PasanakuBackend · Predecesor: `2026-12-26-t1-ensayo-del-pase` (rama `claude/t1-permisos-reales-20261225-h28`)
- Origen: `2cb096d08` (`origin/test`), con datos sintéticos. Destino: `2dd060be4` (#1205: primera y segunda tanda).
- Resultado observable: quien opera el pase sabe si puede llevar ese commit a TEST y volver atrás, con las salidas a la vista.
- Kill-test: un servicio que no arranca, una operación mal o el mayor distinto de cero después de la ida o de la vuelta.

## Alcance
- IN: ensayo en Docker en esta máquina, con los guiones de T1 y D1. Documentos de esta carpeta.
- OUT: el servidor de TEST, código de producto, ramas ajenas, abrir o fusionar PR. Un defecto se avisa, no se arregla.
- Ambigüedades: ninguna al empezar.

## H1 — El pase completo, ida y vuelta
**CA:** Dada una base de `test` con datos, cuando se pasa a `2dd060be4` y se vuelve, entonces todo arranca las dos veces, las cuentas cuadran y no se pierde lo anterior.
**DoD:** salidas en `evidencia/` y `REPORTE.md`. **Estado:** HECHO

### H1.S1 — Antes del pase
**CA:** se sabe qué hay que preparar. **DoD:** salidas pegadas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Compilar las dos versiones | 17 imágenes, esquema y Kong de cada una | `compilar.sh` → `ok` | HECHO |
| H1.S1.M2 | Variables nuevas | Lista de las que cambian desde `2cb096d08` y desde el paso 1 | comparar los `${…}` del compose | HECHO |
| H1.S1.M3 | Cambio de base dos veces, con datos | Segunda pasada sin cambios, sin filas perdidas ni deriva | `datos.sh 2cb096d08 2dd060be4` | HECHO |
| H1.S1.M4 | Versión vieja con datos, y cuentas de servicio | 17 sanos y 11 cuentas con token | `ida.sh` | HECHO |
| H1.S1.M5 | Frenos y canales antes de arrancar | `guardadas` da SEGUIR y PARAR; no falta ningún canal | `antes.sh` | HECHO |

### H1.S2 — La ida
**CA:** todo arranca y opera. **DoD:** salidas pegadas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | El pase, con el corte medido | 18 de 18 sanos, 0 operaciones mal, mayor en 0 | `pasar.sh` | HECHO |
| H1.S2.M2 | Frenos después del pase | cuentas, canales, interruptores e impuestos en SEGUIR | funciones de la guía | HECHO |
| H1.S2.M3 | Compra a un negocio | Paga, repetir la clave no cobra dos veces, el mayor cuadra | guion contra Kong | HECHO |
| H1.S2.M4 | Bandeja | El aviso llega, se lee y otra persona no lo ve | guion contra Kong | HECHO |
| H1.S2.M5 | Entrega pagada | Guarda fecha y monto; las viejas quedan corregidas | guion y consulta | HECHO |
| H1.S2.M6 | Ticket vencido | Avisa a quien tiene el permiso y no a quien no lo tiene | guion y consulta | HECHO |
| H1.S2.M7 | Invitar por número y anular | Se crea, se anula, el enlace anulado no sirve; quien no administra no puede | guion contra Kong | HECHO |
| H1.S2.M8 | Versión de contrato de la app | La app vieja recibe el aviso; la nueva no | cabecera de versión contra Kong | HECHO |

### H1.S3 — La vuelta y las medidas
**CA:** se vuelve sin perder lo anterior al respaldo. **DoD:** salidas pegadas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Vuelta atrás | 18 de 18 sanos, 0 operaciones mal, datos iguales a los del respaldo | `stack.sh … vuelta` y huellas | HECHO |
| H1.S3.M2 | Tiempo de construir las 17 imágenes con el Dockerfile real | Un tiempo medido, en esta máquina | `docker compose build` | HECHO |
| H1.S3.M3 | Un solo guion para repetir ida y vuelta con el SHA final | Corre de punta a punta desde una carpeta vacía, sin líneas `MAL` | `repetir.sh 2cb096d08 33248b721` | HECHO |

### H1.S4 — Los guiones del servidor contra el montaje real (pedido de la coordinadora, 26/12 21:12 UTC)
**CA:** Dado el montaje del ensayo con la versión vieja, cuando se corren los guiones de S2 en vez de los propios, entonces la ida, la vuelta y las fallas terminan como dice la hoja, sin perder datos.
**DoD:** cada etapa corrida, con su salida en `evidencia/`. Coolify va simulado y declarado.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Montaje con forma de servidor: carpetas, nombres de contenedores, vigía y Coolify simulado | `pase.sh ver` responde | `bash pase/pase.sh ver` | HECHO |
| H1.S4.M2 | Cerrar, desplegar, comprobar, confirmar y abrir | Cada etapa termina en SEGUIR | `bash pase/pase.sh <etapa>` | A MEDIAS |
| H1.S4.M3 | Reabrir después de cerrar, con operaciones hechas después de reabrir | No se pierde ninguna operación al volver a cerrar | huella por tabla y mayor | HECHO |
| H1.S4.M4 | Volver, con el vigía andando | El vigía no interfiere y la base queda igual a la del respaldo | huella por tabla | A MEDIAS |
| H1.S4.M5 | Respaldo cortado | El guion da PARAR y no toca la base | `bash pase/pase.sh <etapa>` con el archivo truncado | HECHO |
| H1.S4.M6 | Respaldo ausente | El guion da PARAR y no toca la base | igual, sin el archivo | HECHO |

### H1.S5 — Repetición con el SHA final de `dev`
**CA:** Dado el SHA final, cuando se repite ida y vuelta, entonces no hay líneas `MAL` ni frenos.
**DoD:** `repetir.sh` con el SHA final.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Ida y vuelta con el SHA final, reconstruyendo solo lo que cambió | Sin `MAL` y sin PARAR | `repetir.sh 2cb096d08 <sha-final> …` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| De 20:00 a 24:00 de Bolivia una base recién sembrada con la versión vieja no arranca | Se pierde la noche | Sembrar antes de las 20:00 |
| Memoria: 16 GB | Servicios que se caen | Topes de memoria del ensayo de T1; si no alcanza, por grupos y declarado |
| Cambia el commit final | Lo ensayado no vale para la diferencia | Repetir solo lo que toque la diferencia |
