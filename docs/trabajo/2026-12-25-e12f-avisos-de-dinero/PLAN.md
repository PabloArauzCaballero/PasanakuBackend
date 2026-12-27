# Plan — La persona se entera cuando su plata se mueve

- Fecha: 2026-12-25 · Repos afectados: pasanakubackend · Rama: `claude/e12-autenticador-20261225-h6` · Predecesor: #978 (E8), hallazgo de la auditora A1
- Resultado observable: quien retira, recarga, recibe una transferencia, registra una cuenta de retiro, compra o vende recibe un
  aviso en el centro de avisos de la app y en su teléfono, aunque sea de noche.
- Kill-test: publicar `nucleo_financiero.retiro_pagado` y que la persona no tenga ningún aviso.

## Alcance
- IN: consumidores en `notificaciones`; campos nuevos en cinco eventos de `nucleo-financiero`; plantillas; pacto y consumidor de compras.
- OUT: el evento de compra en `publicidad` (lo acuerda E3); pago por QR a un negocio (E1); campañas (E8); TEST y producción.
- Ambigüedades registradas: antigüedad máxima de un aviso, 24 horas (**sintético**, a confirmar con el usuario).

## Hallazgos
- `RECARGA_ACREDITADA`, `TRANSFERENCIA_RECIBIDA`, `RETIRO_EJECUTADO` y `RETIRO_FALLIDO` están sembradas y nadie las usa.
- Los eventos de núcleo traen la billetera, no la persona; el retiro y la transferencia tampoco traen moneda.
- Las plantillas piden saldo, plazo, cuenta enmascarada, origen y motivo, que nadie publica: hacen falta versiones nuevas.
- `entregas.cuenta_destino_registrada` ya trae la persona, la entidad y el número enmascarado.
- `publicidad` no publica ningún evento de compra.
- La pantalla bloqueada ya tiene textos fijos sin datos en #978. El horario no frena un aviso obligatorio.

## Decisiones
- El dueño agrega el titular a su evento, en vez de que `notificaciones` lo consulte: esas lecturas no existen y están apagadas.
- El aviso queda siempre en la app con su fecha. Pasadas 24 horas no sale al teléfono ni al correo, salvo los de seguridad.
- «¿No fuiste vos?» sale al **pedir** el retiro, cuando todavía se puede frenar, y también cuando sale la plata.

## H1 — Avisos de dinero
**CA:** Dado un movimiento, cuando se confirma, entonces la persona tiene un aviso, una sola vez, sin importe en la pantalla bloqueada.
**DoD:** pruebas con Kafka y base reales, rol `svc_notificaciones`; regresión de los servicios tocados. **Estado:** HECHO
### H1.S1 — Eventos
**CA:** cada evento dice de quién es la plata. **DoD:** pactos y pruebas de `nucleo-financiero`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Titular y moneda en los cinco eventos | el evento emitido los trae | `nucleo-financiero:integrationTest --tests LibroTitularEnLosEventosTest` → verde | HECHO |
| H1.S1.M2 | Pactos con `notificaciones` | el productor cumple lo que el consumidor exige | pruebas de pacto de los dos lados → verde | HECHO |
### H1.S2 — Avisos
**CA:** un aviso por hecho. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Plantillas nuevas y eventos `RETIRO_SOLICITADO` y `CUENTA_DE_RETIRO_REGISTRADA` | ninguna pide un dato que no llega | semilla dos veces; prueba que renderiza todas → verde | HECHO |
| H1.S2.M2 | Consumidores de recarga, transferencia y retiro | aviso en la bandeja y envío al teléfono | `AvisosDeMovimientosRepositorioTest` y `CU80AvisosDeMovimientosTest` → verde | HECHO |
| H1.S2.M3 | Consumidor de cuenta de retiro registrada | aviso al titular | el mismo → verde | HECHO |
| H1.S2.M4 | Vencimiento por antigüedad | uno de más de 24 h queda en la app; solo el de seguridad sale | el mismo → verde | HECHO |
| H1.S2.M5 | De noche y sin poder apagarse | sale a las 03:00 y con la baja pedida | el mismo → verde | HECHO |
| H1.S2.M6 | Textos de pantalla bloqueada | sin importe ni datos | `AvisoEnPantallaBloqueadaTest` → verde | HECHO |
| H1.S2.M7 | Con Kafka real y servicio apagado antes | se avisa al encender | `CU80AvisosDeMovimientosKafkaTest` → verde | HECHO |
| H1.S2.M8 | El retiro del saldo de un negocio tiene sus propios textos (revisión de R3) | nunca dice «tu billetera» | `CU149RetiroDelSocioTest`, `AvisosDeMovimientosRepositorioTest` → verde | HECHO |
| H1.S2.M9 | Aporte que no quedó por falta de saldo (hallazgo de T1) | avisa a quien pagó | `CU21CompensaTest`, `AvisosDeMovimientosRepositorioTest` → verde | HECHO |
| H1.S2.M10 | Turno que le tocó a cada uno (hallazgo de T1: nadie emite `grupos.sorteo_revelado`) | un aviso por persona | `LecturaDeMovimientosTest` → verde | HECHO |
| H1.S2.M11 | Aporte revertido: la cuota vuelve a deberse (lo aprobó la orquestadora) | avisa a quien había pagado | `CU14ReversaDeAporteTest`, `AvisosDeMovimientosRepositorioTest` → verde | HECHO |

## H2 — Avisos de compras
**CA:** Dada una compra que cambia de estado, entonces quien compró y el negocio se enteran. **DoD:** pruebas del consumidor contra el pacto. **Estado:** A MEDIAS (falta H2.S1.M4)
### H2.S1 — Consumidor contra el pacto
**CA:** los cuatro hechos avisan a quien corresponde. **DoD:** la tabla. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Pacto `publicidad-notificaciones-compra-actualizada` | E3 lo acepta | respuesta de E3 | HECHO |
| H2.S1.M2 | Consumidor y plantillas | los seis hechos de E3 | `AvisosDeMovimientosRepositorioTest` → verde | HECHO |
| H2.S1.M3 | Pago por QR en el local (`publicidad.venta_en_local`) | avisa al negocio | `LecturaDeMovimientosTest` → verde | HECHO |
| H2.S1.M5 | Cuenta de cobro del negocio cambiada (`publicidad.cuenta_de_negocio_cambiada`) | avisa a cada persona del negocio, y otra vez si se registra de nuevo | `AvisosDeMovimientosRepositorioTest` → verde | HECHO |
| H2.S1.M6 | Pago revertido de una compra ya entregada (séptimo hecho, pedido por E3) | avisa a quien compró y al negocio | `AvisosDeMovimientosRepositorioTest` → verde | HECHO |
| H2.S1.M4 | Lo mismo contra los eventos reales de `publicidad` | los pactos definitivos pasan | pruebas de pacto → verde | A MEDIAS (2026-12-27): la cuenta de negocio ya pasa contra el pacto definitivo; compra-actualizada pendiente (detalle en la sesión que coordina) y venta-en-local sin pacto definitivo ([salida](../2026-12-27-cierre-recorridos/evidencia/pactos-avisos.txt)) |

## H3 — Cierre
**CA:** revisable por R3. **DoD:** regresión, controles y reporte. **Estado:** HECHO
### H3.S1 — Gates
**CA:** todo en verde. **DoD:** salidas pegadas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Regresión de `notificaciones`, `nucleo-financiero` y `entregas` | 0 fallos | suites completas | HECHO |
| H3.S1.M2 | Documentación: CU-80, guía y cómo probarlo | escrito | `verificar_boveda.py` → OK | HECHO |

## Simulación de lo que falta (regla 65)
SIMULACION-65: aceptado|limite|invalido, sobre los tres eventos de `publicidad`, contra dobles declarados en
`servicios/notificaciones/src/test/resources/pactos-en-camino/`. **Aceptado:** los siete hechos y el pago en el local.
**Límite:** un negocio sin destinatarios, un hecho desconocido, una venta que llega tarde. **Inválido:** más destinatarios que el pacto.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| #978 sin fusionar | mi PR lo incluye | se abre después de #978 |
| Eventos viejos sin titular | no se sabe a quién avisar | se marcan y no salen; nunca se adivina |
