# Plan — Ensayo de caos y encolador (N3)

- Fecha: 2026-12-24 · Repo: pasanakubackend · Rama: `claude/n3-caos-20261224` (sale de `origin/dev` @ a1839f59f)
- Predecesor: incidente de TEST del 2026-12-24 (Kafka apagado día y medio; 11 servicios en bucle, 3 colgados)
- Resultado observable: cualquiera corre un guion y obtiene la tabla de qué pasa con el stack ante cada caída real
- Kill-test: si el guion no para contenedores de verdad o no comprueba dinero tras la caída, no está hecho

## Alcance
- IN: `despliegue/ensayos/caos/`, auditoría de `@KafkaListener`, correcciones en `servicios/**` (sin `application.yml`) con prueba,
  `docs/trabajo/2026-12-24-caos/`.
- OUT: `plataforma/**` y `application*.yml` (rama N1: solo se describen), vigía del host (rama N2), servidores reales, fusiones.
- Ambigüedades: «los mismos límites de TEST» = `cpus 0.5` y `memory 512m` del `docker-compose.coolify.yml`, sin pisar
  `JAVA_TOOL_OPTIONS` (el override del ensayo D3 pone 320m y Xmx144m: no sirve para este fin). Supuesto a confirmar con Pablo.
- Desviación declarada: los jar se compilan una vez en el host y la imagen se arma con la etapa `runtime` de
  `despliegue/Dockerfile` (mismo contenido de ejecución; 17 builds de Gradle dentro de Docker no caben en el turno).
  MinIO no se puede bajar en este entorno: se sustituye por un relleno; la subida de archivos queda sin probar (regla 65).

## H1 — Guion repetible
**CA:** dado Docker, cuando se corre el guion, entonces el stack completo queda sano con límites de TEST y cada caso se ejecuta y mide.
**DoD:** salida del guion en `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Imágenes de los 17 servicios, esquema y kong | existen `aportaya/*:test` | `docker images` | HECHO |
| H1.S1.M2 | `arranque_completo.sh` corre sobre `dev` | llega a readiness | salida del guion | HECHO |
| H1.S1.M3 | Guion `caos.sh` + medidor | mide salud, reinicios, outbox, lag, DLT, dinero | `bash -n` + corrida base | HECHO |

## H2 — Caídas sobre `dev`
**CA:** cada caso reporta recuperó solo / segundos / perdidos / duplicados. **DoD:** tabla + JSON. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Kafka parado 5 min y vuelto | medido | `caos.sh kafka-5min` | HECHO |
| H2.S1.M2 | Kafka ausente al arrancar | medido | `caos.sh kafka-ausente` | HECHO |
| H2.S1.M3 | Postgres reiniciado | medido | `caos.sh postgres` | HECHO |
| H2.S1.M4 | pgbouncer reiniciado | medido | `caos.sh pgbouncer` | HECHO |
| H2.S1.M5 | Redis parado | medido | `caos.sh redis` | HECHO |
| H2.S1.M6 | identidad parado | medido | `caos.sh identidad` | HECHO |
| H2.S1.M7 | Consumidor muerto a mitad de mensaje | medido, sin duplicar | `caos.sh consumidor` | HECHO |
| H2.S1.M8 | Todo el stack reiniciado a la vez | medido | `caos.sh todo` | HECHO |
| H2.S2.M1 | Carga ligera sostenida ≥ 30 min | ningún servicio colgado | `caos.sh carga 30` | HECHO |

## H3 — Contraste con la rama N1
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Repetir sobre `claude/n1-hilos-kafka-20261224` si existe | tabla comparada | `caos.sh` sobre esa rama | HECHO |

## H4 — Auditoría de consumidores
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Productor, tópico declarado, DLT, sin descarte silencioso, idempotencia por cada `@KafkaListener` | lista con archivo:línea | `CONSUMIDORES.md` | HECHO |

## H5 — Correcciones de producto en `servicios/`
**CA:** cada fallo hallado queda corregido con prueba, o registrado con quién decide. **DoD:** pruebas en rojo sin el arreglo y verdes con él. **Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | D1 reverso antes que su recargo | el fondo no se acredita | `CUIngresoAlFondoTest` | HECHO |
| H5.S1.M2 | D4 colas muertas que faltaban | 3 tópicos con `.DLT` | `test_listar_topicos.py` | HECHO |
| H5.S1.M3 | D6 KYC resuelta antes que iniciada | la cuenta se activa | `CUActivacionPorKycTest` | HECHO |
| H5.S1.M4 | D11 ingresos simultáneos matan a identidad | ráfagas sin reinicios | `Argon2HasheadorCupoTest` + `rafaga.py` | HECHO |
| H5.S1.M5 | D3 reembolso de cobro QR | billetera y mayor revierten | — | BLOQUEADO (DECISION_REQUIRED) |
| H5.S1.M6 | D5 oyentes sin productor | el hecho se publica o se quita el oyente | — | BLOQUEADO (decisión de producto) |
| H5.S1.M7 | D9 y D10 sin registro durable | queda registro consultable | — | TODO |

## H6 — Entrega
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | REPORTE.md, tabla de resultados y PR contra `dev` | PR abierto | enlace | HECHO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| 4 CPU para 17 servicios a 0,5 CPU: arranque lento | medir y declararlo; no subir límites |
| Sin MinIO | relleno; declarado |
