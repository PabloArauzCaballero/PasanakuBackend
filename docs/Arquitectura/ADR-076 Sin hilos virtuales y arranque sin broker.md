---
tags:
  - arquitectura
  - adr
titulo: "ADR-076 — Sin hilos virtuales en Java 21, y arranque sin broker"
estado: propuesta
fecha: 2026-12-24
---

# ADR-076 — Sin hilos virtuales en Java 21, y arranque sin broker

> Enmienda a [[ADR-015 Lenguaje, runtime y framework]]: se conserva Java 21 y Spring MVC;
> se retira «sobre hilos virtuales».

## Contexto

Medido en TEST el 2026-12-24, con contenedores de 0,5 CPU y 512 MB:

- `nucleo-financiero`, `tarifas` y `transparencia` quedaron `unhealthy` sin recuperarse; los
  portadores (`ForkJoinPool-1-worker`) llevaban hilos virtuales dentro de `Selector.select`.
- Sin el nombre `kafka` resoluble, los servicios con `@KafkaListener` morían al arrancar y Docker
  los reiniciaba en bucle.

Con 0,5 CPU el planificador tiene **un** portador. En Java 21 quien bloquea dentro de
`synchronized` no lo suelta. La JVM compensa algunos bloqueos (entre ellos `select`) sumando
portadores, pero no todos.

## Decisión

1. **`spring.threads.virtual.enabled: false` en los 17 servicios y en el generador.** Los
   consumidores de Kafka y las tareas `@Scheduled` se fijan además en hilos de plataforma desde
   `comun-mensajeria`, aunque alguien vuelva a encender la propiedad.
2. **Valores heredados** (precedencia mínima): `server.tomcat.threads.max=50`,
   `spring.task.scheduling.pool.size=4`.
3. **Los oyentes arrancan cuando el broker contesta** (`ConectorDeOyentes`), con espera de 1 s que
   se duplica hasta 30 s (`aportaya.kafka.conexion.espera-maxima`).
4. **Sin broker el relevo no toma filas**: quedan `PENDIENTE` y no gastan intentos.
5. **Readiness no depende de Kafka.** Un corte no saca de servicio lo que no lo necesita: los casos
   de uso escriben en el outbox. Se vigila con `aportaya.kafka.broker.disponible` (0/1) y
   `aportaya.outbox.edad_mas_viejo_segundos`.

## Motivo

Un solo portador hace que cualquier anclaje detenga el proceso entero, incluida la salud. El
paralelismo que daban los hilos virtuales no compensa ese modo de fallo con 0,5 CPU.

## Evidencia

En `docs/trabajo/2026-12-24-hilos-kafka/evidencia/`:

- `antes-final.txt` / `verde.txt`: la prueba con un portador y ocho oyentes cuelga antes y
  responde después. **La prueba fija `maxPoolSize=1`**: con la compensación por defecto (256) el
  código anterior también pasa.
- `http-virtual-vs-plataforma.txt`: una sola petición bloqueada en `synchronized` deja sin respuesta
  a las demás en hilos virtuales, incluso con la compensación por defecto. Por eso tampoco el HTTP.
- `corrida-larga-sin-arreglo.txt`: con la imagen de producción **no** se reprodujo el cuelgue
  natural en unos 20 minutos. La causa exacta de que la compensación no alcanzara en TEST queda
  **sin demostrar**; la decisión retira la condición (consumidores sobre portadores) sea cual sea.

## Consecuencias

- El HTTP admite 50 peticiones simultáneas por réplica; las demás esperan en la cola de Tomcat.
- Cada hilo de plataforma cuesta memoria (medición en el reporte del trabajo).
- Hasta que Kafka conteste, los servicios que validan sesiones revocadas rechazan los tokens con
  sesión (ADR-030 §3, fallo del lado seguro). Arrancan y responden salud, pero eso sigue igual.
- Un corte a mitad de una publicación puede entregar un evento dos veces (al menos una vez,
  ADR-018): los consumidores ya son idempotentes.
- Queda un ejecutor virtual en `notificaciones/…/LlamadaAlProveedor.java`, declarado en el control.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Solo mover los consumidores y dejar HTTP virtual | Cualquier `synchronized` con bloqueo en una petición vuelve a tomar el único portador |
| Subir `jdk.virtualThreadScheduler.parallelism` | Se configura en el despliegue y solo aleja el límite |
| Java 24+ (JEP 491 quita ese anclaje) | No es LTS; se reevalúa al pasar a Java 25 |

## Cómo se verifica

- [x] `SinHilosVirtualesBarridoTest` (`./gradlew testBarrido`).
- [x] `ArranqueHilosKafkaTest` y `ArranqueSinKafkaTest` (`comun-mensajeria:integrationTest`).
