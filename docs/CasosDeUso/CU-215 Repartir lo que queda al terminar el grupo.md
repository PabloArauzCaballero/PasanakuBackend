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
2. Por cada persona que se retiró se suma en el libro lo que aportó, descontando reversos y reembolsos. Se anota la devolución: lo menor entre eso y lo que `grupos` calculó al irse.
3. Se pagan en orden: primero las bolsas, por número de turno; después las devoluciones, por fecha de retiro. Cada pago es una transacción de la billetera del grupo a la de la persona, con su asiento.
4. Se avisa cada pago (`nucleo_financiero.reparto_pagado`).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Falta el asiento de una entrega | No se calcula nada y el aviso se reintenta: contarla como cero pagaría la bolsa dos veces |
| 3a | La plata del grupo no alcanza | Ese pago y los que siguen quedan `PENDIENTE` por `SIN_PLATA_EN_EL_GRUPO`; no hay pagos a medias |
| 3b | La persona no tiene billetera donde recibir | Queda `PENDIENTE` por `SIN_BILLETERA`; su parte se aparta y los demás cobran |
| 3c | Se resuelve lo que faltaba | La vuelta siguiente lo paga, una sola vez |
| — | Después del cierre se ejecuta un reembolso, o se pide un reverso, de una cuota de quien se fue | Se rechaza: esa cuota se devuelve una sola vez (`R-BIL-51`). El reembolso queda `RECHAZADO` en `aportes`; el reverso, `AP-CU14-11` |
| — | Un reembolso se ejecutó antes del cierre | Se descuenta: vuelve solo lo que quedaba de cada cuota |
| — | El aviso llega dos veces | No se anota ni se paga nada nuevo |
| — | Hay recargos por mora de quien esperó | No entran en este reparto: se apartan |

## Postcondiciones

- La suma de lo pagado nunca supera lo que había en la billetera del grupo.
- Lo que no se pudo pagar está a la vista de Tesorería, con su motivo.

## Contrato · `openapi/nucleo-financiero.yaml`

`GET /billetera/repartos` (`listarMisRepartos`), lo propio; `GET /contabilidad/repartos` (`listarRepartosPorRevisar`), los pendientes de todos los grupos.

| Error | Cuándo se devuelve |
| --- | --- |
| — | Son lecturas: no tienen códigos propios |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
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
| — | Trabajo que reintenta los pendientes cada diez minutos | — |
| — | Lectura de Tesorería, con bitácora | `TESORERIA_OPERAR` |

## Interfaz

- **App:** lo que va a recibir o recibió de un grupo que terminó.
- **Backoffice:** *Tesorería*: pagos pendientes de grupos terminados, con el motivo.

## Restricciones aplicables

`R-BIL-50` · `R-BIL-51`

## Evidencia que deja

[[transaccion_billetera]] · [[asiento_contable]] · `reparto_del_cierre` · `evento_dominio`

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
Entonces se rechaza sin marcarse y no se paga nada

Dado un grupo al que no le alcanza la plata
Cuando se reparte
Entonces primero se completa la bolsa y la devolución queda pendiente, y se paga una sola vez cuando la plata llega

Dado alguien sin billetera donde recibir
Cuando se reparte
Entonces su pago queda pendiente con su motivo y los demás cobran

Dado quien se retiró debiendo una parte
Cuando se calcula su devolución
Entonces recibe lo menor entre lo que dice el libro y lo que calculó grupos

Dado un reparto que espera plata
Cuando después se ejecuta un reembolso de una de esas cuotas
Entonces el reembolso se rechaza, y quien se fue recibe lo que aportó y nada más

Dada una cuota que ya se devolvió al terminar el grupo
Cuando se ejecuta su reembolso o se pide su reverso
Entonces se rechaza y nadie recibe la plata de los demás

Dada una cuota reembolsada en parte
Cuando termina el grupo
Entonces se devuelve lo que quedaba y la cuota no admite otro reembolso

Dada una persona con un reparto
Cuando otra consulta los suyos
Entonces no lo ve
```

## Ver también

[[CU-65 Retirarse de un grupo]] · [[CU-29 Devolver los aportes del fondo de garantía]]
