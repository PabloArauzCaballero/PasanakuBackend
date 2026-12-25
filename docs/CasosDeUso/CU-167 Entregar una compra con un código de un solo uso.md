---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-167
criticidad: alta
actores: [Participante, Socio comercial, Sistema]
normas: [Regla 91 (dinero), NIST SP 800-63B-4]
---

# CU-167 — Entregar una compra con un código de un solo uso

> **Objetivo.** Que el negocio cobre lo que entrega y solo lo que entrega: quien compró pide un
> código cuando tiene el producto en la mano, el negocio lo ingresa en su portal, y recién ahí se
> paga desde el saldo retenido. Antes el negocio podía confirmar solo, y ninguna pantalla lo hacía.

## Actores y disparador

- **Actor principal:** un usuario del socio con el permiso `VENTAS_ENTREGAR` (lo tienen `ADMIN` y `VENTAS`), en el mostrador.
- **Actor secundario:** quien compró, que muestra el código o su QR en la app.
- **Sistema:** el trabajo que retoma los pagos que núcleo no pudo asentar.
- **Disparador:** «Mostrar código» en la app y «Confirmar entrega» en Ventas del portal.

## Precondiciones

1. La [[compra_a_aliado]] está `RETENIDA` y su retención no venció.
2. El usuario del negocio tiene un [[representante_socio_comercial]] `ACTIVO` con `VENTAS_ENTREGAR`, y la sucursal de
   la compra le toca. Una compra sin sucursal la confirma solo quien trabaja en todas.

## Flujo principal

1. Quien compró llama a `emitirCodigoDeEntrega`. En una transacción se anula el código vigente y se
   guarda uno nuevo en [[codigo_de_entrega]]: ocho dígitos de un generador criptográfico, del que solo
   queda el HMAC-SHA-256. Vence a los 10 minutos, sin pasar de `compra_a_aliado.expira_en`.
2. La app muestra los ocho dígitos y el QR. El código no se puede volver a leer: se pide otro.
3. El usuario del negocio lo ingresa en `confirmarEntregaDeVenta` con `Idempotency-Key`.
4. **En la misma transacción** se marca `codigo_de_entrega.usado_en` y la compra pasa a
   `ENTREGA_CONFIRMADA` con `entregada_en` y `entregada_por`; las dos escrituras llevan su precondición.
5. Después de esa transacción sigue el pago de [[CU-139 Comprar a un aliado con saldo retenido]]:
   marca la retención, paga y la compra queda `PAGADA`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | La compra no está `RETENIDA` | 422 `AP-CU167-01` |
| 1b | Pide otro código | El anterior queda anulado y ya no sirve |
| 1c | Llega con `Idempotency-Key` | 400: la respuesta quedaría guardada en claro |
| 1d | Falta el secreto del servicio | 503 `AP-CU167-05`; no se emite ni se verifica nada |
| 3a | El código no coincide | 422 `AP-CU167-02` con los intentos que quedan; el intento queda contado aunque se rechace |
| 3b | Venció, se anuló o nunca se pidió | 422 `AP-CU167-03` |
| 3c | Quinto intento fallido | 422 `AP-CU167-04`; quien compró tiene que pedir otro |
| 3d | Rol `ATENCION`, o ve las ventas sin poder entregarlas | 403 `AP-CU167-06`, también por la ruta en desuso |
| 3e | La compra es de otro negocio o de una sucursal que no le toca, o la persona no representa al negocio | 404, sin contar por qué |
| 3f | Quien compró pidió cancelarla | 422 `AP-CU139-06`; desde ese momento no se entrega |
| 4a | Dos personas confirman a la vez con el mismo código | Una lo usa; la otra ve la compra ya confirmada. Un solo pago |
| 5a | Núcleo no responde | 503; la entrega ya quedó confirmada y el trabajo programado termina el pago. Cada fallo duplica la espera de esa compra (tope 30 minutos), sin frenar a las demás; desde el octavo se avisa como error |

## Postcondiciones

- La compra queda `PAGADA`, o `ENTREGA_CONFIRMADA` a la espera del reintento. Nunca vuelve a `RETENIDA`.
- El código usado no sirve para otra compra ni para la misma otra vez.

## Contrato · `openapi/publicidad.yaml`

Publicidad 4.0.0: `emitirCodigoDeEntrega` (`PARTICIPANTE`), `confirmarEntregaDeVenta`
(`PORTAL_SOCIO`) y `confirmarEntregaDeCompra` en desuso, que exige el mismo código.

```ts
export const EntradaCU167 = z.object({
  codigo: z.string().min(8).max(100), // ocho dígitos o el texto del QR
}).strict()

export const ErroresCU167 = {
  COMPRA_SIN_ENTREGA_PENDIENTE: 'AP-CU167-01',
  CODIGO_INCORRECTO: 'AP-CU167-02',
  CODIGO_VENCIDO: 'AP-CU167-03',
  CODIGO_BLOQUEADO: 'AP-CU167-04',
  CODIGO_NO_DISPONIBLE: 'AP-CU167-05',
  ROL_INSUFICIENTE: 'AP-CU167-06',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `COMPRA_SIN_ENTREGA_PENDIENTE` | Se pide un código para una compra que no está retenida |
| `CODIGO_INCORRECTO` | El código no coincide; el detalle trae los intentos que quedan |
| `CODIGO_VENCIDO` | No hay un código vigente: venció, se anuló o no se pidió |
| `CODIGO_BLOQUEADO` | Se agotaron los intentos de ese código |
| `CODIGO_NO_DISPONIBLE` | El servicio no tiene configurado el secreto con el que protege los códigos |
| `ROL_INSUFICIENTE` | El usuario no tiene `VENTAS_ENTREGAR` en ese negocio |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `CodigoSecreto` | Genera, protege y compara el código en tiempo constante; lee el texto del QR |
| Molécula | `CodigosDeEntregaRepositorio` | Emite, cuenta intentos y consume con la precondición en la escritura |
| Organismo | `CU167EntregarConCodigo` | Emisión y verificación |
| Organismo | `EntregaDeCompra` | Confirma y paga; lo retoma `ReintentoDePagos` |
| Página | Ventas del portal y Mis compras de la app | Diálogo de confirmación y pantalla del código |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `nucleo_financiero.pago_a_aliado_asentado` | `ReintentoDePagos`, cada minuto, sobre las `ENTREGA_CONFIRMADA` sin pagar y las cancelaciones sin liberar | `PARTICIPANTE` dueño de la compra (emite) · `PORTAL_SOCIO` con `VENTAS_ENTREGAR` en esa sucursal (confirma) |

## Interfaz

- **App:** código en dos grupos de cuatro, QR, cuenta regresiva y «mostralo recién cuando tengas el producto».
- **Portal:** «Confirmar entrega» en cada venta retenida; el error se muestra en el campo y no borra lo escrito.

## Restricciones aplicables

`R-PUB-20` (un código vigente, de un uso) · `R-PUB-21` (sin código usado no hay entrega confirmada) ·
`R-PUB-08` (idempotencia y precondición en la escritura).

## Evidencia que deja

[[codigo_de_entrega]] · [[compra_a_aliado]] · [[compra_a_aliado_operacion]].

## Criterios de aceptación

```gherkin
Dada una compra RETENIDA y el código que muestra quien compró
Cuando el negocio lo confirma dos veces con la misma clave
Entonces la compra queda PAGADA y se pagó una sola vez

Dado un código vigente
Cuando el negocio ingresa uno distinto cinco veces
Entonces el código queda bloqueado, la compra sigue RETENIDA y el correcto ya no sirve

Dado un código que ya se usó
Cuando alguien lo ingresa en otra compra del mismo negocio
Entonces se rechaza y esa compra no cambia

Dada una entrega confirmada con núcleo caído
Cuando núcleo vuelve y corre el trabajo programado
Entonces la compra queda PAGADA sin que nadie la repita

Dado un usuario de otro negocio o con rol ATENCION
Cuando intenta confirmar la entrega con el código correcto
Entonces recibe 404 o 403 y el código sigue sin usar

Dado un código vigente que la persona muestra
Cuando el negocio lo escanea como QR o lo escribe con espacios
Entonces la entrega se confirma y el código no queda guardado en la base

Dada una compra a la que le quedan dos minutos de retención
Cuando quien compró pide el código
Entonces el código vence con la compra, y una compra vencida ya no lo emite

Escenario: confirmar una entrega de otra sucursal
Dado un usuario limitado a una sucursal
Cuando mira las ventas o confirma una entrega de otra
Entonces no la ve, recibe 404 y el código sigue sin usar
```

## Ver también

[[CU-139 Comprar a un aliado con saldo retenido]] · [[CU-168 Administrar las sucursales del socio]] ·
[[CU-176 Reclamar una compra entregada sin confirmar]]
