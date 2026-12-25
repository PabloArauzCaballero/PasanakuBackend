> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Una operación sin tarifa se rechaza; lo gratuito está escrito

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h18` (sobre #1059)
- Peldaño: `TESTED` con PostgreSQL y rol reales, y el pacto probado de los dos lados. Falta el recorrido con los dos servicios juntos.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La venta en la tienda tiene su concepto gratuito (`COM_COMPRA`). Sembrarlo otra vez no agrega nada | `sembrar.sql` dos veces | rc=0 |
| H1.S1.M2 | Sin concepto, `tarifas` contesta 422 AP-CU30-01 y ya no dice «gratuita» | `*CU30*` | PASS |
| H1.S1.M3 | `nucleo-financiero` rechaza esa operación sin mover plata y deja en el log qué tarifa falta | `*Cotizador*`, `*PactoTarifas*` | PASS |
| H1.S1.M4 | Control de CI: cada operación que un servicio cotiza tiene su tarifa sembrada (10 comprobadas) | `python3 scripts/verificar_tarifas.py`, y `--self-test` | rc=0 |
| H1.S1.M5 | Regresión de los dos servicios y `auditoria`, y barrido del repo | cinco corredores, `testBarrido` | 0 fallas |

## A medias
ninguna

## Pendiente
ninguna

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos | No cambian: lo que hoy es gratis cotiza 0,00 con su concepto y se asienta igual |
| Idempotencia | Un rechazo no guarda nada: repetir con la misma clave después de cargar la tarifa funciona |
| Cuadre y reversa | No cambian |
| Redondeo | No cambia |

## Microservicios (regla 98.8)
- **Contrato:** cambia lo que significa AP-CU30-01, por eso `tarifas` pasa a 6.0.0 y el pacto tiene su prueba de los dos lados.
- **Orden de despliegue:** semilla, `tarifas`, `nucleo-financiero`. Al revés, las ventas de la tienda quedan esperando con el saldo retenido, y se retoman solas al sembrar.

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- El recorrido con los dos servicios desplegados, y TEST.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- **El simulador público de costos (`apps/web`, `/tarifas`) pregunta por operaciones que no existen** (`ENTREGA_FONDO`, `ORDEN_RECARGA`, `ORDEN_RETIRO`). Hoy contesta «no tiene comisión», también para cobrar el turno, que sí cobra. Con este cambio va a mostrar un error en vez de un dato falso. Hay que corregirlo antes de publicar la web; no es de este carril.

## Decisiones y ambigüedades
- Vender en la tienda sigue sin comisión: es lo que pasa hoy, ahora escrito.
- Ambigüedades: ninguna.
