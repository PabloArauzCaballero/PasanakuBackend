---
tags:
  - caso-uso
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-215
criticidad: alta
actores: [Sistema, Participante, Tesorería]
normas: [ASFI Consumidor Financiero, contabilidad, transparencia]
---

# CU-215 — Repartir lo que queda al terminar el grupo

> **Objetivo.** Que nadie gane ni pierda porque alguien se fue: quien cobró una bolsa corta recibe la diferencia, y quien se retiró recupera lo que aportó.

## Actores y disparador

- **Actor principal:** el sistema.
- **Disparador:** `grupos` avisa que el grupo terminó (`grupos.reparto_del_cierre`).

## Precondiciones

1. El grupo está `FINALIZADO`: todos sus turnos se entregaron o cerraron sin dueño ([[CU-65 Retirarse de un grupo]]).
2. El asiento de cada entrega ya está en el mayor.

## Flujo principal

1. Por cada turno entregado se compara la bolsa completa con lo que el libro dice que salió. Si faltó, se anota un pago por la diferencia.
2. Por cada persona que se retiró sin cobrar se suma en el libro lo que aportó, descontando reversos y reembolsos. Se anota la devolución: eso menos lo que debía al irse. En los retiros de antes, que no dicen su deuda, es lo menor entre eso y lo que `grupos` calculó.
3. Se pagan en orden: primero las bolsas, por número de turno; después las devoluciones, por fecha de retiro. Cada pago es una transacción de la billetera del grupo a la de la persona, con su asiento.
4. Se avisa cada pago (`nucleo_financiero.reparto_pagado`).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Falta el asiento de una entrega | No se calcula nada: contarla como cero pagaría la bolsa dos veces. El aviso queda guardado, Tesorería lo ve y se retoma solo cuando el asiento llega |
| 3a | La plata del grupo no alcanza | Ese pago y los que siguen quedan `PENDIENTE` por `SIN_PLATA_EN_EL_GRUPO`; no hay pagos a medias |
| 3b | La persona no tiene billetera donde recibir | Queda `PENDIENTE` por `SIN_BILLETERA`; su parte se aparta y los demás cobran |
| 3c | Se resuelve lo que faltaba | La vuelta siguiente lo paga, una sola vez |
| — | Después del cierre se ejecuta un reembolso, o se pide un reverso, de una cuota de quien se fue | Se rechaza: esa cuota se devuelve una sola vez (`R-BIL-51`). El reembolso queda `RECHAZADO` en `aportes`; el reverso, `AP-CU14-01` |
| — | Un reembolso se ejecutó antes del cierre | Se descuenta: vuelve solo lo que quedaba de cada cuota |
| — | Una cuota de quien se fue se debita con el grupo ya repartido | Se le devuelve entera, una sola vez |
| — | Quien se fue había vuelto a entrar al mismo grupo | Cada participación va por separado: lo que puso con la que cobró no se devuelve |
| — | Queda en el grupo plata que no es de nadie | No se reparte: Tesorería la ve con su importe (`R-BIL-52`) |
| — | El banco devolvió una entrega y se paga de nuevo | Su plata queda apartada para esa entrega: no completa la bolsa de otros ni figura sin dueño |
| — | El banco devolvió una entrega y ya no se hace, porque quien la cobró se había retirado sin haber cobrado antes | Lo dice `grupos` (`sinNuevaEntrega`): su plata entra al reparto cuando el libro la muestra de vuelta, y esa persona recupera lo que aportó, menos lo que haya recibido para completar esa bolsa |
| — | El banco devolvió una entrega, no se pagó de nuevo y `grupos` no dijo que ya no se haga | Los demás esperan. Tesorería lo ve en los cierres por revisar (`FALTA_PAGAR_UNA_ENTREGA_DEVUELTA`): hay que pagarla de nuevo o confirmar de quién es. Si `entregas` contesta `AP-CU28-26`, el turno hoy no tiene dueño y no se insiste |
| — | No se sabe si quien se retiró ya había cobrado (retiros de antes) | No se paga ni se reparte: suena `ALR-72`, y sigue cuando dos personas lo aclaran |
| — | El aviso lo recibió una versión que no lee `sinNuevaEntrega` | `grupos` lo vuelve a mandar con `aportaya.grupos.trabajos.reparto-del-cierre.reemitir-desde` |
| — | Eso pasa con el grupo ya repartido | `grupos` avisa otra vez y se suma solo lo nuevo |
| — | El aviso llega dos veces | No se anota ni se paga nada nuevo |
| — | Hay recargos por mora de quien esperó | No entran en este reparto: se apartan |

## Postcondiciones

- La suma de lo pagado nunca supera lo que había en la billetera del grupo.
- Lo que no se pudo pagar está a la vista de Tesorería, con su motivo; también lo que quedó en el grupo sin dueño.

## Contrato · `openapi/nucleo-financiero.yaml`

`GET /billetera/repartos` (`listarMisRepartos`), lo propio; `GET /contabilidad/repartos` (`listarRepartosPorRevisar`), los pendientes de todos los grupos; `GET /contabilidad/cierres-de-grupos` (`listarCierresPorRevisar`), los grupos que esperan un asiento o a los que les quedó plata sin dueño.

| Error | Cuándo se devuelve |
| --- | --- |
| — | Son lecturas: no tienen códigos propios |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `CierreDeGrupoRepositorio` | El aviso de cada grupo terminado y en qué quedó |
| Molécula | `DevolucionRepositorio` | Lo devuelto de cada movimiento, por la vía que sea |
| Molécula | `RepartoRepositorio` | Los pagos anotados y lo que el libro dice que se entregó y se aportó |
| Organismo | `CU215RepartirAlCierre` | Qué le falta a cada uno |
| Organismo | `PagarReparto` | Paga en orden mientras alcance |
| Página | `ConsumidorDeRepartoKafka` · `RepartosPendientes` | Traducen y delegan |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `nucleo_financiero.reparto_pagado` | El aviso a la persona | — |
| `nucleo_financiero.aporte_cerrado` | `aportes` deja de admitir el reembolso de ese pago | — |
| `nucleo_financiero.reembolso_rechazado` | `aportes` deshace un reembolso que el libro no hizo | — |
| — | Trabajo que cada diez minutos vuelve a mirar los grupos con algo pendiente o con movimientos nuevos | — |
| — | Lectura de Tesorería, con bitácora | `TESORERIA_OPERAR` |

## Interfaz

- **App:** lo que va a recibir o recibió de un grupo que terminó.
- **Backoffice:** *Tesorería*: pagos pendientes de grupos terminados, con el motivo, y grupos que esperan un asiento o con plata sin dueño.

## Restricciones aplicables

`R-BIL-50` · `R-BIL-51` · `R-BIL-52`

## Evidencia que deja

[[transaccion_billetera]] · [[asiento_contable]] · `reparto_del_cierre` · `devolucion_de_movimiento` · `cierre_de_grupo` · `evento_dominio`

## Criterios de aceptación

```gherkin
Dado un grupo de tres con cuotas de Bs 100 donde alguien se fue después de pagar una
Cuando termina
Entonces quien cobró Bs 200 recibe Bs 100, quien se fue recibe Bs 100 y el grupo queda en cero

Dado un grupo que terminó sin que nadie se fuera
Cuando llega su aviso
Entonces no hay nada que repartir

Dado un aviso que llega antes que el asiento de una entrega
Cuando se procesa
Entonces no se paga nada, Tesorería ve que espera, y se retoma solo cuando el asiento llega

Dado un grupo al que no le alcanza la plata
Cuando se reparte
Entonces primero se completa la bolsa y la devolución queda pendiente, y se paga una sola vez cuando la plata llega

Dado alguien sin billetera donde recibir
Cuando se reparte
Entonces su pago queda pendiente con su motivo y los demás cobran

Dado quien se retiró debiendo una parte
Cuando se calcula su devolución
Entonces recibe lo menor entre lo que dice el libro y lo que calculó grupos

Dada una cuota de quien se fue que se debita cuando el grupo ya se repartió
Cuando se vuelve a mirar el grupo
Entonces también se le devuelve, una sola vez

Dado un grupo terminado al que le entra plata que no es de nadie
Cuando se vuelve a mirar
Entonces Tesorería lo ve con su importe

Dado un reparto que espera plata
Cuando después se ejecuta un reembolso de una de esas cuotas
Entonces el reembolso se rechaza, y quien se fue recibe lo que aportó y nada más

Dada una cuota que ya se devolvió al terminar el grupo
Cuando se ejecuta su reembolso o se pide su reverso
Entonces se rechaza y nadie recibe la plata de los demás

Dada una cuota reembolsada en parte
Cuando termina el grupo
Entonces se devuelve lo que quedaba y la cuota no admite otro reembolso

Dado quien se fue de un grupo, volvió a entrar y cobró su turno
Cuando el grupo termina
Entonces no se le devuelve lo que puso al volver, y a quien se fue sin cobrar sí

Dado quien se fue de un grupo dos veces, y puso plata las dos
Cuando el grupo termina
Entonces se le devuelve lo de cada vez, una sola vez

Dada una persona con un reparto
Cuando otra consulta los suyos
Entonces no lo ve

Dado un grupo con pagos que esperan plata
Cuando el banco devuelve una entrega
Entonces esa plata no paga lo de otros, y alcanza para pagarla de nuevo

Dado un grupo repartido
Cuando el banco devuelve una entrega y se vuelve a pagar
Entonces nunca figura como plata sin dueño

Dado quien se fue sin cobrar y a quien igual se le pagó
Cuando el banco devuelve ese pago y el grupo termina
Entonces esa plata se reparte, y quien se fue recibe lo que aportó una sola vez

Dado un grupo que ya terminó con ese turno cobrado
Cuando el banco devuelve el pago y grupos avisa que no se hace de nuevo
Entonces su bolsa ya no se completa, y cada uno recibe lo suyo una sola vez

Dado quien ya recibió lo que faltaba de esa bolsa
Cuando el banco devuelve el pago y no se hace de nuevo
Entonces eso se descuenta de lo que aportó, y lo que sobra queda a la vista de Tesorería

Dado quien se fue debiendo y ya recibió lo suyo
Cuando llega otro aviso y una cuota suya que se debitó tarde
Entonces esa cuota vuelve entera, una sola vez, sin descontar de nuevo la deuda

Dado un grupo que terminó con el pago de un turno devuelto por el banco
Cuando Tesorería mira los cierres
Entonces ve que hay que pagarlo de nuevo o confirmar de quién es, y al pagarlo todos cobran

Dado un cierre que espera que se resuelva una entrega devuelta
Cuando grupos avisa que esa entrega no se hace de nuevo
Entonces Tesorería deja de verla como por pagar, y lo que sobre figura sin dueño
```

## Ver también

[[CU-65 Retirarse de un grupo]] · [[CU-29 Devolver los aportes del fondo de garantía]]
