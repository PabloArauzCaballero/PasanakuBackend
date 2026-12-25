# Runbook — Mensajes en la cola muerta de Kafka (`<tópico>.DLT`)

> Origen: B-13 / REV-12 (R12-01, R12-02, R12-12). Código: `plataforma/comun-mensajeria/.../ConfiguracionMensajeria.java`,
> `AvisoDeColaMuerta`, `ReprocesoDeColaMuerta`, `ReprocesoPorArranque`, `VerificadorDeColasMuertas`.

## Qué es

Cuando un consumidor (`@KafkaListener`) falla con un mismo mensaje, la plataforma reintenta con espera exponencial
(6 reintentos, 1 s → 30 s, ≈ 61 s; `aportaya.kafka.reintentos.*`). Agotados, el mensaje se publica en `<tópico>.DLT`
**y el consumidor sigue con el siguiente**. Lo ilegible (`IllegalArgumentException`) va a la DLT sin reintentos.
Nada se pierde: queda en la DLT hasta que alguien lo reprocese.

La DLT es **por tópico**, no por consumidor: si dos servicios consumen el mismo tópico, sus mensajes muertos caen en la
misma DLT, y reprocesar los vuelve a entregar a **todos** los consumidores de ese tópico. Es seguro porque todo
consumidor de la casa es idempotente por `event_id` (`evento_consumido`): quien ya lo había procesado lo descarta.

## Síntomas y métricas

| Señal | Qué significa |
| --- | --- |
| `aportaya_kafka_cola_muerta_total{topico}` sube; log `WARN cola muerta: topico=… offset=… event_id=… causa=…` | Un mensaje agotó sus reintentos y quedó en la DLT. El log nombra la CLASE del error, nunca el contenido. |
| `aportaya_kafka_cola_muerta_fallo_publicacion_total{topico}` sube; log `ERROR cola muerta: NO se pudo publicar en <tópico>.DLT` | **La partición está DETENIDA**: la DLT no existe (broker con `auto.create=false`). Nada se pierde, pero nada avanza detrás. Urgente. |
| `aportaya_kafka_cola_muerta_faltante` > 0; log `ERROR faltan N cola(s) muerta(s) en el broker: [...]` al arrancar | Faltan DLT para tópicos que el servicio escucha: el primer fallo va a detener la partición. |
| `aportaya_kafka_cola_muerta_estacionado_total{topico}` sube; log `reproceso: … queda ESTACIONADO` | Un mensaje llegó al tope de reprocesos (3 por omisión, `aportaya.kafka.reproceso.tope`): no se republica más; requiere revisión manual. |

**Alerta:** pendiente (DECISION_REQUIRED de operaciones: umbral, responsable y canal). Sugerencia a evaluar:
`fallo_publicacion` > 0 en 5 min → crítica; `cola_muerta` > 0 en 15 min → alta; `faltante` > 0 al arrancar → alta.

## Si falta la DLT (partición detenida)

```bash
# Crea (idempotente) los tópicos de negocio y las DLT de todos los tópicos consumidos (scripts/listar_topicos.py).
bash despliegue/host/crear-topicos.sh aportaya-kafka
```

La partición se destraba sola al existir la DLT: el mensaje fallido entra en ella y el consumidor sigue.

## Reprocesar una DLT (una vez corregida la causa)

1. **Corregir la causa primero** (permiso de base, dependencia caída, dato del catálogo). Reprocesar sin corregir solo
   devuelve el mensaje a la DLT y gasta uno de sus 3 reprocesos.
2. Ver qué hay en la DLT (solo identificadores; no copiar el cuerpo a tickets ni chats: regla 90.2):
   ```bash
   docker exec aportaya-kafka kafka-console-consumer --bootstrap-server kafka:9092 \
     --topic aportaya.<esquema>.<hecho>.DLT --from-beginning --timeout-ms 10000 \
     --property print.headers=true --property print.value=false
   ```
3. Correr el reproceso como proceso de una vez, con la imagen y la configuración del servicio que consume ese tópico
   (sin listeners, sin relevo del outbox; `run` no publica puertos). **No** agregar
   `SPRING_MAIN_WEB_APPLICATION_TYPE=none`: `identidad` no arranca sin web (comprobado el 2026-12-25):
   ```bash
   docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml run --rm --no-deps \
     -e APORTAYA_KAFKA_REPROCESO_TOPICO=aportaya.<esquema>.<hecho> \
     -e SPRING_KAFKA_LISTENER_AUTO_STARTUP=false \
     -e APORTAYA_OUTBOX_HABILITADO=false \
     <servicio>
   ```
   Termina solo. Código de salida `0`: todo republicado; `3`: hubo mensajes estacionados por el tope. El log dice
   `reproceso de cola muerta terminado: N republicado(s), M estacionado(s)`.
4. Verificar que el efecto ocurrió (la consulta de negocio que corresponda al tópico) y que la métrica `cola_muerta` no
   volvió a subir para ese tópico.
5. Registrar en el ticket del incidente: tópico, cantidad republicada/estacionada, causa corregida y quién lo corrió.

## Qué NO hacer

- No borrar la DLT ni sus mensajes: es la única copia del hecho que falló.
- No reprocesar en bucle: cada corrida se detiene en el offset final que encontró al empezar, y cada mensaje tiene tope
  de 3 reprocesos; un estacionado se mira a mano.
- No copiar cuerpos de mensajes a chats o tickets (pueden llevar importes y personas).
