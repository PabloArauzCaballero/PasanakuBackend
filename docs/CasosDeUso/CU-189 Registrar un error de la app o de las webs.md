---
tags:
  - caso-uso
  - modulo/09-auditoria-reportes-y-cumplimiento
codigo: CU-189
criticidad: media
actores: [Sistema]
normas: [Regla 90.2 — datos personales fuera de los registros; regla 96.3 — escrituras atómicas]
---

# CU-189 — Registrar un error de la app o de las webs

> **Objetivo.** Que un error de la app, el sitio o el backoffice llegue a quien puede arreglarlo, agrupado y sin
> datos de la persona, y que registrar nunca empeore lo que la persona está viviendo.

## Actores y disparador

- **Actor principal:** el cliente (app, sitio o backoffice), sin sesión.
- **Actores secundarios:** quien lee Sistemas › Errores (CU-190).
- **Disparadores:** un error que ninguna pantalla atrapó.

## Precondiciones

1. Ninguna: el error puede ocurrir antes de ingresar.

## Flujo principal

1. El cliente envía superficie, versión, plataforma, pantalla, clase del error, código si lo hay, pasos del código, sesión
   al azar, `x-request-id` del pedido que falló y cuántas veces ocurrió. Nunca el mensaje.
2. El servidor limpia de nuevo y calcula la huella.
3. Suma al [[grupo_error_cliente]] de esa huella, o lo crea en `NUEVO`.
4. Suma a la [[sesion_error_cliente]] de esa sesión y versión.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Un campo de más o fuera de su forma | 400, sin efecto |
| 1b | Más de 8 KB, o sin largo declarado | 413, sin leer el cuerpo |
| 1c | Demasiados errores en un minuto | 429 con `Retry-After`, sin efecto |
| 3a | El grupo estaba `RESUELTO` y lo manda una versión nueva | Pasa a `REAPARECIO` en la misma sentencia |
| 3c | Estaba `RESUELTO` y lo manda una versión que ya lo había mandado | Suma y sigue `RESUELTO`: esa persona todavía no actualizó |
| 3b | Ya nacieron demasiados grupos en la última hora | Se descarta y se cuenta; los conocidos siguen sumando |
| 4a | El grupo ya tiene su tope de sesiones | No se agrega la sesión; el total sí suma |
| — | El registro falla o no hay red | El cliente lo ignora; la pantalla sigue igual |

## Postcondiciones

- El total del grupo incluye el error. No queda ningún dato que identifique a la persona.

## Contrato · `openapi/auditoria.yaml`

`POST /plataforma/errores-de-cliente` (`registrarErrorDeCliente`), sin sesión y sin `Idempotency-Key`: es un contador
aproximado y un reintento de más no cambia ninguna decisión.

```ts
export const EntradaErrorDeCliente = z.object({
  superficie: z.enum(['APP_ANDROID', 'APP_IOS', 'APP_WEB', 'BACKOFFICE', 'SITIO']),
  version: z.string().max(40),
  plataforma: z.string().max(40),
  pantalla: z.string().max(300),
  tipo: z.string().max(80),
  codigo: z.string().max(20).optional(),
  pasos: z.array(z.string().max(300)).max(8),
  sesionId: z.string().uuid(),
  correlacion: z.string().max(36).optional(),
  veces: z.number().int().min(1).max(1000),
}).strict()
```

Sin errores de negocio propios: los rechazos son de forma, tamaño y frecuencia.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `ErrorDeCliente` | Limpia y calcula la huella; puro |
| Átomo | `TopeDeRecepcion` | Cuántos entran por minuto |
| Molécula | `ErroresDeClienteRepositorio` | Suma en una sola sentencia y vence el detalle |
| Organismo | `CU189RegistrarErrorDeCliente` | Transacción, topes y métricas |
| Página | `RutasDeErroresDeCliente` (en `PlataformaController`) | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (métricas `aportaya.errores_cliente.*`) | `OlvidoDeErroresDeCliente`, una vez por día | — (pública, ADR-090) |

## Interfaz

- **App:** sin pantalla propia.
- **Backoffice:** Sistemas › Errores (CU-190).

## Restricciones aplicables

Ninguna propia: son contadores técnicos y no forman parte de la bitácora sellada.

## Evidencia que deja

[[grupo_error_cliente]] · [[sesion_error_cliente]]

## Criterios de aceptación

```gherkin
Dado un error nuevo
Cuando llega dos veces desde dos sesiones
Entonces hay un grupo NUEVO con el total y dos sesiones

Dado un error resuelto
Cuando vuelve desde una version nueva
Entonces queda en REAPARECIO

Dado un error resuelto
Cuando lo manda alguien que sigue con la version vieja
Entonces suma y sigue RESUELTO

Dado un detalle vencido
Cuando corre el olvido con el rol del servicio
Entonces se borra y el total del grupo queda

Dado un error resuelto cuyo detalle por sesion se lleno o ya vencio
Cuando vuelve desde una version que ya lo habia mandado
Entonces sigue RESUELTO

Dado un error visto en mas de 50 versiones
Cuando llega desde otra
Entonces el grupo recuerda las ultimas 50, sin repetir

Dado un cliente que pasa su tope
Cuando se descarta un envio
Entonces queda contado para que la pantalla lo avise
```

## Ver también

[[CU-190 Atender los errores de la app y de las webs]] · [[ADR-090 Registro propio de errores de los clientes]] · [[grupo_error_cliente]] · [[sesion_error_cliente]]
