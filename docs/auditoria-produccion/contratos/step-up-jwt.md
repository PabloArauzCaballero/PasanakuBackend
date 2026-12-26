# Contrato — evidencia step-up MFA (JWT) entre `identidad` y `nucleo-financiero`

- Fijado el 2026-09-21 en el reparto `PasanakuPromptManager/repartos/2026-09-21/PromptNoche`.
- Emite: `identidad` (`EmisorDeEvidencia`, carril PR1 · Richard). Valida: `nucleo-financiero` (`SegundoFactorStepUp`, carril PR2 · Justin) con el JWKS público de `identidad`, **sin llamar a `identidad` y sin leer su base** (invariante 11). Exige `iss`/`aud`: el decodificador común de `comun-web` (carril PR3 · Leo).
- **No se modifica durante el turno.** Si un carril necesita cambiarlo, lo anota en su daily §6 y se decide al cierre.

## Claims

| Claim | Valor | Quién lo exige |
|---|---|---|
| `alg` / `kid` | `RS256`; `kid` de la misma `RSAKey` que firma el token de acceso, publicada en `/.well-known/jwks.json` | `nucleo-financiero` (JWKS) |
| `iss` | `aportaya-identidad` | `comun-web` y `nucleo-financiero` |
| `aud` | `["aportaya-nucleo-financiero"]` (el token de acceso lleva `["aportaya"]`) | `nucleo-financiero` |
| `sub` | UUID del usuario; debe coincidir con el usuario de la sesión que pide el retiro | `nucleo-financiero` |
| `jti` | UUID, **un solo uso**: se consume con `INSERT … ON CONFLICT DO NOTHING` en `nucleo_financiero.evidencia_mfa_consumida (jti PK, usuario_id, proposito, consumida_en)` dentro de la transacción del CU-11 | `nucleo-financiero` |
| `iat` / `exp` | `exp − iat ≤ PT5M` (`aportaya.mfa.vigencia-evidencia`, configuración, nunca literal); tolerancia de reloj `aportaya.jwt.tolerancia` (default `PT60S`) | ambos |
| `proposito` | `RETIRO` \| `PAGO_QR` \| `TRANSFERENCIA` \| `COMPRA` \| `PAGO_CUOTA` \| `PAGO_AUTOMATICO` \| `COMPRA_EN_MERCADO` \| `CUENTA_DESTINO` \| `CAMBIO_CUENTA` \| `ADMIN`; cada acto exige el suyo | `nucleo-financiero` |
| `desafio_id` | UUID del desafío verificado (`identidad.token_verificacion.id`, `proposito='MFA_RETIRO'`) | trazabilidad |
| `acr` | `mfa` | `nucleo-financiero` |
| `amr` | `["totp"]` \| `["otp"]` \| `["biometria"]` | informativo |

## Cómo se obtiene

1. `POST /sesiones/desafios` `{ proposito: "RETIRO" }` + `Idempotency-Key` → `201 { desafioId, expiraEn }`.
2. `POST /sesiones/desafios/{desafioId}/verificacion` `{ factor: FactorPresentado }` → `200 { evidencia, expiraEn, jti }`. El desafío queda consumido: un segundo intento da `409`.
3. `POST /billetera/retiros` con `evidenciaMfa: <evidencia>` (el campo `factorMfa` se acepta hasta 2026-12-31 por compatibilidad).

## Rechazos que el validador debe producir (y que el doble de prueba debe cubrir)

| Caso | Nivel | Resultado |
|---|---|---|
| Todos los claims correctos, `exp` futura, `jti` nuevo | correcto | acepta → `mfa_verificado = true` |
| `exp` = ahora + 1 s | límite | acepta |
| `exp` = ahora − 1 s (más allá de la tolerancia) | límite | `MFA_INVALIDO` |
| Mismo `jti` presentado dos veces | límite | la segunda → `MFA_INVALIDO` |
| Sin evidencia | inválido | `MFA_REQUERIDO` |
| Firmada con otra clave / `kid` desconocido | inválido | `MFA_INVALIDO` |
| `sub` distinto del usuario de la sesión | inválido | `MFA_INVALIDO` |
| `proposito` ≠ `RETIRO` | inválido | `MFA_INVALIDO` |
| `aud` sin `aportaya-nucleo-financiero` | inválido | `MFA_INVALIDO` |
| Sin `acr = mfa` | inválido | `MFA_INVALIDO` |

## Ejemplo (claves de prueba, nunca reales)

```json
{
  "iss": "aportaya-identidad",
  "aud": ["aportaya-nucleo-financiero"],
  "sub": "00000000-0000-0000-0000-00000000a001",
  "jti": "6f1c2c1e-2a7b-4c1d-9d3e-1b2c3d4e5f60",
  "iat": 1790000000,
  "exp": 1790000300,
  "proposito": "RETIRO",
  "desafio_id": "0d3f9a10-5b6c-4e7d-8f90-1a2b3c4d5e6f",
  "acr": "mfa",
  "amr": ["totp"]
}
```

## v2 — evidencia de OPERADOR atada al acto (propuesta de los consumidores, EJEC10 · R10-03 de REV-10, 2026-12-02)

**Estado: PROPUESTA.** Los consumidores ya la exigen (`entregas` 2.5.0, `nucleo-financiero` 1.7.0); `identidad` todavía
emite v1, así que hasta que emita v2 ninguna firma de operador con evidencia pasa (falla cerrado) y, desde el
2026-12-15T00:00:00Z (tope duro de la convivencia), tampoco sin ella. **La implementa el carril de `identidad`.**

Problema que cierra: con v1, una evidencia `ADMIN` con `aud=aportaya-nucleo-financiero` servía en `entregas`, en
`nucleo-financiero` y en `identidad` (cada uno con su propio almacén de `jti`): un MFA, hasta tres actos, y la
evidencia pedida para la entrega A autorizaba la entrega B por otro monto.

| Claim | Valor | Quién lo exige |
|---|---|---|
| `aud` | la del servicio que ejecuta el acto: `aportaya-entregas` o `aportaya-nucleo-financiero` | cada consumidor, la suya |
| `proposito` | `ADMIN` | los dos |
| `acto` | `AUTORIZAR_ENTREGA` · `EMITIR_DESEMBOLSO` · `ANULAR_DESEMBOLSO` (entregas; desde 2.6.0, R10-18; monto = el de la orden) · `VERIFICAR_CUENTA_DESTINO` (entregas, desde 2.8.0, P-25: SIN monto) · `APROBAR_RETIRO` · `RECHAZAR_RETIRO` (núcleo) | los dos |
| `recurso` | UUID de la entrega (autorizar, emitir), de la **orden de desembolso** (`ANULAR_DESEMBOLSO`, desde entregas 2.8.0 — REV-13 B6; antes, la entrega: una evidencia atada a la entrega se rechaza con AP-CU28-20), de la **cuenta destino** (`VERIFICAR_CUENTA_DESTINO`) o de la orden de retiro (núcleo) | los dos |
| `monto` / `moneda` | cadena decimal exacta del neto de la entrega / del monto de la orden / del monto solicitado del retiro, y su ISO-4217. **Ausentes** en `VERIFICAR_CUENTA_DESTINO` (no se mueve plata): si la evidencia los trae, se rechaza (AP-CU18-09) | los dos |

Cómo se obtiene (cambio en `identidad`, a decidir por su dueño): `POST /sesiones/desafios` recibe además `audiencia`,
`acto`, `recurso`, `monto` y `moneda`; `identidad` los firma tal cual en la evidencia. El consumidor compara cada uno
contra el pedido real (el monto lo lee de su base, nunca del cliente) y consume el `jti` en su transacción.
Pruebas de los consumidores (doble del emisor): `CU22StepUpAtaduraTest` (entregas), `CU11AprobacionStepUpTest`
(`evidenciaAtada`, núcleo).

**Pendiente en `identidad` (EJEC-13, 2026-12-02):** (1) para `ANULAR_DESEMBOLSO` el portal pide la evidencia con
`recurso` = el `ordenId` (identidad la firma tal cual; solo cambia el comentario de `AtaduraDeEvidencia`); (2) emitir
`VERIFICAR_CUENTA_DESTINO` para `aportaya-entregas` **sin** `monto` ni `moneda` (hoy `AtaduraDeEvidencia` exige monto
para esa audiencia: sin el cambio, nadie verifica cuentas y el flujo falla cerrado). Pruebas de entregas contra el doble
del emisor: `CU28AnulacionStepUpTest` (B6) y `CU18VerificacionPorOperadorTest` (P-25).

## v3 — evidencia de RETIRO ligada al retiro (F1.L4.M17, IDCU-SEG-059, 2026-12-10)

Aditivo y convivente con v1 y v2 (regla 96.4.1). Con `proposito: RETIRO`, `POST /sesiones/desafios` acepta el objeto opcional
`ligadura` con los cinco valores del retiro que el titular vio: `cuentaBilleteraId`, `instrumentoDestinoId`, `monto`
(cadena decimal exacta con dos decimales), `moneda` (ISO-4217) y `claveIdempotencia` (la misma `Idempotency-Key` del retiro).
Todos o ninguno; con otro `proposito`, 422 `AP-CU04-12`.

La evidencia que sale lleva un claim más:

| Claim | Valor |
|---|---|
| `ligadura` | SHA-256 en hexadecimal minúscula de `retiro-v1\|<cuenta>\|<destino>\|<monto>\|<moneda>\|<clave>` (UTF-8) |

`nucleo-financiero` recalcula la huella con el retiro que va a ejecutar y la compara en tiempo constante. Rechaza (sin consumir
el `jti`, para poder reintentar con la evidencia correcta): otro monto, otro destino, otra cuenta, otra clave, o una evidencia
sin `ligadura` mientras `aportaya.retiro.exigir-step-up-ligado=true` (por omisión). Una evidencia ligada NO sirve en una ruta
donde el servidor fija la cuenta y el destino (retiro del socio). Vector fijo y pacto:
`contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json` (lo leen las pruebas de los dos servicios).

## v4 — pagar por QR, transferir y comprar (2026-12-25)

Decisión del usuario: esos tres actos piden **siempre** segundo factor, sin importar el monto. identidad 2.7.0 suma los
propósitos `PAGO_QR`, `TRANSFERENCIA` y `COMPRA`, con la misma `ligadura` de v3 y el mismo algoritmo. Diferencias:

- La ligadura es **obligatoria** (sin ella, 422 `AP-CU04-12`): no hay convivencia con la evidencia v1.
- `instrumentoDestinoId` es el `destinoDeConfirmacion` que entrega `nucleo-financiero` 3.0.0: un identificador que resume el QR
  y quien cobra, la cuenta que recibe la transferencia, o la publicación y el negocio de la compra.
- El texto canónico empieza con `pago-qr-v1`, `transferencia-v1` o `compra-v1`. `nucleo-financiero` compara además el claim
  `proposito`: ninguna evidencia sirve para otro acto.
- El `jti` se gasta en la misma transacción que mueve el saldo. Si el pago no ocurre, la evidencia sigue sirviendo hasta vencer.
- Un reintento idéntico con la misma `Idempotency-Key` devuelve el resultado original sin pedir otra evidencia.

Orden de despliegue: base (los dos `CHECK` solo se amplían) → identidad → nucleo-financiero → publicidad y apps.

## v5 — decir en qué cuenta cobro (2026-12-25)

identidad 2.9.0 suma `CUENTA_DESTINO` (`cuenta-destino-v1`), con la `ligadura` obligatoria de v4. No mueve plata, pero decide adónde
va: sin esto, quien tiene solo la sesión de una persona puede desviarle el cobro.

- La verifica **`entregas`** 6.0.0, con `aud = aportaya-entregas`. Los cinco campos los arma `entregas` (`prepararCuentaDestino`,
  `prepararCuentaPrincipal`) y el cliente los copia: `cuentaBilleteraId` es la persona, `monto` va en `0.00`.
- Al registrar, `instrumentoDestinoId` resume número, banco, tipo y moneda con la pimienta del servicio, y la clave es `registrar`.
  El número nunca sale en claro. Al elegir la principal es la cuenta, y la clave nombra la principal anterior.
- `entregas` no guarda los `jti` gastados de este propósito: registrar otra vez la misma cuenta no cambia nada, y la de elegir
  principal deja de valer cuando la principal cambia.
- `CAMBIO_CUENTA` queda como estaba: no se liga a ninguna cuenta y ningún servicio lo acepta.

Orden de despliegue: base (el `CHECK` solo se amplía) → identidad → entregas → app.

## v6 — pagar una cuota con saldo, encender el pago automático y comprar en el mercado entre personas (2026-12-25)

Decisión del usuario: estos tres actos también piden siempre segundo factor. identidad 2.40.0 suma `PAGO_CUOTA`,
`PAGO_AUTOMATICO` y `COMPRA_EN_MERCADO`, con la `ligadura` obligatoria de v4.

- **`COMPRA_EN_MERCADO`** (`mercado-v1`): `instrumentoDestinoId` es la oferta. La verifica `nucleo-financiero` al apartar el
  saldo, y el `jti` se gasta en esa transacción.
- **`PAGO_CUOTA`** (`cuota-v1`): `instrumentoDestinoId` es la obligación y `monto`, su pendiente. La verifica **`aportes`**, que
  es quien cobra la cuota: su evidencia lleva `aud = aportaya-aportes`, así que `nucleo-financiero` la rechaza.
- **`PAGO_AUTOMATICO`** (`pago-automatico-v1`): encenderlo. `instrumentoDestinoId` es la participación, `monto` va en `0.00` y
  `claveIdempotencia` es `encender`, porque no cobra nada en el momento. También la verifica `aportes`. Solo vale si es posterior
  al último cambio de la preferencia: la que se usó antes de apagarlo no lo vuelve a encender.
- **Dentro de las 24 horas posteriores a recuperar la clave (CU-09)** identidad no firma ningún acto que saque plata, salvo
  `PAGO_CUOTA`, y esa evidencia lleva un claim más: **`claveRecuperadaEn`**, entero, segundos desde la época, redondeado hacia
  abajo; si hubo varias recuperaciones en el plazo, la primera. Quien la verifica (`aportes`) la acepta solo si la persona
  participaba del grupo desde **antes** de ese instante (`participaDesde` de `consultarAdmisibilidadDePago`, grupos 3.14.0); si es
  igual, posterior, falta o no se puede leer, rechaza. Fuera del plazo el claim no viaja. Orden de despliegue:
  base → grupos → identidad → aportes → app. Sin `participaDesde`, `aportes` rechaza; y hasta que `aportes` se despliegue la cuota
  sigue como hoy, sin pedir segundo factor.
- `aportes` no lleva una tabla de `jti` gastados. No hace falta: la evidencia de una cuota nombra una obligación y una `Idempotency-Key`, y
  esa pareja identifica un solo pago. Presentarla otra vez devuelve ese mismo pago, incluso si después se revirtió.
