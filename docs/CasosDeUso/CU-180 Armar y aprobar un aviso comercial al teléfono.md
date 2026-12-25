---
tags:
  - caso-uso
  - modulo/05-notificaciones-y-comunicaciones
codigo: CU-180
criticidad: alta
actores: [Operador de publicidad, Aprobador de publicidad, Participante]
normas: [Regla 90.2.8 — consentimiento; regla 96.3 — transiciones atómicas]
---

# CU-180 — Armar y aprobar un aviso comercial al teléfono

> **Objetivo.** Que alguien que no es de sistemas escriba un aviso, lo pruebe en su teléfono y lo mande a revisar, y que no salga nada sin que otra persona lo apruebe.

## Actores y disparador

- **Actor principal:** persona con `PUSH_CAMPANA_GESTIONAR` (escribe) y otra con `PUSH_CAMPANA_APROBAR` (aprueba).
- **Disparadores:** alguien quiere contar una novedad a quienes aceptaron recibir avisos comerciales.

## Precondiciones

1. La persona tiene sesión y uno de los dos permisos. Son un par incompatible: nadie tiene los dos.

## Flujo principal

1. Se crea la [[campana_push]] en `BORRADOR`: nombre interno, título (50), mensaje (150), pantalla que abre, público, objetivo y, si quiere, fecha. El texto es igual para todos y no admite datos de nadie.
2. Se la manda de prueba al teléfono propio. No cuenta en los resultados ni en el tope.
3. Se pide aprobación: `EN_REVISION`.
4. Otra persona ve el texto, el público y a cuántas personas alcanza, y la aprueba: `APROBADA`. Se aprueba la edición que leyó.
5. El envío es [[CU-181 Enviar un aviso comercial a quienes lo aceptaron]].

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | La pantalla elegida no está en la lista cerrada, o el texto lleva una variable | 422 `TEXTO_O_FECHA_INVALIDOS` |
| 2a | La persona no tiene la app con avisos permitidos | 422 `SIN_TELEFONO_PROPIO` |
| 4a | La aprueba quien la creó | 409 `REVISA_LA_MISMA_PERSONA`, sin efecto |
| 4b | La campaña se editó después de que la leyó | 409 `LA_CAMPANA_CAMBIO`, sin efecto |
| 4c | La devuelve sin motivo | 422 `FALTA_EL_MOTIVO` |
| — | Se corrige una campaña en revisión o devuelta | Vuelve a `BORRADOR` y sube la edición |
| — | La misma creación llega dos veces con la misma `Idempotency-Key` | Se devuelve la primera; no se crea otra |

## Postcondiciones

- Queda quién la creó, quién la revisó y cuándo; ninguna campaña sale sin dos personas.

## Contrato · `openapi/notificaciones.yaml`

`/campanas-push` (crear, listar), `/campanas-push/{campanaId}` (ver, editar) y sus pasos: `revision`, `prueba`, `aprobacion`, `rechazo`, `pausa`, `reanudacion`, `cancelacion`. Los públicos, con cuántas personas alcanzan, en `/campanas-push/publicos`.

```ts
export const ErroresCU180 = {
  CAMPANA_INEXISTENTE: 'AP-CU180-01',
  TEXTO_O_FECHA_INVALIDOS: 'AP-CU180-02',
  REVISA_LA_MISMA_PERSONA: 'AP-CU180-03',
  SIN_TELEFONO_PROPIO: 'AP-CU180-04',
  FALTA_EL_MOTIVO: 'AP-CU180-05',
  LA_CAMPANA_CAMBIO: 'AP-CU180-06',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CAMPANA_INEXISTENTE` | No hay campaña con ese identificador |
| `TEXTO_O_FECHA_INVALIDOS` | El texto, la pantalla o la fecha no se pueden usar |
| `REVISA_LA_MISMA_PERSONA` | Quien la creó intenta aprobarla o devolverla |
| `SIN_TELEFONO_PROPIO` | Se pide la prueba sin un teléfono propio registrado |
| `FALTA_EL_MOTIVO` | Se devuelve sin decir por qué |
| `LA_CAMPANA_CAMBIO` | Cambió de estado o de edición desde que se la leyó |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `TextoDeCampana` | Largos, sin variables, destino de la lista cerrada; puro |
| Molécula | `CampanaPushRepositorio` | `UPDATE` con estado, edición y autora distinta como precondición |
| Organismo | `CU180GestionarCampanaPush` | La transición y su evento en una transacción |
| Página | `CampanasPushController` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `notificaciones.campana_push_cambio_de_estado` | — | `PUSH_CAMPANA_GESTIONAR` · `PUSH_CAMPANA_APROBAR` |

## Interfaz

- **App:** Sin pantalla en la app.
- **Backoffice:** Publicidad › Avisos al teléfono: lista, editor con vista previa y ficha.

## Restricciones aplicables

`R-SEG-04`

## Evidencia que deja

[[campana_push]]

## Criterios de aceptación

```gherkin
Dado un aviso en revisión que creó una persona
Cuando esa misma persona lo aprueba
Entonces responde 409 REVISA_LA_MISMA_PERSONA y sigue en revisión

Dado un aviso que se editó después de que lo leyeron
Cuando se aprueba la edición anterior
Entonces responde 409 LA_CAMPANA_CAMBIO

Dado un texto vacío, largo o con una variable, un destino que mueve dinero o una fecha pasada
Cuando se guarda el aviso
Entonces responde 422 TEXTO_O_FECHA_INVALIDOS y no se crea

Dado un aviso guardado
Cuando quien lo escribió pide una prueba
Entonces sale solo a su teléfono y no cuenta en los resultados
```

## Ver también

[[campana_push]] · [[ADR-086 Avisos comerciales al teléfono]]
