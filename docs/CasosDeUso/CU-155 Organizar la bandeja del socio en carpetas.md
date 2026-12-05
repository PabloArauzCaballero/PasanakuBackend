---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-155
criticidad: baja
actores: [Socio comercial]
normas: [Pedido literal de Pablo (carpetas solo para el socio), D14 (roles del socio)]
---

# CU-155 — Organizar la bandeja del socio en carpetas

> **Objetivo.** Que el equipo del socio ordene su bandeja en carpetas compartidas, sin que el cliente lo vea.

## Actores y disparador

- **Actor principal:** un miembro `ADMIN` o `ATENCION` del socio.
- **Disparador:** la bandeja del portal del socio.

## Precondiciones

1. La persona es miembro ACTIVO del socio con rol ADMIN o ATENCIÓN (réplica `miembro_socio_chat`; doble declarado hasta el contrato de la Ola 2).

## Flujo principal

1. `listarBandejaDelSocio` devuelve las conversaciones del socio, más recientes primero, filtrables por carpeta (o «sin carpeta») y por no leídas, paginadas con cursor estable.
2. `crearCarpeta` con `nombre` (≤ 40) y `orden`; `editarCarpeta` cambia nombre u orden; `borrarCarpeta` la desactiva y deja sus conversaciones sin carpeta.
3. `moverConversacionACarpeta` pone la conversación en una carpeta activa del mismo socio o la saca (`carpetaId: null`) y emite `CONVERSACION_ACTUALIZADA` solo hacia el lado del socio.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | Ya existe una carpeta con ese nombre en el socio | 409 `AP-CU155-01` |
| 2b | El socio ya tiene 30 carpetas activas | 422 `AP-CU155-02` |
| 3a | La carpeta está desactivada o es de otro socio | 409 `AP-CU155-03` |
| 1a | La persona es miembro VENTAS, no es miembro o es el cliente | 404 (el cliente no sabe que existen carpetas) |
| 1b | Filtro o cursor inválido | 400 de validación del contrato |
| — | Sin sesión / con un rol que no es participante | 401 / 403 |

## Postcondiciones

- Cada conversación está en cero o una carpeta activa de su socio.
- El cliente nunca recibe un evento de carpeta.

## Contrato · `openapi/conversaciones.yaml` 0.1.0

Operaciones (`PARTICIPANTE` + miembro ADMIN/ATENCIÓN del socio): `listarBandejaDelSocio` (`GET /conversaciones/socios/{socioId}/bandeja`), `listarCarpetasDelSocio`, `crearCarpeta` (`GET`/`POST /conversaciones/socios/{socioId}/carpetas`), `editarCarpeta`, `borrarCarpeta` (`PATCH`/`DELETE …/carpetas/{carpetaId}`) y `moverConversacionACarpeta` (`PUT /conversaciones/{conversacionId}/carpeta`).

```ts
export const EntradaCU155 = z.object({
  nombre: z.string().trim().min(1).max(40),
  orden: z.number().int().min(0).max(999),
}).strict()

export const ErroresCU155 = {
  CARPETA_DUPLICADA: 'AP-CU155-01',
  LIMITE_DE_CARPETAS: 'AP-CU155-02',
  CARPETA_NO_DISPONIBLE: 'AP-CU155-03',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CARPETA_DUPLICADA` | Ya hay una carpeta con ese nombre en el socio |
| `LIMITE_DE_CARPETAS` | El socio ya tiene 30 carpetas activas (configurable) |
| `CARPETA_NO_DISPONIBLE` | La carpeta está desactivada o es de otro socio |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `RolQueAtiende` | ADMIN y ATENCIÓN sí; VENTAS no (D14, C1) |
| Molécula | `CarpetaRepositorio` | Únicos por socio y nombre; desactivación lógica |
| Molécula | `MiembrosDelSocio` | Puerto sobre la réplica; doble en tres niveles hasta la Ola 2 |
| Organismo | `CU155OrganizarBandeja` | Bandeja, carpetas y movimiento con la precondición en la escritura |
| Página | Bandeja del portal del socio | Panel de carpetas, lista y conversación |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.evento_publicado` (`CONVERSACION_ACTUALIZADA`, solo lado socio) | — | `PARTICIPANTE` · miembro ADMIN/ATENCIÓN del socio |

## Interfaz

- **Portal del socio:** columna de carpetas (Todas, Sin carpeta, las propias con contador de no leídas), crear/renombrar/borrar con confirmación, mover por menú «Mover a…» accesible por teclado (no solo arrastrar).

## Restricciones aplicables

`R-CHT-06` (una conversación sólo va a una carpeta de su mismo socio y una carpeta no cambia de socio: la base rechaza
el cruce aunque la app no lo valide; la app responde antes `AP-CU155-03`). La unicidad la da
`UNIQUE (socio_comercial_id, nombre)`; el contador de versión cumple `R-CHT-04`.

## Evidencia que deja

`carpeta_chat` · `conversacion.carpeta_chat_id` · `evento_conversacion` · `bitacora_evento`.

## Criterios de aceptación

```gherkin
Dado un miembro ATENCION del socio
Cuando crea la carpeta Pedidos dos veces
Entonces la segunda vez recibe 409 AP-CU155-01

Dado un miembro VENTAS del socio
Cuando pide la bandeja del socio
Entonces recibe 404

Dado un cliente de una conversación
Cuando pide las carpetas del socio
Entonces recibe 404 y no ve ninguna
```

## Ver también

[[CU-151 Iniciar una conversación con un socio]] · [[CU-152 Enviar un mensaje al socio o al cliente]] · [[CU-153 Recibir mensajes en tiempo real y reanudar tras un corte]] · [[CU-154 Reaccionar a un mensaje]] · [[CU-156 Bloquear, silenciar y apagar el visto]] · [[CU-157 Borrar un mensaje]] · [[CU-158 Denunciar un mensaje y moderarlo]] · [[ADR-070 Servicio conversaciones]] · [[ADR-071 Protocolo de tiempo real de conversaciones]]
