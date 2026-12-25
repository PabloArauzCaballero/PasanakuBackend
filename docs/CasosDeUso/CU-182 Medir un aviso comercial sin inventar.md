---
tags:
  - caso-uso
  - modulo/05-notificaciones-y-comunicaciones
codigo: CU-182
criticidad: alta
actores: [Operador de publicidad, Aprobador de publicidad, Participante]
normas: [Regla 90.2.8 — consentimiento; regla 96.3 — transiciones atómicas]
---

# CU-182 — Medir un aviso comercial sin inventar

> **Objetivo.** Que quien mandó el aviso sepa qué pasó, con cada número definido, y que lo que nadie puede medir lo diga.

## Actores y disparador

- **Actor principal:** persona con `PUSH_CAMPANA_GESTIONAR` o `PUSH_CAMPANA_APROBAR`; la app informa el toque.
- **Disparadores:** se abre la ficha de un aviso, o alguien toca el aviso en su teléfono.

## Precondiciones

1. La campaña existe.

## Flujo principal

1. Se cuentan las filas de [[destinatario_campana]]: elegidas, enviadas, aceptadas por el proveedor, tocadas, fallidas, omitidas y en espera.
2. Cada número viaja con su definición.
3. Lo que no se mide viaja sin valor y la pantalla dice «Sin medición».
4. Cuando la persona toca el aviso, la app lo informa una vez.
5. Si la campaña busca que se pague el aporte, un pago **aplicado en el mayor** dentro de las 72 horas del toque cuenta como conversión, una vez por pago.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | La campaña todavía no empezó | Todo «Sin medición», no cero |
| 3a | Recibidos y vistos | Siempre «Sin medición»: FCM informa la entrega solo para Android y Apple no informa la lectura |
| 4a | Toca un aviso que no era suyo | 404, sin distinguir de uno que no existe |
| 4b | El toque llega dos veces | Cuenta uno |
| 5a | El cobro se compensa y el mayor no lo aplica | No cuenta |
| 5b | La campaña solo informa | Conversiones «Sin medición» |

## Postcondiciones

- Ningún número sale de una suposición: o se contó, o dice que no se mide.

## Contrato · `openapi/notificaciones.yaml`

`GET /campanas-push/{campanaId}/resultados` y `POST /campanas-push/toques/{envioId}`.

```ts
export const ErroresCU182 = {
  AVISO_INEXISTENTE: 'AP-CU182-01',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `AVISO_INEXISTENTE` | El aviso no existe, o no era de quien lo informa (la campaña inexistente es `AP-CU180-01`) |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `DestinatarioDeCampanaRepositorio` | Conteos, toque del dueño y conversión dentro de la ventana |
| Organismo | `CU182MedirCampanaPush` | Qué es medible, con su definición |
| Organismo | `AvisosDelCiclo` | Avisa la conversión al aplicarse el pago |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — | — | `PARTICIPANTE` para informar el toque |

## Interfaz

- **App:** Informa el toque al abrir el aviso.
- **Backoffice:** Publicidad › Avisos al teléfono › ficha, «Qué pasó».

## Restricciones aplicables

Ninguna propia: mide lo que dejó [[CU-181 Enviar un aviso comercial a quienes lo aceptaron]].

## Evidencia que deja

[[destinatario_campana]]

## Criterios de aceptación

```gherkin
Dado un aviso enviado
Cuando se piden sus resultados
Entonces RECIBIDOS no trae valor

Dado una persona que tocó un aviso que busca el pago del aporte
Cuando su pago se aplica en el mayor dentro de las 72 horas
Entonces CONVERSIONES suma uno, aunque el evento se repita

Dado un aviso que recibió otra persona
Cuando alguien informa que lo tocó
Entonces responde 404 AVISO_INEXISTENTE y no cuenta

Dado una persona que tocó un aviso que busca el pago del aporte
Cuando su pago se aplica después de las 72 horas
Entonces no cuenta como conversión

Dado un aviso que solo informa
Cuando se piden sus resultados
Entonces CONVERSIONES no trae valor en vez de decir cero
```

## Ver también

[[destinatario_campana]] · [[ADR-086 Avisos comerciales al teléfono]]
