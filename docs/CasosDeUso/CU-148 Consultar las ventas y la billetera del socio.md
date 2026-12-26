---
tags:
  - caso-uso
  - modulo/10-billetera-custodia
codigo: CU-148
criticidad: alta
actores: [Socio comercial, Sistema]
normas: [Regla 91.1.5 (saldo desde el mayor), Regla 98.6 (autorización en cada servicio), ADR-065]
---

# CU-148 — Consultar las ventas y la billetera del socio

> **Objetivo.** Que el socio vea sus ventas y su saldo **liberado** (las compras entregadas cuyos 7
> días ya pasaron), lo que está **por liberar** y lo que está en retiro, con números que salen del
> mayor y no de una suma sobre las compras (regla 91.1.5). El saldo es **por socio**: cada socio
> tiene su [[cuenta_billetera]] `SOCIO_COMERCIAL` en vez de compartir `OBLIGACION_ALIADOS`
> ([[ADR-065 Socios · saldo por socio, roles y portal]]).

## Actores y disparador

- **Actor principal:** un usuario `ADMIN` o `VENTAS` del socio.
- **Actores secundarios:** publicidad (dice si la persona representa al socio y con qué rol) y el
  flujo de compra de CU-139 (acredita).
- **Disparador:** «Billetera» y «Ventas» en el portal.

## Precondiciones

1. La persona representa al socio con rol `ADMIN` o `VENTAS`.

## Flujo principal

1. Al retener una compra (CU-139), publicidad manda `socioComercialId`: la [[retencion_saldo]]
   `COMPRA_A_ALIADO` lo guarda (por valor).
2. Al confirmarse la entrega y pasar la retención, `pagarAlAliado` acredita la cuenta
   `SOCIO_COMERCIAL` del socio (la abre si no existe, una por socio y moneda, R-BIL-34) por
   `precio − comisión`, con su [[asiento_contable]] cuadrado y su [[movimiento_billetera]].
3. El portal pide `consultarBilleteraDeSocio`: nucleo-financiero pregunta a publicidad
   `consultarRepresentacion` (timeout 2 s, token de servicio); con rol `ADMIN`/`VENTAS` responde
   `disponible` (movimientos − retenciones vigentes de la cuenta), `porLiberar` (retenciones
   vigentes `COMPRA_A_ALIADO` del socio) y `enRetiro`.
4. Lista movimientos (`listarMovimientosDeSocio`) y ventas (`listarVentasDelSocio` en publicidad,
   una fila por compra, sin totales).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | La retención no trae socio (compras anteriores a la Ola 2) | Se acredita `OBLIGACION_ALIADOS` como en CU-139; la reclasificación de ese saldo es un contra-asiento aparte |
| 2b | Dos acreditaciones simultáneas al socio sin cuenta | Una cuenta; la segunda reusa la primera (índice único) |
| 3a | La persona no representa al socio | 404 |
| 3b | Rol `ATENCION` | 403 `AP-CU148-01` |
| 3c | publicidad no responde | 503 `AP-CU148-02`; no se muestra ningún número (falla cerrado) |
| 3d | El socio todavía no vendió | Ceros y `cuentaBilleteraId` nulo; la UI orienta |

## Postcondiciones

- `SUM(saldo de las cuentas SOCIO_COMERCIAL) + saldo de OBLIGACION_ALIADOS` = saldo de la cuenta
  contable de la obligación con aliados en el mayor (cuadre de la regla 91.6).
- **El mayor lo asienta billetera, por evento** (decisión B de Pablo, 2026-12-06): `pago_a_aliado_asentado`
  y `retiro_pagado` salen por outbox en la misma transacción del libro, con `transaccionId`; el consumidor
  contable (`AsentarEnElMayorLoDelSocio`) escribe `asiento_contable` + `movimiento_contable` (Σdebe = Σhaber,
  una vez por `event_id`, y una vez por transacción) y `transaccion_reversada` (CU-14) deja el contra-asiento.
  Cuentas: la del plan que declara cada billetera; la del comprador, la lógica `SALDO_USUARIOS`. **DECISION_REQUIRED
  (contabilidad):** la cuenta del plan de la obligación con aliados / `SOCIO_COMERCIAL` no existe en el plan MÍNIMO;
  hasta definirla el consumo queda apagado (`aportaya.contabilidad.consumo-de-socios.habilitado=false`).

## Contrato · `openapi/nucleo-financiero.yaml`

Nucleo-financiero 1.10.0, prefijo `/billeteras-de-socio`: `consultarBilleteraDeSocio`,
`listarMovimientosDeSocio` (`PORTAL_SOCIO` + rol en el socio). `EntradaRetencion.socioComercialId`
opcional. Publicidad 1.4.0: `listarVentasDelSocio` y la interna `consultarRepresentacion`.

```ts
export const SalidaCU148 = z.object({
  socioId: z.string().uuid(),
  moneda: z.literal('BOB'),
  disponible: z.object({ monto: z.string().regex(/^-?\d+\.\d{2}$/), moneda: z.literal('BOB') }),
  porLiberar: z.object({ monto: z.string().regex(/^-?\d+\.\d{2}$/), moneda: z.literal('BOB') }),
  enRetiro: z.object({ monto: z.string().regex(/^-?\d+\.\d{2}$/), moneda: z.literal('BOB') }),
  retirosHabilitados: z.boolean(),
}).strict()

export const ErroresCU148 = {
  ROL_INSUFICIENTE: 'AP-CU148-01',
  REPRESENTACION_NO_VERIFICABLE: 'AP-CU148-02',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `ROL_INSUFICIENTE` | El rol del usuario en el socio no ve la billetera |
| `REPRESENTACION_NO_VERIFICABLE` | publicidad no respondió a tiempo |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `SaldoDeSocio` | Disponible, por liberar y en retiro como `BigDecimal` |
| Molécula | `CuentaDeSocioRepositorio` | Abre o encuentra la cuenta por socio y moneda; saldo desde movimientos |
| Molécula | `RepresentacionPorHttp` | Pregunta a publicidad con timeout y circuit breaker; falla cerrado |
| Organismo | `CU148BilleteraDeSocio` | Autoriza y arma la billetera |
| Organismo | `CU13PagarAlAliado` (cambio) | Acredita la cuenta del socio cuando la retención lo trae |
| Página | Portal «Billetera» y «Ventas» | Tarjetas de saldo, movimientos, ventas |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `billetera.socio_acreditado` (outbox) | — | `PORTAL_SOCIO` + `ADMIN`/`VENTAS` · `SERVICIO_NUCLEO_FINANCIERO` para la consulta interna |

## Interfaz

- Tres tarjetas (Disponible, Por liberar, En retiro) con el importe formateado por el componente
  de dinero del sistema de diseño; movimientos y ventas paginados; «procesando» cuando la venta se
  confirmó y la liberación todavía no llegó (regla 98.4).

## Restricciones aplicables

`R-BIL-34` (una cuenta de socio por moneda, solo ella lleva socio) · `R-BIL-24` (una ejecución
por retención) · `R-BIL-33` (una transacción, su asiento).

## Evidencia que deja

[[cuenta_billetera]] · [[retencion_saldo]] · [[transaccion_billetera]] · [[movimiento_billetera]] ·
[[asiento_contable]] · [[compra_a_aliado]].

## Criterios de aceptación

```gherkin
Dada una compra al socio confirmada y liberada por 100.00 BOB con comisión 0
Cuando el ADMIN consulta la billetera
Entonces ve 100.00 disponible y el mayor cuadra con la cuenta del socio

Dada una compra al socio RETENIDA por 50.00 BOB
Cuando el ADMIN consulta la billetera
Entonces ve 50.00 por liberar y 0.00 disponible

Dado un usuario ATENCION del socio
Cuando consulta la billetera
Entonces recibe 403 AP-CU148-01

Dado publicidad apagado
Cuando el ADMIN consulta la billetera
Entonces recibe 503 AP-CU148-02 y ningún importe

Dada una venta a un socio de 120.00 BOB con comisión 5.35 y un retiro pagado de 300.00 BOB
Cuando el consumidor contable procesa los eventos de la bandeja, cada uno dos veces, y CU-14 reversa el retiro
Entonces cada hecho tiene un solo asiento cuadrado, el mayor cuadra con el libro y la reversa deja su contra-asiento

Dada una venta sin socio y otra a un socio por 99.99 BOB con comisión 3.34
Cuando el consumidor contable procesa sus eventos
Entonces la venta sin socio, que ya nació con el suyo, no recibe otro y la del socio cuadra sin residuo

Dada una billetera de socio sin cuenta del plan de cuentas
Cuando el consumidor contable procesa el pago al socio
Entonces rechaza el evento sin marcarlo y el reproceso lo asienta cuando la cuenta existe

Dada una entrada inválida: comprador sin cuenta lógica, transacción inexistente, evento ajeno o reversa antes del asiento
Cuando el consumidor contable la procesa
Entonces la rechaza con AP-CU24-02, AP-CU24-07 o AP-CU24-06 y no marca el evento si es reintentable
```

## Ver también

[[CU-149 Retirar el saldo del socio]] · [[CU-150 Ver la analítica y el sentimiento del socio]]
