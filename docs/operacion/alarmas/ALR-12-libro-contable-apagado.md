# ALR-12 · El registro contable automático está apagado

Regla: `despliegue/alertas/reglas.yml` (`ALR-12`, severidad CRITICA). Responsable: rol `SYSTEMS_ADMIN`.
Escala a: `TESORERIA`. Los dos reciben el aviso en la campana del backoffice. Umbral **provisorio**.

> **Todavía no vigila.** `nucleo-financiero` empieza a publicar esta medida con #1032, que entra en PRODUCCIÓN. Hasta entonces,
> en TEST la regla está puesta pero no tiene qué mirar: no suena nunca, aunque el registro esté apagado. Una entrega pagada sin
> asiento la avisa ALR-11.

## Síntomas

- `nucleo-financiero` informa apagado uno de sus consumos de dinero. La plata se mueve y el libro no se entera.

## Diagnóstico

1. En Grafana, `aportaya_mayor_consumo_encendido` en 0; la etiqueta `consumo` dice cuál.
2. En las variables del entorno, la que corresponde a ese consumo: `asientos` es `CONSUMO_DE_ASIENTOS_HABILITADO` y `aportes` es `CONSUMO_DE_APORTES_HABILITADO`.
3. Preguntar quién la cambió y por qué antes de tocarla.

## Acciones seguras

- Volver a poner la variable en `true` y reiniciar `nucleo-financiero`. Al arrancar lee lo que quedó pendiente en Kafka.
- Si se apagó porque un mapeo de cuentas estaba mal, corregir primero el mapeo con Contabilidad.

## Recuperación

- Automática al reiniciar, mientras los eventos sigan retenidos en Kafka (7 días, si no se cambió). Pasado ese plazo hay que volver a publicarlos.

## Validación

- La métrica vuelve a 1 y ALR-11 se resuelve sola cuando se procesa lo atrasado.

## Escalamiento

- Si estuvo apagado más de un día: responsable de Tesorería y Contabilidad, antes de cerrar el período.
