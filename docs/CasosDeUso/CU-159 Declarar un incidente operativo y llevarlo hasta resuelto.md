---
tags:
  - caso-uso
  - modulo/09-auditoria-reportes-y-cumplimiento
codigo: CU-159
criticidad: media
actores: [Sistemas]
normas: [Regla 91.2 — invariantes en la base; regla 96.3 — transiciones atómicas]
---

# CU-159 — Declarar un incidente operativo y llevarlo hasta resuelto

> **Objetivo.** Que una caída o degradación quede registrada en el momento en que se
> detecta, y que su avance (mitigado, post mortem, resuelto) deje rastro de quién lo
> movió y cuándo, en vez de reconstruirlo de memoria al día siguiente.

## Actores y disparador

- **Actor principal:** persona de Sistemas con `INCIDENTE_GESTIONAR`.
- **Actores secundarios:** quien lee Sistemas › Incidentes (`TABLERO_SISTEMAS_VER`).
- **Disparadores:** una alerta, un reclamo o la pantalla de Servicios muestra una caída.

## Precondiciones

1. La persona tiene sesión y el permiso `INCIDENTE_GESTIONAR`.
2. Para avanzar, el incidente existe y está en la etapa que la persona vio.

## Flujo principal

1. Se declara el incidente: se crea [[incidente_operativo]] en `DETECTADO` con título,
   severidad (`SEV1`/`SEV2`/`SEV3`), sistema afectado, descripción e impacto en usuarios,
   y un `codigo` legible `INC-AAAAMMDD-XXXX`.
2. Se deja la declaración en [[bitacora_evento]] (`CREACION`, entidad `incidente_operativo`).
3. Se avanza de a una etapa: `DETECTADO → MITIGADO → POST_MORTEM → RESUELTO`. El cambio es
   un `UPDATE` con la etapa vista como precondición, y deja su fila `CAMBIO_ESTADO` en la
   bitácora con la nota de quien lo movió.
4. Al pasar a `POST_MORTEM` se exige la causa raíz; las acciones correctivas son opcionales.
5. Al pasar a `RESUELTO` se fija `resuelto_en`.

### Lo que detecta el sistema solo

Cinco hechos abren su incidente sin que nadie lo declare: una cadena de transparencia rota, un sorteo que no
verifica, un extracto descuadrado, una discrepancia con el proveedor de pagos y una liquidación que no cuadra
con el libro. Queda guardado qué lo abrió y sobre qué registro, nunca importes. Mientras siga sin resolver, el
mismo hecho no abre otro (`R-AUD-17`); si vuelve después de resuelto, sí. Las alarmas ALR-21, 22 y 23 suenan
mientras quede alguno abierto.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | Se pide saltar una etapa o volver atrás | 422 `ETAPA_NO_ADMITIDA`, sin efecto |
| 3b | Otra persona movió el incidente entre que se vio y se envió | 409 `INCIDENTE_CAMBIO_DE_ETAPA`, sin efecto |
| 4a | Se pide `POST_MORTEM` sin causa raíz | 422 `CAUSA_RAIZ_REQUERIDA`, sin efecto |
| 3c | El incidente no existe | 404 `INCIDENTE_INEXISTENTE` |
| — | La misma declaración llega dos veces con la misma `Idempotency-Key` | Se devuelve la primera respuesta; no se crea otro incidente |

## Postcondiciones

- El incidente tiene una etapa vigente y su historia completa en la bitácora encadenada.

## Contrato · `openapi/auditoria.yaml`

`POST /plataforma/incidentes` (`declararIncidente`) y
`POST /plataforma/incidentes/{incidenteId}/etapa` (`avanzarEtapaDeIncidente`), las dos con
`Idempotency-Key`. La lista sigue siendo `GET /indicadores/operacion/incidentes`.

```ts
export const EntradaDeclararIncidente = z.object({
  titulo: z.string().min(5).max(160),
  severidad: z.enum(['SEV1', 'SEV2', 'SEV3']),
  sistemaAfectado: z.string().min(2).max(60),
  descripcion: z.string().min(10).max(4000),
  impactoUsuarios: z.number().int().min(0),
}).strict()

export const EntradaAvanzarEtapa = z.object({
  desde: z.enum(['DETECTADO', 'MITIGADO', 'POST_MORTEM']),
  hacia: z.enum(['MITIGADO', 'POST_MORTEM', 'RESUELTO']),
  nota: z.string().min(5).max(1000),
  causaRaiz: z.string().min(10).max(4000).optional(),
  accionesCorrectivas: z.string().max(4000).optional(),
}).strict()

export const ErroresCU159 = {
  ETAPA_NO_ADMITIDA: 'AP-CU159-01',
  CAUSA_RAIZ_REQUERIDA: 'AP-CU159-02',
  INCIDENTE_CAMBIO_DE_ETAPA: 'AP-CU159-03',
  INCIDENTE_INEXISTENTE: 'AP-CU159-04',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `ETAPA_NO_ADMITIDA` | `hacia` no es la etapa siguiente de `desde` |
| `CAUSA_RAIZ_REQUERIDA` | Se pide `POST_MORTEM` sin `causaRaiz` |
| `INCIDENTE_CAMBIO_DE_ETAPA` | El incidente ya no está en `desde` (otra persona lo movió) |
| `INCIDENTE_INEXISTENTE` | No hay incidente con ese identificador |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `EtapaDeIncidente` | Qué etapa sigue y qué exige; puro |
| Molécula | `GestionDeIncidentesRepositorio` | Insert y `UPDATE` condicionado sobre `incidente_operativo` |
| Molécula | `BitacoraRepositorio` | La fila encadenada de cada paso |
| Organismo | `DeclararIncidente` · `AvanzarEtapaDeIncidente` | Transacción: cambio y bitácora juntos |
| Página | `RutasDeIncidentes` (en `PlataformaController`) | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (la bitácora es el rastro) | — | `INCIDENTE_GESTIONAR` |

## Interfaz

- **App:** Sin pantalla en la app.
- **Backoffice:** Sistemas › Incidentes: formulario para declarar y acción «Avanzar etapa»
  en cada fila abierta.

## Restricciones aplicables

`R-AUD-01`

## Evidencia que deja

[[incidente_operativo]] · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado una persona con INCIDENTE_GESTIONAR
Cuando declara un incidente SEV2 sobre aportes
Entonces existe incidente_operativo en DETECTADO con codigo INC-
Y la bitácora tiene una fila CREACION de ese incidente

Dado un incidente declarado
Cuando se lo avanza por mitigado, post mortem con causa raíz y resuelto
Entonces queda RESUELTO con resuelto_en
Y la bitácora tiene una fila por cada paso

Dado un incidente en DETECTADO
Cuando se pide pasarlo a POST_MORTEM
Entonces responde 422 ETAPA_NO_ADMITIDA y sigue en DETECTADO

Dado un incidente en MITIGADO
Cuando se pide POST_MORTEM sin causa raíz
Entonces responde 422 CAUSA_RAIZ_REQUERIDA

Dado un identificador que no corresponde a ningún incidente
Cuando se pide avanzarlo
Entonces responde 404 INCIDENTE_INEXISTENTE

Dado un hecho grave detectado por el sistema
Cuando llega su aviso
Entonces hay un incidente en DETECTADO con su registro y su rastro, y la alarma lo cuenta hasta que se resuelve

Dado un incidente ya resuelto
Cuando el mismo hecho vuelve a pasar
Entonces abre otro: no estaba arreglado
```

## Ver también

[[incidente_operativo]] · [[bitacora_evento]]
