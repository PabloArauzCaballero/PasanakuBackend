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
   (sin abrir ningún puerto, sin listeners, sin relevo del outbox). Va `SERVER_PORT=-1` y no
   `SPRING_MAIN_WEB_APPLICATION_TYPE=none`: sin web el servicio no arranca, porque el control de permisos necesita las rutas:
   ```bash
   docker compose -f despliegue/compose/base.yml -f despliegue/compose/servicios.yml run --rm --no-deps \
     -e APORTAYA_KAFKA_REPROCESO_TOPICO=aportaya.<esquema>.<hecho> \
     -e SERVER_PORT=-1 \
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

## Caso: grupos sin sellar (CU-72, 2026-12-25)

Hasta el arreglo, el primer sello de **todo** grupo fallaba y su aviso quedaba en la cola muerta. Recuperarlos:

1. Desplegar primero `nucleo-financiero` (trae `GET /contabilidad/grupos/{id}/hechos/primero`) y después `transparencia`.
   Al revés no se pierde nada: los avisos esperan en la cola muerta.
2. Reprocesar, en este orden, con la imagen de `transparencia` (comando de la sección anterior):
   `aportaya.aportes.periodo_recaudado`, `aportaya.entregas.desembolso_acreditado`, `aportaya.garantia.disolucion_cerrada`.
3. **Esos tópicos los escuchan también otros servicios.** Reprocesar les vuelve a entregar el aviso y lo descartan por
   `event_id`. No hace falta pararlos.
4. Buscar asientos que no estén en ningún bloque:
   ```sql
   select a.grupo_id, count(*) as sin_sellar, min(a.fecha) as desde, max(a.fecha) as hasta
     from nucleo_financiero.asiento_contable a
    where a.grupo_id is not null and a.estado <> 'BORRADOR' and a.origen_tipo in ('PAGO', 'ENTREGA', 'COBERTURA')
      and not exists (select 1 from transparencia.registro_sellado r
                        join transparencia.bloque_transparencia b on b.id = r.bloque_id
                       where b.grupo_id = a.grupo_id and r.resumen_publico ->> 'asientoId' = a.id::text)
    group by a.grupo_id;
   ```
   Es normal que aparezcan los del período en curso. Los de un grupo **cerrado** no se sellan solos, porque no llega otro
   aviso: sellarlos a mano con `POST /reputacion/bloques/desde-el-mayor`. El control diario hace esta cuenta solo (04:25 de
   La Paz), deja un WARN con los grupos y publica `aportaya_transparencia_control_del_sello_asientos_sin_sellar` y
   `..._ultimo_exito_epoch_segundos`. Mira lo que tiene más de 7 días si al grupo no le queda ninguna
   cuota por cobrar, y más de 75 si le queda alguna. Las dos medidas faltan desde un reinicio hasta la primera corrida buena. Se corre con un usuario de solo lectura; ningún servicio lee el esquema de otro.
5. Verificar la cadena de un grupo con `GET /publico/grupos/{grupoId}/verificacion`.

Reprocesar más de una vez no repite bloques: la marca se toma por período, entrega o disolución, y una ventana ya sellada se
rechaza. Los avisos de un grupo pueden sellarse fuera de orden: el más nuevo cubre todo lo anterior y los viejos quedan
como «ya cubierto».

**Un aviso que vuelve a la cola muerta con `HechosRechazados`** no se arregla reprocesando: el código dice qué rechazó el
núcleo o aportes. **Con «bloque vacío»** el mayor todavía no tiene asientos en esa ventana: revisar primero que el núcleo
haya consumido los avisos de ese grupo.
