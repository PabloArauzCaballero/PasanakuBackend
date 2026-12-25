# Reporte — Ensayo de caos y encolador (N3)

> **AVANCE: 19 / 22 — 86,4 %.** Las ocho caídas y la carga pasan sin perder ni duplicar dinero. Quedan sin corregir
> D3 (reembolso QR, decisión de Contabilidad), D5 (dos oyentes sin productor) y D9/D10 (menores).

**Lo urgente:** N1 ya está en `dev` (PR #990). Con ella, **4 ingresos simultáneos matan a `identidad` por memoria**
(512 MB) y todos reciben 503. Corregido en esta rama (D11). Conviene no desplegar `dev` a TEST sin este arreglo.

- Fecha: 2026-12-24 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/n3-caos-20261224` (sale de `dev` @ a1839f59f)
- Peldaño: `VERIFIED` para las caídas (contenedores parados de verdad) y para D11 (ráfaga real). D1, D4 y D6: `TESTED`.
  Regresión de `identidad` y `garantia` en verde. No hay E2E de UI ni regresión de los otros servicios.

## Resultados sobre `dev` (0,5 CPU, 512 MB, 17 servicios + Kong)

Segundos desde que se devuelve la dependencia. «Drenado» = sanos, outbox sin pendientes, sin atraso, todos los grupos
con consumidor. Perdidos/duplicados: aportes de prueba, cada uno enviado dos veces con la misma `Idempotency-Key`.

| Caso | ¿Recuperó solo? | s hasta sanos | s hasta drenado | Reinicios | Perdidos | Duplicados |
|---|---|---|---|---|---|---|
| Kafka parado 5 min | sí (18/18 sanos todo el tiempo) | 15 | 92 | 0 | 0 | 0 |
| **Kafka ausente al arrancar** | sí, pero **en bucle mientras falta: 7/18 sanos a los 300 s** | 51 | 85 | **84 (11 servicios)** | 0 | 0 |
| Postgres reiniciado | sí | 10 | 15 | 0 | 0 | 0 |
| PgBouncer reiniciado | sí | 0 | 5 | 0 | 0 | 0 |
| Redis parado 90 s | sí | 0 | 6 | 0 | 0 | 0 |
| identidad parado 90 s | sí | 62 | 68 | 0 | 0 | 0 |
| Consumidor muerto (kill -9) a mitad de mensaje | sí | 73 | 78 | 1 (el muerto) | 0 | 0 |
| Todo reiniciado a la vez | sí | 36 | 74 | 0 | 0 | 0 |
| Carga ligera 30 min (122 aportes) | 18/18 en cada foto | — | — | 0 | 0 | 0 |

En todos: 0 asientos con debe≠haber, 0 transacciones aplicadas dos veces, 0 eventos `FALLIDO`.
JSON con las fotos antes/durante/después en `evidencia/dev/`.

## Contraste con la rama N1 (`claude/n1-hilos-kafka-20261224` @ 7eb0b3cdf, ya mezclada en `dev`)

| Caso | dev antes: sanos / drenado / reinicios | N1: sanos / drenado / reinicios | N1: perdidos / duplicados |
|---|---|---|---|
| Kafka parado 5 min | 15 / 92 / 0 | 20 / 45 / 0 | 0 / 0 |
| **Kafka ausente al arrancar** | 51 / 85 / **84** (7/18 sanos a los 300 s) | 25 / 136 / **0** (18/18 a los 143 s) | 0 / 0 |
| Postgres reiniciado | 10 / 15 / 0 | 0 / 5 / 0 | 0 / 0 |
| PgBouncer reiniciado | 0 / 5 / 0 | 0 / 5 / 0 | 0 / 0 |
| Redis parado | 0 / 6 / 0 | 0 / 5 / 0 | 0 / 0 |
| identidad parado | 62 / 68 / 0 | 62 / 67 / 0 | 0 / 0 |
| Consumidor muerto a mitad | 73 / 78 / 1 | 62 / 66 / 1 | 0 / 0 |
| Todo a la vez | 36 / 74 / 0 | 31 / 66 / 0 | 0 / 0 |
| Carga 30 min | pasa (122 aportes) | **falla: cortada a los 7 min, `identidad` muerta por OOM** | — |

**Rama final** (`dev` con N1 + arreglos de esta rama): Kafka ausente 22 / 144 / 0 reinicios; carga 30 min
**124 aportes, 0 perdidos, 0 duplicados, 18/18, 0 reinicios**. Los otros siete casos no se repitieron en esta rama.

### D11 · ingresos simultáneos contra `identidad` (`rafaga.py`, 512 MB)

| Versión | Ráfagas de 4 | Ráfagas de 8 |
|---|---|---|
| `dev` antes de N1 | 4/4 sin reinicios | 3 sin reinicios y **1 con OOM** |
| N1 | **3/3 con OOM** (503 a todos) | **1/1 con OOM** |
| N1 + cupo de Argon2 | 3/3 sin reinicios | 3/3 sin reinicios (pico 474 MB) |

Causa (inferida, coherente con lo medido): Argon2id reserva 64 MB nativos por cálculo; con hilos virtuales y 0,5 CPU salían
casi de a uno, con hilos de plataforma se solapan. Arreglo: `Argon2Hasheador` con un cupo por procesador.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Imágenes de 17 servicios, esquema y Kong | `construir_imagenes_rapido.sh` | 17 `imagen aportaya/…:test`, `FIN rc=0` |
| H1.S1.M2 | El stack completo levanta con límites de TEST | `arriba.sh` + `reanudar.sh` | 18 `healthy`, `FIN rc=0` |
| H1.S1.M3 | Guion de casos, carga y tabla | `caos.py base` | 18/18, 35 grupos, 0 en DLT |
| H2.S1.M1–M8 | Las ocho caídas | `caos.py <caso>` | tabla de arriba |
| H3.S1.M1 | Contraste con N1 | `caos.py` sobre esa rama | tabla de arriba; `evidencia/n1/`, `evidencia/n3/` |
| H5 D11 | Cupo de Argon2 en identidad | `Argon2HasheadorCupoTest`; `rafaga.py 4 4 4 8 8 8` | 2/2; 6 ráfagas sin reinicios |
| Regresión | identidad y garantía completas | `./gradlew …:test …:integrationTest …:webTest …:spotlessCheck` | 956 y 427 pruebas, 0 fallos, 0 saltadas (tras mezclar `dev` @ b95f22c96) |
| H6.S1.M1 | Reporte, tabla y PR contra `dev` | — | PR de esta rama |
| H2.S2.M1 | Carga sostenida 30 min | `caos.py carga 30` | `perdidos 0, duplicados 0, sanos_min 18/18` |
| H4.S1.M1 | Auditoría de los 42 consumidores | [CONSUMIDORES.md](./CONSUMIDORES.md) | 3 corregidos, 1 decisión, resto descrito |
| H5 D1 | Reverso antes que su recargo ya no se pierde (garantía) | `:servicios:garantia:integrationTest --tests '*CUIngresoAlFondoTest'` | 13/13; sin el arreglo, 2 fallan |
| H5 D6 | KYC aprobada antes que la «iniciada» activa (identidad) | `:servicios:identidad:integrationTest --tests '*CUActivacionPorKycTest'` | 5/5; sin el arreglo, 1 falla |
| H5 D4 | Las 3 colas muertas que faltaban se crean | `python3 -I scripts/test_listar_topicos.py` | antes `3 FALLAS`, ahora `OK` (73 consumidos, 73 DLT) |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H5.S1.M5 (D3) | BLOQUEADO | Pablo / Contabilidad: la contrapartida del reembolso de un cobro QR |
| H5.S1.M6 (D5) | BLOQUEADO | Pablo: publicar `sorteo_revelado` y `habilitacion_revocada` o quitar los oyentes |
| H5.S1.M7 (D9, D10) | TODO | priorizarlo; hoy dejan `WARN` |

## Para N1 / plataforma (`plataforma/` y `application.yml`, no tocados)

1. **Bucle de reinicio sin Kafka** (el incidente, reproducido en `dev` y **resuelto por N1**). `caos.py kafka-ausente`. Causa literal:
   `ConfigException: No resolvable bootstrap urls given in bootstrap.servers` al construir el consumidor (con el
   contenedor parado, `kafka` no resuelve). `evidencia/dev/kafka-ausente-causa-del-bucle.txt`. Mientras dura, los pagos
   responden 401.
0. **Sigue abierto con N1:** tras reiniciar **sin** Kafka los 18 quedan `healthy` pero **toda petición con sesión responde
   401** hasta que Kafka vuelve (la lista de revocaciones falla cerrado, ADR-030 §3). Es por diseño; hay que decidir si
   es aceptable en una caída larga como la del incidente. Reproducción: `caos.py kafka-ausente`, respuestas «durante».
2. **`auto-offset-reset: earliest` falta** en `entregas`, `garantia`, `transparencia`, `publicidad` y `auditoria`
   (`application.yml`). Reproducción: publicar en un tópico que escucha, borrar el grupo
   (`kafka-consumer-groups --delete`) con el servicio apagado y arrancarlo: el mensaje no se procesa. (Por lectura;
   no la ejecuté.)
3. **El manejador de errores ignora `REINTENTAR_EN_SEGUNDOS`** (~61 s y a DLT): «grupo perfecto» pide 300 s.
4. **Para N2 (vigía):** con Kafka parado los 18 siguieron `healthy`: el healthcheck de readiness no ve a Kafka ni a
   un consumidor colgado. Hay que mirar atraso y grupos sin miembros, como hace `caos.py`.

## Evidencia

- `evidencia/dev/*.json`: una foto por momento de cada caso (salud, reinicios, outbox, atraso, grupos, DLT, mayor).
- `evidencia/arranque-caos-dev.txt`, `evidencia/pruebas-d1-d6.txt`, `evidencia/log-caos-dev-entregas.txt`.
- Capturas: ninguna (sin cambio visual).

## No cubierto

- **El OOM solo se probó por ingresos.** Alta de usuario y cambio de clave usan el mismo cupo, sin ráfaga propia.
  El margen queda corto (474 de 512 MB): conviene que Pablo evalúe subir la memoria de `identidad`.
- **MinIO**: la imagen no se puede bajar aquí; relleno que solo pasa el healthcheck. Subida de archivos sin probar.
- **Kafka de un nodo**, sin réplicas; sin Coolify ni Traefik; sin caída del host real.
- El dinero ejercitado es **el aporte con saldo** (aportes → núcleo → garantía/notificaciones). No entregas, recargas,
  reembolsos ni cobros QR.
- Los consumidores apagados por omisión (entregas, asientos, socios) no se ejercitaron.
- Las imágenes se armaron sin `apt-get` (parches de sistema) y con los jar del host.
- En `dev`, **todo `periodo_recaudado` acabó en la DLT de `transparencia`** (37 en la carga): el ensayo no le crea la
  cuenta de servicio y `HechosDelMayorPorHttp` responde «no se sabe» sin token. **No es un fallo de caos**, pero si en
  TEST faltan `TRANSPARENCIA_SERVICIO_*` pasa lo mismo: conviene mirarlo. Ese atraso puede inflar los «s hasta drenado»
  en hasta ~60 s.

## Desvíos del plan

- Imágenes por la vía rápida (declarado en el plan).
- El ensayo D3 (`arranque_completo.sh` e `integracion/`) estaba desactualizado y hubo que completarlo: override sin
  `otel-collector`/`prometheus` (salía con código 10), sin `JWT_CLAVE_FIRMA` ni semilla TOTP de entregas, `000000` ya no
  vale, `capacidad_respaldo` ya no existe y la ruta de pago antigua responde 410. `integracion/` **no se arregló**.
- La sesión se reinició a las 02:10 y se llevó el demonio de Docker: se repitió el caso `postgres`.
- Kafka del ensayo murió por OOM (tope 640 MB, con las herramientas de medición dentro): se subió a 1200 MB
  (`infra-caos.yml`). Los límites de los servicios no se tocaron.

## Riesgos residuales

- D3 (abajo) deja billetera y mayor sin reversa en un reembolso de cobro QR.
- Tras matar un proceso, eventos en `TOMADO` esperan hasta 5 min (`backoff-tope`) para retomarse: se vio con 49 tras el
  reinicio general. No se pierden.
- La marca nueva de garantía escribe una fila en `evento_consumido` por cada transacción reversada.

## Decisiones y ambigüedades

- Cupo de Argon2 = procesadores que ve la JVM (1 con 0,5 CPU): las esperas de ingreso se encolan. Ajustable con
  `aportaya.seguridad.hashes-simultaneos`.
- **DECISION_REQUIRED (Pablo / Contabilidad) — D3:** ¿el reembolso de un aporte cobrado por QR debe revertir billetera y
  mayor contra la cuenta puente (espejo del cobro)? Hoy responde `CANAL_SIN_BILLETERA` y no escribe nada. No lo cambié.
- Supuesto: «mismos límites de TEST» = `cpus 0.5` y `512m` del compose, sin pisar `JAVA_TOOL_OPTIONS`.
- D5: `grupos.sorteo_revelado` y `organizador.habilitacion_revocada` se escuchan y nadie los publica (Pablo).
