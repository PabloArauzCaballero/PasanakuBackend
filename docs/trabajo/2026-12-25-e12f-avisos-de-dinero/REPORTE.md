> **AVANCE: 14 / 15 — 93,3 %.**

# Reporte — La persona se entera cuando su plata se mueve (E12 · 6)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225-h6` · Peldaño: `REGRESSION_VERIFIED` en los avisos de dinero; `TESTED` contra dobles en los de compras
- Incluye los cambios de #978 (E8), de los que depende: se integra después.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M2 | Cinco eventos de `nucleo-financiero` dicen de quién es la plata y en qué moneda, y cumplen sus pactos | `LibroTitularEnLosEventosTest` | PASS |
| H1.S2.M1 | Textos que solo piden datos que llegan | semilla dos veces y `LecturaDeMovimientosTest` | PASS |
| H1.S2.M2–M3 | Recarga, transferencia, retiro pedido, enviado y fallido, y cuenta de retiro nueva: un aviso en la app y uno en el teléfono | `AvisosDeMovimientosRepositorioTest` | PASS |
| H1.S2.M4 | Un hecho de más de 24 horas queda en la app con su fecha y no sale al teléfono ni al correo; los de seguridad salen igual | `CU80AvisosDeMovimientosTest` | PASS |
| H1.S2.M5 | Salen a las 03:00 y aunque la persona haya pedido no recibir nada | `AvisosDeMovimientosRepositorioTest` | PASS |
| H1.S2.M6 | Pantalla bloqueada sin importe ni datos; el retiro pregunta «¿No fuiste vos?» y abre soporte | `AvisoEnPantallaBloqueadaTest`, `CU80AvisosDeMovimientosTest` | PASS |
| H1.S2.M7 | Con Kafka real: publicado con el servicio apagado, quedan en la app el reciente y el de hace una semana, cada uno con su fecha | `CU80AvisosDeMovimientosKafkaTest` | PASS |
| H2.S1.M1–M3 | Los seis pasos de una compra y el pago por QR en el local, según lo acordado con E3 | las mismas | PASS contra dobles declarados |
| H3.S1.M1–M2 | Regresión, controles y CU-80 al día | ver Evidencia | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M4 | TODO | Que E3 publique `publicidad.compra_actualizada` y `publicidad.venta_en_local` (su PR siguiente a #977) y E1 su `qr_pagado` ampliado. **Hasta entonces no sale ningún aviso de compras** |

## Evidencia
```text
servicio pruebas fallos errores salteadas
notificaciones 435 0 0 0
nucleo-financiero 1100 0 0 0
entregas 472 0 0 0
comun-pruebas check: BUILD SUCCESSFUL

semilla 1 rc=0 50|157|168
semilla 2 rc=0 50|157|168
```
- **Seguridad (regla 90.6).** Amenaza: alguien con la clave retira o registra una cuenta y la persona no se entera; o un aviso
  muestra plata a quien mira el teléfono. Control: avisos obligatorios de categoría seguridad, correo antes que teléfono para
  retiro pedido y cuenta nueva, textos fijos. Prueba negativa: baja total, madrugada, motivo interno que no se muestra.
- **Dinero (regla 91.6).** No se mueve ni se calcula ningún importe: se agregan campos a eventos que ya se emitían.
- **Entre servicios (regla 98.8).** `nucleo-financiero`, `entregas` o `publicidad` → Kafka → `notificaciones`. El duplicado no
  avisa dos veces. Con `notificaciones` apagado, el aviso sale al encender.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- **Un teléfono real.** El proveedor de avisos push está apagado hasta que haya cuenta de Firebase o Apple: queda en la cola.
- El correo sale solo con el canal verificado, que llega con la rama `-h3`.
- El recorrido completo con los servicios levantados juntos y el servidor de TEST.
- Cambio de cuenta bancaria **de un negocio**: `nucleo-financiero` no publica ese hecho.

## Desvíos del plan
- La orquestadora cambió la regla de antigüedad: antes, un hecho viejo no dejaba ningún aviso.
- E3 mejoró el contrato: sin importes, con seis hechos en vez de cuatro.
- Se agregó el pago por QR en el local.

## Riesgos residuales
- `contratos/esquemas-eventos` suma campos obligatorios: con el registro de esquemas en `BACKWARD`, esa versión puede ser
  rechazada. El registro no corre en CI. Al desplegarlo hay que registrarla antes que el productor.
- El extractor de esquemas deja ver otros archivos atrasados de otros servicios. No se tocaron.

## Decisiones y ambigüedades
- **24 horas de antigüedad máxima es un valor provisorio**, a confirmar con el usuario.
- En la pantalla bloqueada un aviso de seguridad atrasado no dice la fecha: el texto es fijo. La fecha está en la app y en el correo.
- El aviso de transferencia no dice de quién viene, y el de retiro fallido no muestra el motivo del banco.
- «¿No fuiste vos?» abre la ayuda. E5 lo va a llevar directo a un pedido urgente de seguridad.
