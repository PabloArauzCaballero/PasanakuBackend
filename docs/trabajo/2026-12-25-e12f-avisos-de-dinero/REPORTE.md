> **AVANCE: 21 / 21 — 100 %.**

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
| H1.S2.M8 | El retiro del saldo de un negocio tiene textos propios y nunca dice «tu billetera» | `CU149RetiroDelSocioTest`, `AvisosDeMovimientosRepositorioTest` | PASS |
| H1.S2.M9 | Un aporte que no quedó por falta de saldo se avisa a quien pagó | `CU21CompensaTest`, `AvisosDeMovimientosRepositorioTest` | PASS |
| H1.S2.M10 | Cada persona se entera de sus turnos al definirse el orden de cobro | `LecturaDeMovimientosTest`, `AvisosDeMovimientosRepositorioTest` | PASS |
| H1.S2.M11 | Un aporte revertido se avisa a quien lo había pagado. Solo si pagó con saldo dice que el dinero volvió; con QR u otro canal dice que se anuló y que se está resolviendo la devolución | `CU14ReversaDeAporteTest`, `AvisosDeMovimientosRepositorioTest` | PASS |
| H2.S1.M6 | El pago revertido de una compra ya entregada avisa a quien compró y al negocio | `AvisosDeMovimientosRepositorioTest` | PASS contra el doble |
| H2.S1.M5 | Cada persona del negocio se entera de una cuenta de cobro nueva, también si se registra otra vez | las mismas | PASS contra un doble declarado |
| H2.S1.M1–M3 | Los pasos de una compra y el pago por QR en el local, según lo acordado con E3 | las mismas | PASS contra dobles declarados |
| H3.S1.M1–M2 | Regresión, controles y CU-80 al día | ver Evidencia | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
servicio pruebas fallos errores salteadas
notificaciones 454 0 0 0
nucleo-financiero 1100 0 0 0
aportes 634 0 0 0
entregas 472 0 0 0   (corrida anterior: no cambió desde entonces)
comun-pruebas check: BUILD SUCCESSFUL

semilla 1 rc=0 59|184|198
semilla 2 rc=0 59|184|198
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
- La prueba con Kafka real usa un retiro; los demás temas pasan por el mismo oyente, leídos sin Kafka.

## Desvíos del plan
- La orquestadora cambió la regla de antigüedad: antes, un hecho viejo no dejaba ningún aviso.
- E3 mejoró el contrato: sin importes, con seis hechos en vez de cuatro.
- Se agregó el pago por QR en el local.

- R3 encontró que el aviso del aporte revertido afirmaba algo falso a quien pagó por QR. Se corrigió en el evento y en el texto.
- Se agregaron seis microtareas: el defecto que encontró R3 (H1.S2.M8), dos hallazgos de T1 (M9 y M10), el aporte revertido (M11) y dos hechos acordados con E3 (H2.S1.M5 y M6).

## Riesgos residuales
- **El pago automático no guarda de quién es**, así que su aporte fallido no se puede avisar. Además publica como persona el
  identificador del proceso. **Condición antes de encenderlo:** guardar la persona y avisarle si falla; si no, entra en mora
  creyendo que pagó. Hoy no cobra nada. Lo tiene E1.
- **`ALTA_CON_TUS_DATOS_INTENTADA` sale solo por correo** y no queda en la app. Es de seguridad: falta sumarla.
- Un cambio de titular de un turno no avisa. Se reconoce porque el evento trae un solo turno.
- `scripts/test_listar_topicos.py` da 3 fallas en `dev`, en oyentes ajenos a este cambio. Mis temas sí salen en la lista.
- `contratos/esquemas-eventos` suma campos obligatorios: con el registro de esquemas en `BACKWARD`, esa versión puede ser
  rechazada. El registro no corre en CI. Al desplegarlo hay que registrarla antes que el productor.
- El extractor de esquemas deja ver otros archivos atrasados de otros servicios. No se tocaron.

## Decisiones y ambigüedades
- `aportes.aporte_revertido` avisa siempre, con los textos que fijó la orquestadora. Falta el aviso de la devolución de un QR: depende de E15. **Que el recargo espere ese aviso sigue siendo decisión de Pablo.**
- El turno usa `grupos.turnos_asignados`, que sí se emite. El oyente de `grupos.sorteo_revelado` nunca recibe nada.
- **24 horas de antigüedad máxima es un valor provisorio**, a confirmar con el usuario.
- En la pantalla bloqueada un aviso de seguridad atrasado no dice la fecha: el texto es fijo. La fecha está en la app y en el correo.
- El aviso de transferencia no dice de quién viene, y el de retiro fallido no muestra el motivo del banco.
- «¿No fuiste vos?» abre la ayuda. E5 lo va a llevar directo a un pedido urgente de seguridad.

## Cierre del 2026-12-30 (rama `claude/cien-avisos-20261230`)
H2.S1.M4: `publicidad` publica `venta_en_local` cuando `nucleo-financiero` avisa un pago por QR a un negocio. Llega a quien
tiene permiso de ventas en todas las sucursales, porque el pago no dice en cuál fue. No cubierto: el consumidor nuevo se
probó sin Kafka (la base es real).
