# Servicio `aportes`

Modulo 03 de la boveda — Aportes, Pagos QR y Conciliación.

> **Este README enlaza, no repite.** La especificacion esta en `docs/CasosDeUso/`;
> un dato en dos lugares diverge.

| | |
| --- | --- |
| **Esquema** | `aportes` |
| **Rol de base** | `svc_aportes` |
| **Prefijos de ruta** | `/aportes` · `/pagos` · `/qr` · `/conciliacion` |
| **Contrato** | [`openapi/aportes.yaml`](src/main/resources/openapi/aportes.yaml) |
| **Paquete** | `bo.aportaya.aportes` |

## Casos de uso

| CU | Nombre | Estado |
| --- | --- | --- |
| CU-19 | Reembolsar un pago y atender una disputa | Implementado · 19 pruebas |
| CU-21 | Cobrar el aporte del periodo | Implementado · 18 pruebas |
| CU-99 | Dar de alta un proveedor de pago y enrutar el cobro | Implementado · 17 pruebas |
| CU-51 | Ejecutar el cierre diario | **Vive en `nucleo-financiero`.** Escribe `cierre_diario` y lee `asiento_contable`, las dos de ese esquema; implementarlo aca seria escribir un esquema ajeno (invariante 11). El desvio esta declarado en [`docs/planes/informes/carril-3A.md`](../../docs/planes/informes/carril-3A.md) |

Los demas casos de uso del modulo 03 siguen pendientes; ninguno esta a medias.

## Eventos que emite

| Tema | Cuando |
| --- | --- |
| `aportes.aporte_cobrado` | Se acredito un pago contra una obligacion. Lleva `monto` y `participanteId`: sin ellos, `cumplimiento` no puede evaluar el umbral (R-UIF-02) ni `nucleo-financiero` cuadrar el asiento. Desde el carril I lleva tambien `moneda`, `canal`, `obligacionId` y `usuarioId` (quien paga): `nucleo-financiero` lo CONSUME y mueve billetera y mayor (campos sumados, compatible). Desde 2026-10-16 lleva `tipo` de la obligacion (`APORTE_PERIODICO`, `RECARGO_MORA`…): sin el, un recargo terminaria en el pozo del grupo |
| `aportes.reembolso_solicitado` | Alguien pidio devolver un pago. Todavia no salio plata |
| `aportes.reembolso_ejecutado` | Se aprobo y ejecuto: `nucleo-financiero` mueve el dinero |
| `aportes.reembolso_atendido_por_reversa` | Un operador reverso el pago antes de que el reembolso devolviera nada: la plata volvio por la reversa y el reembolso se cerro solo. Uno por reembolso, sin importes. Pacto: `contratos/pactos/aportes-notificaciones-reembolso-atendido-por-reversa.json`; falta quien lo consuma en `notificaciones` |
| `aportes.disputa_abierta` | El proveedor abrio una disputa, con su `fechaLimiteRespuesta` ya guardada |
| `aportes.proveedor_activado` | Un proveedor de pago quedo activo y empieza a recibir trafico |
| `aportes.recargo_generado` | El trabajo diario creo una obligacion de tipo `RECARGO_MORA` |
| `aportes.cuota_en_mora` | **P-16** (Pablo, 2026-12-03): cada cuota `APORTE_PERIODICO` con la gracia vencida (`fecha_fin_gracia < hoy`) y todavia `PENDIENTE`/`PAGADO_PARCIAL` con saldo pasa a `EN_MORA` UNA vez (precondicion en el `UPDATE`, `FOR NO KEY UPDATE`, fila `CAMBIO_ESTADO` en `comun.bitacora_evento`) y sale este evento, uno por cuota. Tres disparadores (R19-01, R19-07): el trabajo diario `trabajos/MoraPorVencimientoDiaria` (01:15 America/La_Paz, ShedLock `aportes-mora-por-vencimiento`; `disparador=VENCIMIENTO_DE_GRACIA`) y la apertura de un periodo posterior (`grupos.periodo_abierto`, misma transaccion que las cuotas de N; `disparador=APERTURA_DE_PERIODO` + `periodoAbiertoId`); y, R19-07, todo movimiento de saldo que deja impaga una cuota con la gracia vencida — pago parcial CU-21 (`COBRO_PARCIAL`), reversa CU-14 (`REVERSA_DE_APORTE`), reembolso CU-19 (`REEMBOLSO`) y compensacion (`COMPENSACION`) —, que escriben el estado sin mora y delegan en `MoraDeCuotasVencidas.alMoverElSaldo`, el unico punto que escribe `EN_MORA`. **Un aviso por cuota en toda su vida**: marca `(claveDelAviso(obligacionId), aportes.cuota_en_mora.emitido)` en `aportes.evento_consumido`, en la misma transaccion. Campos: `obligacionId`, `grupoId`, `periodoId`, `cupoId`, `participanteId`, `montoPendiente`, `moneda`, `diasMora`, `origenDeteccion=AUTOMATICO_VENCIMIENTO`, `disparador`. Pacto: `contratos/pactos/aportes-garantia-cuota-en-mora.json`. Lo consume `garantia` para abrir el expediente de CU-25 con su plazo de descargo (R19-02). No sanciona ni toca importes (`MoraDeCuotasVencidas`) |
| `aportes.aporte_compensado` | Carril Q: un pago que `nucleo-financiero` no pudo aplicar por falta de saldo se revirtio (`REVERSADO`) y la obligacion volvio a quedar pendiente por ese importe. Lleva `usuarioId` (quien pago; vacio en el pago automatico) y lo consume `notificaciones` para avisarle. Pacto: `contratos/pactos/aportes-notificaciones-aporte-compensado.json` |
| `aportes.aporte_revertido` | P-22 / R8-25: la reversa CU-14 de la billetera se aplico aca: el pago quedo `REVERSADO` y la cuota volvio a `PENDIENTE` (o `EN_MORA`). Lleva `pagoId`, `obligacionId`, `transaccionOriginalId`, `monto`, `moneda` y `estadoDeLaObligacion`. Lleva `usuarioId` (quien pago) y `canal` (solo `BILLETERA_MOVIL` vuelve al saldo) y lo consume `notificaciones` para avisarle. Pacto: `contratos/pactos/aportes-notificaciones-aporte-revertido.json`. Que el recargo espere ese aviso es DECISION_REQUIRED (Pablo) |

## Eventos que consume

| Tema | De quien | Efecto |
| --- | --- | --- |
| `aportaya.nucleo_financiero.aporte_no_aplicado` | `nucleo-financiero` | Carril Q · compensa el aporte `PAGADO` que el libro no pudo aplicar por falta de saldo (`CU21CompensarAporte`, consumidor `ConsumidorDeAportesNoAplicadosKafka`): el pago pasa a `REVERSADO`, la obligacion vuelve a `PENDIENTE` (o `EN_MORA` si ya vencio) y se publica `aporte_compensado`. Una sola vez por evento (`evento_consumido`) y por pago (el `UPDATE` lleva la precondicion `estado = 'ACREDITADO'`); el importe sale del pago guardado, no del evento; un pago con un reembolso aprobado o en disputa NO se compensa solo (uno solo pedido se cierra) (`NO_COMPENSABLE`: lo resuelve una persona). **Encendido por omision** (`COMPENSACION_CONSUMO_HABILITADO`). Pacto: `contratos/pactos/aportes-nucleo-financiero.json`. NO verificado con Kafka y los dos procesos reales |
| `aportaya.nucleo_financiero.transaccion_reversada` | `nucleo-financiero` | P-22 · la reversa CU-14 de un aporte (`CU14RevertirAporte`, consumidor `ConsumidorDeTransaccionesReversadasKafka`): pago `REVERSADO`, cuota a `PENDIENTE`/`EN_MORA`, `aporte_revertido` por outbox. Una sola vez por evento y por original. Un reembolso pedido no la frena: se cierra con ella; uno aprobado que el libro no hizo se deshace (condicion 172). Si lo que se reverso es un reembolso, la cuota recupera lo pagado (`REEMBOLSO_DESHECHO`). **R8-24**: si no se aplica (`OBLIGACION_INEXISTENTE`, `SIN_PAGO_QUE_COINCIDA`, `NO_REVERTIBLE`) queda UNA fila en `comun.bitacora_evento` (`entidad='transaccion_reversada'`, `entidad_id=<original>`, `accion='RECHAZO'`, `valor_nuevo.resultado`) y la original NO se sella: una re-entrega tras destrabar la causa se aplica. Métrica `aportes.reversas{resultado}`. Pacto: `contratos/pactos/nucleo-financiero-aportes-transaccion-reversada.json` |
| `aportaya.grupos.grupo_iniciado` | `grupos` | R-GRP-20 (2026-10-30) · el organizador inicio el grupo: se abre la obligacion `APORTE_PERIODICO` de la **cuota 1** de cada cupo ocupado (`CU21AbrirPrimeraCuota`, consumidor `ConsumidorDeGrupoIniciadoKafka`), reutilizando `RegistroDelCalendario`. El evento trae periodo 1, cupos y montos (un consumidor no tiene token para preguntarle a `grupos`). Una sola vez por evento (`evento_consumido`) y por periodo + cupo (`uq_obligacion_periodo_cupo`); una carga sin cupos, con un aporte en cero o con un periodo que no es el 1 se rechaza sin tocar la base. **Encendido por omision** (`GRUPO_INICIADO_CONSUMO_HABILITADO`). Lo que `grupos` pregunta despues, antes de sortear: `GET /aportes/grupos/{grupoId}/primera-cuota` (`consultarPrimeraCuota`, `BILLETERA_VER`) → cupos con la cuota 1 en `PAGADO` y cupos pendientes. NO verificado con Kafka y los dos procesos reales |
| `proveedor-pago` (webhook) | la pasarela | Las confirmaciones del proveedor llegan por webhook y se anotan en `evento_consumido` con el consumidor `proveedor-pago`, que es lo que impide que un reenvio abra dos disputas |

## Trabajos programados

| Bloqueo | Cron | Que hace |
| --- | --- | --- |
| `aportes-recargos-mora` | diario | `CU21CobrarAporte.generarRecargos` — **uno por obligacion, no uno por corrida**: si el trabajo corre dos veces el mismo dia, el segundo no vuelve a cobrar. Sin politica de mora escrita no genera nada (denegar por omision, invariante 9) |

> El disparo es `trabajos/RecargosDeMoraDiarios` (`@Scheduled` 01:30 America/La_Paz + ShedLock
> `aportes-recargos-mora`, contexto de sistema). Se apaga con `aportaya.aportes.trabajos.habilitados=false`.
> Probado en `CU21RecargosDiariosTest` (correcto, dos corridas el mismo dia, grupo sin politica).

## Recaudo del pozo (carril C, H8)

`GET /aportes/periodos/{periodoId}/recaudo` (`ConsultarRecaudoDelPeriodo`): cuanto del pozo es
caja confirmada y que obligaciones faltan. Un pendiente NO es caja; el pago de mas, tampoco; lo
que cubrio el fondo mutual se cuenta aparte. Lo consumen `entregas` y `garantia` para no creerle
el importe al cliente. Fuente: `obligacion_aporte.monto_pagado` (lo mueve CU-21 tras la
confirmacion del proveedor); el cuadre contra el mayor es trabajo de la conciliacion (H13).

## Lo que este servicio NO puede hacer

- Leer el esquema de otro servicio. No tiene `GRANT`, y jOOQ no le genero las
  clases (invariante 11).
- Escribir el libro contable, salvo que sea `nucleo-financiero` (invariante 12).
- Usar JPA (ADR-016).
- Publicar a Kafka dentro de una transaccion: para eso esta el outbox (ADR-018).

## Como se trabaja acá

```bash
docker compose --profile base up -d --wait
./gradlew :servicios:aportes:generateJooq
./gradlew :servicios:aportes:bootRun
```

Skills: `arrancar-carril` primero, despues las diecinueve de todo carril de backend.

## Calendario de obligaciones (carril O2, H8.S1.M1)

`POST /aportes/periodos/{periodoId}/obligaciones` (`GenerarObligacionesDelPeriodo`, `ADMIN_PLATAFORMA`): una obligacion
`APORTE_PERIODICO` por cupo (R-GRP-03, `ON CONFLICT DO NOTHING`), con titular, turno, monto y estado `PENDIENTE`. Quien es titular
y cuanto aporta lo afirma `grupos` (puerto `CalendarioDelPeriodo`, **contrato propuesto**: hoy el adaptador por omision deniega y
las pruebas usan un doble). `fecha_vencimiento` guarda la fecha de LIQUIDACION (siguiente dia habil si la contractual cae en feriado,
sabado o domingo); la contractual viaja en la respuesta y en `aportes.obligaciones_generadas`, con `notificarAlGrupo`.
El "hoy" de mora y recargos es el de La Paz (`Reloj.hoy()`), no el de UTC. Ver `docs/trabajo/2026-10-08-endurecimiento-integral/evidencia/carril-O2/`.

## Tercera vuelta (carril B3)

- `CalendarioDelPeriodoPorHttp` reemplaza a `CalendarioNoDisponible`: consume `GET /grupos/periodos/{id}/calendario-de-aportes`
  con tiempo maximo y circuit breaker (`ClienteConCircuito`, parametros sinteticos en `aportaya.resiliencia.circuito.*`) y fallo
  cerrado (`PERIODO_NO_CONFIRMADO` si `grupos` no contesta o el cuerpo no cumple el contrato). `HechosDeGruposPorHttp` tambien
  lleva circuit breaker.
