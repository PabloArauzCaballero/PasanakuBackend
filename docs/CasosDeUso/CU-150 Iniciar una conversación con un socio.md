---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-150
criticidad: media
actores: [Participante, Socio comercial]
normas: [D2, D9 de Pablo (2026-12-05), Regla 90.1.3 (objeto), Regla 98.2 (dependencias)]
---

# CU-150 — Iniciar una conversación con un socio

> **Objetivo.** Que un cliente le escriba a un socio desde su tienda o desde un producto, y que siempre caiga en la misma conversación con ese socio. Sin chat entre clientes (D2).

## Actores y disparador

- **Actor principal:** el participante (cliente).
- **Actor secundario:** los miembros `ADMIN` o `ATENCION` del socio, que la ven en su bandeja ([[CU-154 Organizar la bandeja del socio en carpetas]]).
- **Disparador:** «Escribir al socio» en la página del socio o en el detalle de un producto (Ola 1).

## Precondiciones

1. La persona tiene sesión de participante.
2. El socio existe y está `ACTIVO` en publicidad.

## Flujo principal

1. La app envía `iniciarConversacion` con `socioId` y, si viene de un producto, `publicacionId`.
2. El sistema verifica el socio con `GET /publicidad/socios/{socioId}` (timeout 2 s, circuit breaker) y, si hay producto, que sea de ese socio.
3. Si ya existe la conversación del par (cliente, socio), la devuelve (200). Si no, la crea `ACTIVA` con la foto del nombre público del socio y la fila de participante del cliente (201). La unicidad la garantiza la base.
4. Si vino de un producto, agrega un mensaje `SISTEMA` «Consulta sobre: <título>» (una vez por producto y conversación) para dar contexto al socio.
5. `listarMisConversaciones` devuelve las conversaciones del cliente, más recientes primero, con no leídos.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El socio no existe o no está `ACTIVO` | 404, nada se crea |
| 1b | La persona es miembro de ese socio | 422 `AP-CU150-01`: no se escribe a sí mismo |
| 2a | El producto no es de ese socio o no está publicado | 422 `AP-CU150-02` |
| 2b | Publicidad no responde o el circuito está abierto | 503 `AP-CU150-03`, nada se crea (falla cerrado) |
| 3a | Dos inicios simultáneos del mismo par | Una sola conversación; el segundo recibe la misma (200) |
| — | La conversación no existe o la persona no es su cliente ni un miembro ADMIN/ATENCIÓN del socio | 404, sin contar por qué (BOLA) |
| — | Sin sesión / con un rol que no es participante | 401 / 403 |

## Postcondiciones

- Existe una única conversación por par (cliente, socio) y el cliente es su participante `CLIENTE`.
- El socio no ve el teléfono ni el correo del cliente: ve nombre de pila e inicial (C7).

## Contrato · `openapi/conversaciones.yaml` 0.1.0

Operaciones (todas `PARTICIPANTE`): `iniciarConversacion` (`POST /conversaciones`), `listarMisConversaciones` (`GET /conversaciones`) y `verConversacion` (`GET /conversaciones/{conversacionId}`).

```ts
export const EntradaCU150 = z.object({
  socioId: z.string().uuid(),
  publicacionId: z.string().uuid().optional(),
}).strict()

export const ErroresCU150 = {
  NO_SE_ESCRIBE_A_SI_MISMO: 'AP-CU150-01',
  PUBLICACION_DE_OTRO_SOCIO: 'AP-CU150-02',
  SOCIO_NO_VERIFICABLE: 'AP-CU150-03',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `NO_SE_ESCRIBE_A_SI_MISMO` | Quien inicia es miembro del socio |
| `PUBLICACION_DE_OTRO_SOCIO` | El producto no es de ese socio o no está publicado |
| `SOCIO_NO_VERIFICABLE` | Publicidad no respondió a tiempo: no se crea una conversación sin socio verificado |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `ParDeConversacion` | Cliente + socio; rechaza al miembro del propio socio |
| Molécula | `ConversacionRepositorio` | `INSERT … ON CONFLICT (cliente_id, socio_comercial_id) DO NOTHING` y relectura |
| Molécula | `SociosPorHttp` | Puerto `SociosDelMarketplace` contra publicidad, con timeout y breaker |
| Organismo | `CU150IniciarConversacion` | Verifica, crea o devuelve, agrega el mensaje de contexto |
| Página | Botón «Escribir al socio» y lista de chats en `apps/movil` | Entrada y bandeja del cliente |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.conversacion_iniciada` (outbox) | — | `PARTICIPANTE` · cliente de la conversación o miembro ADMIN/ATENCIÓN para leer |

## Interfaz

- **App:** botón «Escribir al socio» en la página del socio y en el producto; abre la conversación. Lista «Mensajes» con no leídos, último mensaje y hora; vacío que orienta («Escribile a un socio desde la tienda»).
- **Portal del socio:** la conversación aparece en la bandeja ([[CU-154 Organizar la bandeja del socio en carpetas]]).

## Restricciones aplicables

`R-CHT-04` (la conversación no cambia de cliente ni de socio; sus contadores no retroceden).

## Evidencia que deja

`conversacion` · `participante_conversacion` · `mensaje_chat` (`SISTEMA`) · `bitacora_evento`.

## Criterios de aceptación

```gherkin
Dado un participante con sesión y un socio ACTIVO
Cuando inicia una conversación con el socio dos veces
Entonces recibe la misma conversación y existe una sola

Dado un participante que inicia desde un producto de otro socio
Cuando pide iniciar la conversación
Entonces recibe 422 AP-CU150-02 y no se crea nada

Dado que publicidad no responde
Cuando un participante inicia una conversación
Entonces recibe 503 AP-CU150-03 y no se crea nada

Dado un participante que no es parte de una conversación
Cuando pide ver esa conversación
Entonces recibe 404
```

## Ver también

[[CU-151 Enviar un mensaje al socio o al cliente]] · [[CU-152 Recibir mensajes en tiempo real y reanudar tras un corte]] · [[CU-153 Reaccionar a un mensaje]] · [[CU-154 Organizar la bandeja del socio en carpetas]] · [[CU-155 Bloquear, silenciar y apagar el visto]] · [[CU-156 Borrar un mensaje]] · [[CU-157 Denunciar un mensaje y moderarlo]] · [[ADR-070 Servicio conversaciones]] · [[ADR-071 Protocolo de tiempo real de conversaciones]]
