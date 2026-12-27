> **AVANCE: 12 / 13 — 92,3 %.**

# Reporte — Un solo pase a TEST con las tandas cuatro y cinco

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-guia-pase-unico-20261227` · Código ensayado: `d2060b89a` sobre `2cb096d08`
- Peldaño: VERIFIED contra dobles (servidor simulado) y contra los 17 servicios en contenedores. **Nada corrió en el servidor de TEST.**

> **TEST está caído** y `test` ya tiene el código de la quinta tanda (`507606e4`, #1211). La guía arranca ahora con `pase.sh mirar` (solo lee) y sigue según lo que diga. Las secciones de abajo sobre «TEST andando» son el primer ensayo; lo de TEST caído está en «TEST caído».

## TEST caído
| Qué | Comando | Resultado |
|---|---|---|
| Paso 0 y sus tres caminos; `cerrar` y `desplegar` con TEST caído | `paralelo.sh` con `PARTES=caido` | 10 de 10: camino 1, camino 2 (43 de 43 tablas nuevas, `volver` se niega) y camino 3; respaldo hecho y probado |
| Que lo anterior siga igual | `PARTES="revision frenos"` y `fallas` | 56/56, 29/29 y 34/34; los cortes y repeticiones terminan en `SEGUIR` |
| Trabajo de esquema cortado en 5 puntos y repetido | `ensayo/cortes-esquema.sh` | `listo` las 5 veces, 0 filas perdidas, deriva 0 (`evidencia/cortes-del-esquema.txt`) |

Con TEST caído **no se saltea ningún control; cambia qué se espera**: no se piden 17 servicios andando ni la cola en cero (los mensajes van dentro del respaldo), los interruptores se miran en Coolify y se repiten en `comprobar` con los contenedores arriba, y el ingreso de las cuentas de servicio se prueba en `comprobar`.

No se cambió ningún límite de hora: `cerrar` se niega desde las 16:00 de Bolivia y `desplegar` desde las 18:00.

## Dos tramos y código final
- `guiones/PASE` = `84c61c883` (mismo código que `d2060b89a`; `test` en `507606e4` lo contiene y suma solo documentos). La guía ya lo comprueba así.
- La hoja se parte en HOY (mirar, `respaldar`, cuentas, variables, correo) y MAÑANA desde las 08:00 (`preparar`, `canales`, `cerrar`, `desplegar`).
- `cuentas` necesita el contenedor de `identidad` en marcha: con TEST caído lo arranca mientras corre y lo vuelve a parar.
- Simulador con la fusión ya hecha: revisión 56/56, fallas 34/34, TEST caído 13/13, frenos 29/29; cortes de `cerrar`, `desplegar` y segundo pase repetidos terminan en `SEGUIR`.
- `preparar` no acepta la corrida por push `52156720007` (18 de 20 controles salteados): hace falta una `workflow_dispatch` sobre `84c61c883`.

## Hallazgos de Revisora 2 y contenedores borrados
- Camino 2: fila en «Si algo sale mal» y `pase.sh restaurar ARCHIVO` (pone los datos de un respaldo; guarda antes lo que hay; no vuelve a la versión de antes). Se niega si el respaldo es del esquema viejo y lo desplegado es el código nuevo.
- `reabrir` ya no dice que TEST abrió con la versión de antes si estaba caído o en camino 2.
- `dos_arriba` acepta lo desplegado con el código del pase.
- Contenedores borrados: `cuentas` lee de un contenedor prestado con lo cargado en Coolify, y lo borra.
- `mirar` es además un bloque suelto (`MIRAR.md`, lo genera `fijar.sh`).
- Simulador: borrados 18/18 (antes anotado 19/19 por error de conteo), caído 14/14, revisión 56/56, frenos 29/29, fallas 34/34, cortes repetidos en `SEGUIR`. El ingreso de las cuentas se probó contra un **doble** de `identidad`, no contra el servicio real.

## Veredicto de la revisión
Revisora 2: **APTO** sobre `d750d32af`. Se sumaron sus recomendaciones: pausar el despliegue automático antes de cargar variables; `restaurar` para el vigía y el despliegue y revisa el disco; el contenedor prestado se borra solo (`--rm`); `URL_COMPROBAR_EXTRACTO` en la lista. Repetido en el simulador: borrados 18/18, caído 14/14, revisión 56/56, frenos 29/29, fallas 34/34. No se repitieron los cortes de `cerrar`/`desplegar`: esos pasos no cambiaron.

## Último retoque
El contenedor prestado y su archivo se borran también si `cuentas` se corta (ensayado con INT y TERM; con `kill -9` queda hasta 15 minutos y se borra solo). La hoja dice que hoy no se cargan `*_SERVICIO_*` ni `*_ARCHIVOS_*` y que `correo` va mañana. Simulador: borrados 20/20, caído 14/14.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M5 | Lista única de variables, cuentas del almacén, consultas previas y posteriores, aviso de cuentas salteado una vez, piezas y apagados | `ensayo/servidor-simulado/paralelo.sh 2cb096d08 d2060b89a <guía>` | revisión 56/56, frenos 29/29, fallas 34/34, sin `MAL`; cortes y repeticiones terminan en `SEGUIR` (`evidencia/simulado-*.txt`) |
| H2.S1.M1 | Datos del código de hoy: ida y vuelta | `ensayo/datos.sh 2cb096d08 d2060b89a` | 0 tablas pierden filas; vuelta con 0 diferencias (`evidencia/ensayo-de-datos-d2060b89a.txt`) |
| H2.S1.M2 | 17 servicios: hoy → pase → vuelta → pase | `ensayo/todo.sh` | 18 de 18 sanos en cada fase; `operaciones mal: 0`; 0 transacciones descuadradas (`evidencia/ensayo-17-servicios.txt`) |
| H2.S1.M3 | Memoria de `identidad` | carga de ingresos y `docker stats` | **Alcanza:** máximo 638 de 1.024 MB (unos 386 libres) con 96 ingresos a la vez. No hace falta cambiar nada (`evidencia/memoria.txt`) |

### Tiempos medidos (nube, 4 núcleos; no son los del servidor)
| Qué | Tiempo |
|---|---|
| Respaldo / restauración de la base de prueba | 0,6 s / 3–9 s |
| Trabajo de esquema | 21–31 s |
| Corte del pase, sin construir imágenes | 175 s |
| Corte de la vuelta atrás | 157–187 s |
| Cuentas del almacén: crear / comprobar | 8 s / 16 s |
| Crear los 543 canales desde cero (en el servidor faltan solo los nuevos) | unos 4,5 min |

## A medias
### H1.S1.M6 — Hoja corta
- Qué anda: hoja, variables, pasos de la persona y aviso sin fechas viejas; 160 comandos y 53 funciones se extraen bien.
- Qué no anda: la hoja sigue apuntando al código anterior y lleva el aviso «no correr».
- Qué falta: correr `guiones/fijar.sh` con el SHA de `dev`. La línea que quita el aviso no se probó.
- Dónde quedó: `docs/trabajo/2026-12-25-d1-pases/`, subido.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M7 sexta tanda | DESCARTADO | la coordinadora la dejó para después |

## Evidencia
`evidencia/`: `ensayo-de-datos-d2060b89a.txt`, `ensayo-17-servicios.txt`, `memoria.txt`, `simulado-*.txt`. Capturas: ninguna, no hay cambio visual.

## No cubierto
- **Cómo está de verdad el servidor:** qué contenedores hay, si el despliegue automático construyó algo, y si la base responde. Lo dice `mirar`; no se corrió allá.
- Con TEST caído, probar el ingreso de las cuentas de servicio en `comprobar` no se puede ensayar en el simulador (no entrega tokens).
- En el simulador, «caído» son contenedores detenidos; no se ensayó que Coolify los haya borrado.
- El servidor real: Coolify, Gmail, el proxy y la construcción de imágenes allá.
- En el simulador `preparar` para en 5 comprobaciones que ahí no pueden pasar: corrida del CI, tokens, personal sin ficha, fondos de demostración y construir el esquema (sin red). El esquema sobre datos se ensayó aparte con `datos.sh`.
- El ensayo de 17 servicios usa pocas cuentas sintéticas; recorre ingreso, perfil, billetera y segundo factor, no los flujos nuevos de las tandas.
- El tope de memoria de `aportaya-minio` en TEST no se conoce; la guía lo mira antes y para si es menor a 1.024 MB.

## Desvíos del plan
- Rama: la que pidió la coordinadora, no la asignada a la sesión (`claude/s1-ensayo-pase-completo-20261226`).
- Al ensayo se le corrigió: nombre de Kafka, almacén real, MinIO sin arranque de imagen y un nombre de base fijo.

## Riesgos residuales
- Si se vuelve al código de hoy, `identidad` vuelve a su tope de 512 MB. En el ensayo, con 96 ingresos a la vez, el sistema la detiene por memoria y se reinicia; las cifras de TEST pueden diferir.
- El paso de memoria del servidor pide ahora 3.328 MB libres.

## Decisiones y ambigüedades
- `guiones/PASE` no se tocó: se fija con el SHA de `dev`.
- Qué corre hoy en TEST: sin confirmar. A confirmar con la coordinadora o el dueño del servidor.
