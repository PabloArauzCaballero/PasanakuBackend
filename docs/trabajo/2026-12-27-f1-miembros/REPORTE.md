> **AVANCE: 13 / 13 — 100 %.**

# Reporte — Quien atiende un negocio: el aviso que no se pudo aplicar

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/s6-archivos-20261226`
- Peldaño: verificado con PostgreSQL y Kafka reales en pruebas; sin regresión de todo el repo ni prueba en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las dos pruebas fallan con el código anterior | `integrationTest --tests '*CU155*'` | 2 en rojo · [salida](evidencia/pruebas.txt) |
| H1.S1.M2 | Un aviso que se entiende y no se aplica deja ese acceso negado, sin avanzar la versión; los siguientes se aplican | la misma | PASS |
| H1.S1.M3 | Si tampoco se puede marcar, una **baja** se reintenta sin tope y se aplica sola al arreglarse | `test`, `integrationTest` | PASS |
| H1.S1.M4 | Regresión del servicio, cobertura, formato, barrido, bóveda, criterios, regenerar | ver evidencia | PASS |
| H1.S1.M5 | ALR-60 dice qué buscar en la bitácora y cómo se corrige | `verificar_boveda.py` | PASS |
| H2.S1.M1 | Columna `version_sin_aplicar` desde el modelo; se agrega sobre una base con datos y se puede repetir | `aplicar.sql` dos veces | PASS · [salida](evidencia/migracion.txt) |
| H2.S1.M2 | La marca recuerda la versión que falló y crea la fila negada si no existía: nada anterior vuelve a abrir | `CU155SinVerificarRepositorioTest`, Kafka | PASS |
| H2.S1.M3 | Sin marca, cualquier cambio se reintenta sin tope (también `VENTAS` o rol desconocido); versión fuera de rango es ilegible | unitarias y Kafka | PASS |
| H2.S1.M4 | ALR-68 (accesos sin verificar) y ALR-69 (sin marcar) | `ensayo_metricas.py`, `probar_con_el_rol.py` | PASS |
| H2.S1.M5 | ALR-60 dice solo lo suyo; dos procedimientos nuevos | `verificar_boveda.py` | PASS |
| H2.S1.M6 | Regresión; cada parte del arreglo, deshecha, deja pruebas en rojo | ver evidencia | PASS · [regresión](evidencia/pruebas-h2.txt) · [deshaciendo](evidencia/mutaciones.txt) |
| H2.S1.M7 | Las alarmas son ALR-68 y ALR-69 (61 y 62 ya estaban tomados); ALR-68 tiene su caso de ensayo; el aviso de una persona que no existe queda en la cola muerta y no traba al siguiente | `ensayo_alarmas.sh`, `CU155CambioSinAplicarKafkaTest` | PASS · [ensayo](evidencia/ensayo-alr68.txt) |
| H2.S1.M8 | Con réplicas de dos versiones a la vez, el reproceso de lo que falló no deshace algo posterior, y la marca superada se limpia y no suena | `CU155SinVerificarRepositorioTest` | PASS · [sin el cambio](evidencia/replicas-sin-el-cambio.txt) |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[pruebas.txt](evidencia/pruebas.txt) (H1) · [pruebas-h2.txt](evidencia/pruebas-h2.txt) · [mutaciones.txt](evidencia/mutaciones.txt) ·
[migracion.txt](evidencia/migracion.txt). Sin cambio visual.

## No cubierto
- Una prueba en TEST, y la regresión de los servicios que no se tocaron
- La falla se provocó con un disparador en la base; no se ejercitó una columna o tabla ausente
- La cola muerta de este tema no tiene alarma propia: el aviso de una persona que no existe queda ahí sin avisar a nadie
- [pruebas-h2.txt](evidencia/pruebas-h2.txt) es salida anterior al renombrado: nombra los ids viejos

## Desvíos del plan
- Iba en una rama aparte; la coordinación pidió sumarlo a la rama de este encargo

## Riesgos residuales
- **Orden de despliegue: la columna va antes que el código.** El servicio nuevo no funciona sin `version_sin_aplicar`
- Mientras convivan réplicas de las dos versiones, la anterior puede abrir con un aviso tardío algo que sigue pendiente; queda
  contado en ALR-68 y el reproceso de lo pendiente lo cierra
- Si no se puede escribir la fila, el cambio se reintenta sin tope y **demora los avisos que siguen en esa partición**; si era
  una baja, ese acceso sigue como estaba hasta corregir la causa. Suena ALR-69
- ALR-69 depende de la métrica: con Prometheus caído no suena por sí sola (lo cubre ALR-38 para el servicio)
- Reprocesar la cola muerta intenta 3 veces por mensaje; agotadas, hace falta un cambio nuevo desde `publicidad`
- Un aviso ilegible (sin negocio, persona o versión válida) no se puede marcar: va a la cola muerta sin negar

## Decisiones y ambigüedades
- Un alta o cambio de rol que falla sobre una fila existente también la deja negada. Confirmado por la coordinación
- Se usa `activo` más `version_sin_aplicar`; la versión aplicada no avanza, así el reproceso corrige
- Si la persona del aviso no existe, no se insiste: no tiene acceso que negar
- La fila negada que se crea sin antecedente lleva el rol `VENTAS` (el que menos puede)
