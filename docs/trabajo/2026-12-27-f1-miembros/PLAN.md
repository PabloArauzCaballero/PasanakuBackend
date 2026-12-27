# Plan — Quien atiende un negocio: el aviso que no se pudo aplicar

- Fecha: 2026-12-27 · Repo: PasanakuBackend (`servicios/conversaciones`) · Base: `dev` (`4d162bbba`)
- Resultado observable: tras un aviso de miembro que no se pudo aplicar, esa persona no entra a ese negocio hasta que se
  aplique, y los avisos de las demás personas siguen su curso.
- Kill-test: dar de baja con la escritura fallando y comprobar que la bandeja sigue respondiendo.

## Alcance
- IN: consumidor de `miembro_de_socio_actualizado`, su réplica y su política de reintento; pruebas.
- OUT: esquema, otros temas, `comun-mensajeria`, publicidad.
- Ambigüedades: un alta o cambio de rol que falla sobre una fila existente también deja el acceso sin verificar (supuesto:
  ante la duda se niega). Confirmado por la coordinación el 2026-12-27.

## H1 — El acceso no queda abierto
**CA:** Dado un miembro activo, cuando su baja no se puede aplicar, entonces deja de entrar, el aviso queda para reprocesar y
los siguientes se aplican.
**DoD:** pruebas con PostgreSQL y Kafka reales en verde, rojas sin el cambio; `integrationTest`, `cobertura`, `spotlessCheck`,
`testBarrido`.
**Estado:** HECHO

### H1.S1 — Marcar y, si no se puede, insistir
**CA:** el del hito. **DoD:** el del hito.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba en rojo | La baja fallida deja el acceso abierto con el código actual | `integrationTest --tests '*CU155*'` falla | HECHO |
| H1.S1.M2 | Marcar sin verificar (fila inactiva, sin avanzar la versión) | Niega; el reproceso la corrige; un aviso viejo no toca uno nuevo | la misma, en verde | HECHO |
| H1.S1.M3 | Si tampoco se puede marcar, una baja se reintenta sin tope | No va a la cola de fallidos; se aplica al arreglarse | `test --tests '*ReintentoDeMiembros*'` e integración | HECHO |
| H1.S1.M5 | El procedimiento de la alarma dice qué mirar | ALR-60 nombra los dos mensajes de la bitácora | `verificar_boveda.py` | HECHO |
| H1.S1.M4 | Regresión y reporte | Todo en verde | comandos del hito | HECHO |

## H2 — Lo que pidió la revisión
**CA:** Dado un cambio de acceso que no se aplicó, cuando llegan otros avisos (viejos o nuevos), entonces no se abre con una
versión menor que la que falló, haya o no fila previa; si no se puede marcar, se insiste y suena una alarma.
**DoD:** integración con PostgreSQL y Kafka reales roja sin el cambio y verde con él; migración repetida sobre datos; ensayo de
métricas; consultas de alarmas con su rol; regresión.
**Estado:** HECHO

### H2.S1 — Marca con versión, reintento y alarmas
**CA:** el del hito. **DoD:** el del hito.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Columna `version_sin_aplicar` desde el modelo | Se agrega sobre una base con datos y se puede repetir | aplicar dos veces sobre datos; `regenerar.sh` | HECHO |
| H2.S1.M2 | Marca con versión, con o sin fila previa | No abre con versión menor; el reproceso la corrige | `CU155SinVerificarRepositorioTest` | HECHO |
| H2.S1.M3 | Sin marca, reintento sin tope para cualquier cambio; versión fuera de rango es ilegible | Con `VENTAS` o rol desconocido no se pierde | unitarias y Kafka | HECHO |
| H2.S1.M4 | Dos alarmas: accesos sin verificar (base) y sin marcar (métrica) | Suenan y callan | `ensayo_metricas.py`, `probar_con_el_rol.py`, prueba de la función | HECHO |
| H2.S1.M5 | Procedimientos con lo que de verdad pasa | ALR-60 no promete de más | `verificar_boveda.py` | HECHO |
| H2.S1.M6 | Regresión y reporte | Todo en verde | comandos del hito | HECHO |
| H2.S1.M7 | Ids libres (ALR-68 y ALR-69), caso de ALR-68 en `ensayo_alarmas.sh` y persona inexistente probada con Kafka | No se pisan ids; el aviso sin persona queda en la cola muerta | ensayo y `CU155CambioSinAplicarKafkaTest` | HECHO |
| H2.S1.M8 | No reabrir hacia atrás con réplicas de dos versiones, y limpiar la marca superada | El reproceso de v3 no pisa una v4 aplicada | `CU155SinVerificarRepositorioTest` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Insistir sin tope demora a los siguientes | Solo cuando ni siquiera se puede escribir la fila | Error en la bitácora en cada intento |
