# Plan — Guía del pase completo a TEST y ensayo de datos

- Fecha: 2026-12-26 · Repos afectados: pasanakubackend (solo `docs/`) · Predecesor: `docs/trabajo/2026-12-25-d1-pases/`
- Resultado observable: quien opera el servidor hace UN solo pase el domingo 27/12, con el paso 1 y las dos tandas de hoy, siguiendo una hoja corta.
- Kill-test: buscar en la guía el commit o el PR viejo como destino, o correr `piezas` contra el destino y que diga `PARAR`.
- Código comparado: de `2dbb9fbc1` (guía anterior) a `2dd060be4` (PR #1205). Destino final: una sola variable.

## Alcance
- IN: `docs/trabajo/2026-12-25-d1-pases/` y esta carpeta.
- OUT: código, `test`, `dev`, el PR #1203, ramas ajenas, el servidor. El ensayo de servicios es de la otra sesión (`claude/s1-ensayo-pase-completo-20261226`).
- Ambigüedades registradas: número del PR del pase completo, sin definir. Supuesto: lo pone la orquestadora; queda en una sola variable.

## H1 — La persona del servidor puede hacer un solo pase con todo
**CA:** Dado el servidor con TEST en `2cb096d08`, cuando la persona sigue la hoja corta, entonces cada paso dice `SEGUIR` o `PARAR` y termina con el código final.
**DoD:** guiones ejercitados contra una base sintética; ensayo de datos sin pérdida; reporte escrito.
**Estado:** A MEDIAS. Falta el pase en el servidor real; todo lo preparable está hecho

### H1.S1 — Qué cambia
**CA:** la diferencia de despliegue está escrita, con el archivo que la respalda. **DoD:** diffs citados. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Diferencia de despliegue | cada rubro pedido tiene respuesta | `git diff 2dbb9fbc1 2dd060be4 -- <rubro>` | HECHO |
| H1.S1.M2 | Canales de Kafka | lista de canales nuevos, o ninguno | `listar_topicos.py` en los tres commits | HECHO |

### H1.S2 — Datos
**CA:** el esquema nuevo no pierde filas y es repetible. **DoD:** `ensayo/datos.sh`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Esquema dos veces desde `test` y contra base nueva | 0 filas perdidas, 0 cambios en la segunda, 0 deriva | `bash ensayo/datos.sh origin/test 2dd060be4 <salida>` | HECHO |
| H1.S2.M2 | Corrección 304 con entregas de todos los casos | toca solo las pagadas con orden acreditada y sin datos | guion con casos correcto, límite e inválido | HECHO |
| H1.S2.M3 | Comparación de ramas (275) | cada commit afuera tiene su motivo | `ensayo/comparar-ramas/` | HECHO |

### H1.S3 — Documentos
**CA:** guía, hoja y aviso describen un solo pase. **DoD:** ver cada fila. **Estado:** A MEDIAS (falta H1.S3.M7)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | `HOJA-CORTA.md` | una página, sin jerga | `wc -w` y lectura | HECHO |
| H1.S3.M2 | Destino en una sola variable | ningún PR ni commit de destino suelto | `grep` | HECHO |
| H1.S3.M3 | Guiones que juntan comandos | mismos frenos y respaldo que la guía | corrida contra base y Docker sintéticos | HECHO |
| H1.S3.M4 | `piezas` para el pase completo | `SEGUIR` con el destino, `PARAR` con `2dbb9fbc1` | `piezas` en los dos | HECHO |
| H1.S3.M5 | Guía, hoja de la persona, variables, plan y aviso | sin contradicciones con el pase único | `grep` de «paso 2» | HECHO |
| H1.S3.M6 | Etapas `cuentas`, `cerrar`, `desplegar`, `volver` y `reabrir` en un servidor simulado | terminan en `SEGUIR`, y se niegan fuera de orden | cadena completa contra PostgreSQL real y Docker, Coolify y Kafka simulados | HECHO |
| H1.S3.M7 | Etapas `preparar`, `comprobar`, `confirmar` y `abrir` con servicios de verdad | terminan en `SEGUIR` | correrlas en el servidor | A MEDIAS: los comandos corren y sus juicios se probaron con salidas de ejemplo; contra servicios reales, no |
| H1.S3.M8 | Paso 1 fijado a un commit y comprobado | se niega con otra cosa que un commit completo, o si un archivo cambió | `instalar.sh` desde GitHub, y casos inválidos | HECHO |
| H1.S3.M9 | Cada etapa se puede repetir después de un corte | `kill -9` en cada comando que cambia algo, y al repetir `SEGUIR` | `serie-de-cortes.sh` | A MEDIAS: pasó con `bdd403577`; falta repetirla con `489fa6b9b` |
| H1.S3.M10 | Cada freno da `PARAR` | 18 fallas puestas a propósito | `frenos.sh` | A MEDIAS: pasó con `bdd403577`; falta repetirla con `489fa6b9b` |
| H1.S3.M11 | Listas simuladas (216), solo si el código las trae | `PARAR` si faltan o el perfil no es local ni test | `cargadas` con y sin `ed6dd4f3d` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Entra una tercera tanda | el destino cambia | variable única y guion que repite el ensayo |
| El servidor real no se puede probar | tiempos y Coolify sin verificar | dicho en «No cubierto» |
