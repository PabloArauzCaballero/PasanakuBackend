<!-- Texto del PR de Kafka. NO está abierto: va entre TEST y producción. Rama: claude/d1-pases-20261225-h6 → dev -->
## Qué cambia

Kafka pasa de `cp-kafka:7.7.1` a `cp-kafka:8.2.5` (Kafka 4.2), que trae corregidos los avisos de seguridad abiertos del servidor de mensajes. Solo cambia la imagen, en 8 archivos. Los servicios siguen con su cliente actual.

## Cómo se probó

- Con los 17 servicios arriba y sobre los mismos datos: subir, volver a 7.7.1 y subir otra vez. 370 canales, ningún mensaje ni posición de lectura perdidos, y ningún servicio reiniciado. Kafka queda sano en 14 a 19 segundos.
- Con 8.2.5: 467 eventos vueltos a publicar y leídos, nada en las colas de error, y el mayor y las billeteras sin cambios.
- `probar_kafka_estado.sh`: sin fallos.

## Antes de fusionar

- [ ] TEST ya hizo el pase y está sano.
- [ ] Copia del volumen de Kafka, con el servicio detenido.
- [ ] No correr `kafka-features upgrade`: mientras no se corra, se puede volver a 7.7.1.

## No cubierto

- El servidor, su volumen real y su espacio en disco.
- La vuelta atrás **después** de `kafka-features upgrade`: solo se vuelve con la copia.

Plan y evidencia: rama `claude/d1-pases-20261225`, `docs/trabajo/2026-12-25-d1-pases/`.
