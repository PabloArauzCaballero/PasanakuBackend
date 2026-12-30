---
tags:
  - caso-uso
  - modulo/10-billetera-custodia
codigo: CU-149
criticidad: alta
actores: [Socio comercial, Operaciones, Sistema]
normas: [Regla 91.3.3 (cuenta verificada y enfriamiento), Regla 91.1.4 (idempotencia), D4, D15, L-11]
---

# CU-149 — Retirar el saldo del socio

> **Objetivo.** Que el `ADMIN` del socio retire su saldo liberado a la cuenta **verificada** del
> negocio, con segundo factor, sin comisión ni mínimo y respetando 72 h de enfriamiento tras
> registrar o cambiar la cuenta (D15, todo configurable y a confirmar con cumplimiento). Construido
> completo y **activo en TEST**; en producción la bandera queda apagada hasta el dictamen L-11 (D4).
> Reusa el retiro de billetera de CU-11 ([[ADR-065 Socios · saldo por socio, roles y portal]]).

## Actores y disparador

- **Actor principal:** el usuario `ADMIN` del socio.
- **Actores secundarios:** el operador que registra y verifica la cuenta del negocio durante el KYB;
  publicidad (rol); identidad (step-up); el proveedor de desembolso de CU-11.
- **Disparador:** «Retirar» en la billetera del portal.

## Precondiciones

1. `aportaya.socios.retiros.habilitados = true` (TEST).
2. La cuenta del negocio ([[instrumento_fondeo]] con `socio_comercial_id`) está `VERIFICADO` y
   `bloqueado_hasta` ya pasó.

## Flujo principal

1. Durante el KYB, el operador registra la cuenta (`registrarCuentaBancariaDeSocio`): número
   cifrado y con hash, titular = razón social y NIT del socio, `bloqueado_hasta = ahora + 72 h`;
   otro operador la verifica (`verificarCuentaBancariaDeSocio`).
2. El `ADMIN` abre un desafío de step-up en identidad **para ese retiro** (billetera, cuenta bancaria,
   importe y clave) y obtiene la evidencia.
3. Envía `solicitarRetiroDeSocio` con `Idempotency-Key`, el monto y la evidencia.
4. nucleo-financiero verifica la bandera, el rol (`consultarRepresentacion`), la evidencia (de un
   solo uso), la cuenta y el saldo disponible; con `SolicitudDeRetiro` de CU-11 **retiene primero** y
   crea la [[orden_retiro]] con `costo_retiro = 0` (sin comisión).
5. Fuera de la transacción se instruye al proveedor; al confirmarse el pago, el asiento debita la
   cuenta del socio y acredita la custodia, y la orden pasa a `PAGADA`.
6. El `ADMIN` ve sus retiros (`listarRetirosDeSocio`).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Bandera apagada (producción) | 409 `AP-CU149-01`; nada se retiene |
| 3a | Pide un `VENTAS` o `ATENCION` | 403 `AP-CU149-02` |
| 4a | Cuenta del negocio sin verificar o rechazada | 409 `AP-CU149-03` |
| 1b | Verifica la cuenta el mismo operador que la registró | 403 `AP-CU149-04` |
| 1c | El titular declarado no es la razón social con el NIT del socio | 422 `AP-CU149-05` |
| 1d | La misma cuenta ya es de otro socio | 409 `AP-CU11-04` (R-BIL-35) |
| 1e | El `ADMIN` del socio registra o cambia la cuenta sin step-up, o con una evidencia usada, ajena, vencida o pedida para otra cuenta, otro negocio u otro acto | 422 `AP-CU11-02` / `AP-CU11-07`; la cuenta no cambia (regla 91.3.3) |
| 4b | Dentro de las 72 h de enfriamiento | 422 `AP-CU11-03` |
| 4c | Sin evidencia de step-up, o usada, ajena, vencida o pedida para otro importe, destino o clave | 422 `AP-CU11-02` / `AP-CU11-07` |
| 4d | Monto mayor que el disponible | 422 `AP-CU11-01` |
| 4e | Dos retiros simultáneos por el total | Uno retiene; el otro 422 `AP-CU11-01` |
| 4f | La cuenta del negocio está en revisión | 409 `AP-CU149-06`; nada se retiene. El mensaje no dice el motivo |
| 4g | No se pudo comprobar la cuenta con publicidad | 503 `AP-CU149-07`; nada se retiene y se puede reintentar |
| 4h | La cuenta entra en revisión con un retiro ya pedido | La orden espera sin mandarse y sale al liberarse |
| 5a | El proveedor rechaza el pago | La orden se reversa y la retención se libera; el saldo vuelve |

## Postcondiciones

- Cada retiro tiene su retención, su orden, su asiento (al pagarse) y su clave; un reintento no
  duplica. El saldo del socio sigue cuadrando con el mayor.

## Contrato · `openapi/nucleo-financiero.yaml`

Nucleo-financiero 1.10.0: `consultarCuentaBancariaDeSocio`, `registrarCuentaBancariaDeSocio`,
`verificarCuentaBancariaDeSocio`, `solicitarRetiroDeSocio`, `listarRetirosDeSocio`.

```ts
export const EntradaCU149 = z.object({
  monto: z.string().regex(/^\d+\.\d{2}$/),
  evidenciaMfa: z.string().min(20).max(4096),
}).strict()

export const ErroresCU149 = {
  RETIROS_DESHABILITADOS: 'AP-CU149-01',
  ROL_INSUFICIENTE: 'AP-CU149-02',
  CUENTA_DEL_NEGOCIO_NO_VERIFICADA: 'AP-CU149-03',
  VERIFICA_QUIEN_REGISTRO: 'AP-CU149-04',
  TITULAR_NO_ES_EL_SOCIO: 'AP-CU149-05',
  CUENTA_EN_REVISION: 'AP-CU149-06',
  RETIRO_SIN_CONFIRMAR: 'AP-CU149-07',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `RETIROS_DESHABILITADOS` | La bandera de retiros del socio está apagada en el entorno |
| `ROL_INSUFICIENTE` | Quien pide no es ADMIN del socio |
| `CUENTA_DEL_NEGOCIO_NO_VERIFICADA` | La cuenta del negocio no está verificada |
| `VERIFICA_QUIEN_REGISTRO` | El operador que registró la cuenta intenta verificarla |
| `TITULAR_NO_ES_EL_SOCIO` | El titular declarado no coincide con el socio |
| `CUENTA_EN_REVISION` | De la cuenta del negocio no puede salir plata por ahora |
| `RETIRO_SIN_CONFIRMAR` | No se pudo comprobar la cuenta: no se movió nada |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `BanderaDeRetirosDeSocio` | Lee `aportaya.socios.retiros.*` (habilitados, enfriamiento, mínimo, comisión) |
| Molécula | `CuentaDelNegocioRepositorio` | Instrumento del socio, cifrado y hash, enfriamiento |
| Molécula | `ConfirmacionDeRetiroDeSocio` | El código vale para este retiro y se gasta con él |
| Molécula | `FrenoDelNegocio` | De un negocio en revisión no sale plata; se entera por aviso y pregunta antes de cada salida |
| Organismo | `CU149RetirarSaldoDelSocio` | Autoriza y delega en `SolicitudDeRetiro` (CU-11) |
| Página | Portal «Billetera → Retirar» | Monto, segundo factor, confirmación |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `billetera.retiro_solicitado` (outbox, el de CU-11) | Instrucción al proveedor fuera de la transacción | `PORTAL_SOCIO` + `ADMIN` + step-up · `PUBLICIDAD_ANUNCIANTES` para registrar/verificar |
| `nucleo_financiero.cuenta_de_negocio_registrada` (outbox) | Aviso al negocio de que su cuenta de cobro se registró (`ALTA`) o cambió (`CAMBIO`); solo identificadores | Un registro aceptado; repetirlo o rechazarlo no avisa |

## Interfaz

- Botón «Retirar» oculto si `retirosHabilitados = false` (y el servidor igual rechaza); hoja con el
  monto (texto decimal), el destino enmascarado, el fin del enfriamiento si aplica, y el segundo
  factor; botón bloqueado mientras se envía; resultado con estado y cuándo se espera el pago.

## Restricciones aplicables

`R-BIL-35` (instrumento de persona o de socio; la cuenta es de un solo negocio) · `R-BIL-34` ·
`R-DES-02` (no se paga a cuenta sin verificar).

## Evidencia que deja

[[instrumento_fondeo]] · [[orden_retiro]] · [[retencion_saldo]] · [[evidencia_mfa_consumida]] ·
[[transaccion_billetera]].

## Criterios de aceptación

```gherkin
Dado un socio con 100.00 BOB disponibles y la cuenta verificada fuera del enfriamiento
Cuando el ADMIN retira 100.00 dos veces con la misma clave y su segundo factor
Entonces hay una sola orden con costo 0.00 y el disponible queda en 0.00

Dada la bandera de retiros del socio apagada
Cuando el ADMIN intenta retirar
Entonces recibe 409 AP-CU149-01 y nada se retiene

Dada una cuenta del negocio registrada hace menos de 72 horas
Cuando el ADMIN intenta retirar
Entonces recibe 422 AP-CU11-03

Dado un código pedido para retirar 100.00 a la cuenta del negocio
Cuando el ADMIN lo usa para retirar 900.00
Entonces recibe 422 AP-CU11-07 y nada se retiene

Dado un negocio con su cuenta en revisión y 1000.00 de ventas
Cuando el ADMIN intenta retirar
Entonces recibe 409 AP-CU149-06, no se retiene nada y el libro no cambia
Y al liberarlo puede retirar todo

Dado un usuario VENTAS del socio
Cuando intenta retirar
Entonces recibe 403 AP-CU149-02

Dado el ADMIN del socio con la cuenta del negocio ya verificada
Cuando la cambia sin evidencia de step-up
Entonces recibe 422 AP-CU11-02 y la cuenta registrada sigue siendo la anterior

Dado un retiro de negocio con la primera firma puesta
Cuando lo consulta quien la puso y después otra persona de Tesorería
Entonces solo quien firmó ve la propuesta como propia
```

## Ver también

[[CU-148 Consultar las ventas y la billetera del socio]] ·
[[CU-143 Dar de alta un socio comercial con su expediente KYB]] ·
[[CU-145 Invitar y administrar a los usuarios del socio]]
