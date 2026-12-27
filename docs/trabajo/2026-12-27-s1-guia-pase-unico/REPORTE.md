> **AVANCE: 8 / 11 — 72,7 %.**

# Reporte — Un solo pase a TEST con las tandas cuatro y cinco

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-guia-pase-unico-20261227` · Código ensayado: `d2060b89a` sobre `2cb096d08`
- Peldaño: VERIFIED contra dobles (servidor simulado) y contra los 17 servicios en contenedores. **Nada corrió en el servidor de TEST.**

> ⛔ **La guía todavía no sirve para hoy.** `test` se movió a `9720b345` (#1209, con la cuarta tanda) mientras se hacía este trabajo, y ese PR dice que TEST está caído. La guía supone TEST andando en `2cb096d08` y `test` sin mover.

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
| H1.S1.M7 sexta tanda | TODO | que exista la rama |
| H1.S1.M8 `test` ya movido | TODO | la coordinadora confirma qué corre hoy en TEST (avisada) |

## Evidencia
`evidencia/`: `ensayo-de-datos-d2060b89a.txt`, `ensayo-17-servicios.txt`, `memoria.txt`, `simulado-*.txt`. Capturas: ninguna, no hay cambio visual.

## No cubierto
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
