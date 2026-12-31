---
tags:
  - caso-uso
  - modulo/09-auditoria-reportes-y-cumplimiento
codigo: CU-191
criticidad: alta
actores: [Sistemas]
normas: [Regla 98.3 — todo consumidor es idempotente; regla 90.2 — sin cuerpo de mensajes]
---

# CU-191 — Atender los mensajes que nadie pudo procesar

> **Objetivo.** Que un aviso entre servicios que quedó trabado se vea, con su motivo en palabras, y se pueda volver a
> entregar una sola vez, dejando dicho quién lo pidió y por qué.

## Actores y disparador

- **Actor principal:** persona de Sistemas con `TABLERO_SISTEMAS_VER`; para reprocesar, `INCIDENTE_GESTIONAR`.
- **Actores secundarios:** auditoría interna, que solo lee.
- **Disparadores:** una alarma de cola muerta, una revisión o un reclamo por un efecto que no ocurrió.

## Precondiciones

1. La persona tiene sesión y el permiso.
2. La causa del fallo ya se corrigió; si no, el mensaje vuelve a caer y a las tres veces queda apartado.

## Flujo principal

1. Se listan los mensajes de las colas muertas: cola, motivo, cuándo cayó, intentos y situación. El cuerpo no sale.
2. La persona elige una cola, escribe el motivo y confirma.
3. El pedido queda en [[bitacora_evento]], se vuelve a entregar lo pendiente y queda anotado cuántos salieron.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | No hay mensajes | Lista vacía |
| 1b | La cola no responde | `disponible: false`; no se lee como vacía |
| 3a | Ya no queda nada pendiente, por ejemplo porque se pidió dos veces | 409 `NADA_QUE_REPROCESAR`, sin efecto |
| 3b | La cola no responde al reprocesar | 503 `COLA_NO_DISPONIBLE`; el pedido queda anotado |
| 3c | Sin `INCIDENTE_GESTIONAR` | 403: puede mirar, no reprocesar |

## Postcondiciones

- Lo pendiente se entregó una vez a su tópico; el efecto no se duplica porque cada consumidor descarta el `event_id`
  repetido. En la bitácora quedan dos filas: el pedido y el resultado.

## Contrato · `openapi/auditoria.yaml`

`GET /plataforma/colas-muertas` y `POST /plataforma/colas-muertas/{topico}/reprocesos` (con `Idempotency-Key`).

```ts
export const EntradaReprocesarCola = z.object({
  motivo: z.string().min(10).max(500),
}).strict()

export const ErroresCU191 = {
  NADA_QUE_REPROCESAR: 'AP-CU191-01',
  COLA_NO_DISPONIBLE: 'AP-CU191-02',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `NADA_QUE_REPROCESAR` | No hay pendientes en esa cola, o el nombre no es un tópico de la casa |
| `COLA_NO_DISPONIBLE` | El broker no responde |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `MotivoDeFallo` | La clase del error dicha en palabras; puro |
| Molécula | `LectorDeColasMuertas` | Lee la cola sin consumirla y sin el cuerpo |
| Molécula | `ReprocesoDeColaMuerta` | Republica lo pendiente, con tope por mensaje |
| Organismo | `CU191AtenderColasMuertas` | Rastro, turno por tópico y reproceso |
| Página | `RutasDeColasMuertas` (en `PlataformaController`) | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| Los mismos mensajes, a su tópico original | Los consumidores de ese tópico | `TABLERO_SISTEMAS_VER` o `AUDITORIA_LEER`; para reprocesar, `INCIDENTE_GESTIONAR` |

## Interfaz

- **App:** Sin pantalla en la app.
- **Backoffice:** Sistemas › Mensajes sin procesar: lista y confirmación del reproceso. Los avisos que un servicio no
  logra **enviar** se ven aparte, contados por servicio, en Sistemas › Outbox.

## Restricciones aplicables

Ninguna propia.

## Evidencia que deja

[[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un mensaje en la cola muerta
Cuando se lista la bandeja
Entonces aparece con su motivo en palabras y sin su contenido

Dado un mensaje pendiente
Cuando se pide dos veces su reproceso
Entonces sale una vez, el segundo pedido responde 409 NADA_QUE_REPROCESAR
Y la bitácora dice quién lo pidió y por qué

Dado alguien que solo puede mirar
Cuando pide reprocesar
Entonces responde 403

Dado un motivo de menos de diez caracteres
Cuando se pide reprocesar
Entonces responde 400

Dado un envío que un servicio no pudo entregar a la cola
Cuando se le piden sus envíos fallidos
Entonces sale con su motivo en palabras y sin el contenido

Dado alguien sin el permiso del tablero de sistemas
Cuando pide los envíos fallidos
Entonces responde 401 sin sesión y 403 con ella

Dado un parámetro fuera de su dominio
Cuando se piden los envíos fallidos
Entonces responde 400
```

## Envíos que no salieron

Cada servicio publica los suyos en `GET /envios-fallidos/<servicio>` (permiso `TABLERO_SISTEMAS_VER`): evento, aviso, fecha, intentos
y el motivo en palabras, leídos de su propio outbox; ningún servicio lee el de otro (ADR-017). Solo se nombran los avisos declarados visibles; los demás salen como «aviso reservado», con un
motivo único. La pantalla le pregunta a cada uno,
junta las respuestas y dice cuál no contestó. Es solo lectura: los reintenta el relevo.

## Ver también

[[CU-190 Atender los errores de la app y de las webs]] · [[bitacora_evento]]
