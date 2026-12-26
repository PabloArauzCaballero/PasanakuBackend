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
**Estado:** EN CURSO

### H1.S1 — Qué cambia
**CA:** la diferencia de despliegue está escrita, con el archivo que la respalda. **DoD:** diffs citados. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Diferencia de despliegue | cada rubro pedido tiene respuesta | `git diff 2dbb9fbc1 2dd060be4 -- <rubro>` | EN CURSO |
| H1.S1.M2 | Canales de Kafka | lista de canales nuevos, o ninguno | `listar_topicos.py` en los tres commits | TODO |

### H1.S2 — Datos
**CA:** el esquema nuevo no pierde filas y es repetible. **DoD:** `ensayo/datos.sh`. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Esquema dos veces desde `test` y contra base nueva | 0 filas perdidas, 0 cambios en la segunda, 0 deriva | `bash ensayo/datos.sh origin/test 2dd060be4 <salida>` | TODO |
| H1.S2.M2 | Corrección 304 con entregas de todos los casos | toca solo las pagadas con orden acreditada y sin datos | guion con casos correcto, límite e inválido | TODO |
| H1.S2.M3 | Comparación de ramas (275) | cada commit afuera tiene su motivo | `ensayo/comparar-ramas/` | TODO |

### H1.S3 — Documentos
**CA:** guía, hoja y aviso describen un solo pase. **DoD:** ver cada fila. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | `HOJA-CORTA.md` | una página, sin jerga | `wc -w` y lectura | TODO |
| H1.S3.M2 | Destino en una sola variable | ningún PR ni commit de destino suelto | `grep` | TODO |
| H1.S3.M3 | Guiones que juntan comandos | mismos frenos y respaldo que la guía | corrida contra base y Docker sintéticos | TODO |
| H1.S3.M4 | `piezas` para el pase completo | `SEGUIR` con el destino, `PARAR` con `2dbb9fbc1` | `piezas` en los dos | TODO |
| H1.S3.M5 | Guía, hoja de la persona, variables, plan y aviso | sin contradicciones con el pase único | `grep` de «paso 2» | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Entra una tercera tanda | el destino cambia | variable única y guion que repite el ensayo |
| El servidor real no se puede probar | tiempos y Coolify sin verificar | dicho en «No cubierto» |
