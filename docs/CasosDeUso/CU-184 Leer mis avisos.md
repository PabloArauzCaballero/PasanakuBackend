---
tags:
  - caso-uso
  - modulo/05-notificaciones-y-comunicaciones
codigo: CU-184
criticidad: alta
actores: [Participante]
normas: [Regla 90.1 — acceso por propiedad del recurso; regla 90.2.1 — nada de datos personales en registros]
---

# CU-184 — Leer mis avisos

> **Objetivo.** Que la persona encuentre en la app todo lo que se le avisó, aunque el teléfono no haya sonado ni el correo haya llegado.

## Actores y disparador

- **Actor principal:** la persona dueña de la cuenta, con `PARTICIPANTE`.
- **Disparadores:** abre la bandeja, toca un aviso o vuelve a la app.

## Precondiciones

1. Hay sesión. La persona sale de la sesión: ninguna operación recibe de quién es la bandeja.

## Flujo principal

1. Se leen sus filas de [[bandeja_entrada]], de la más nueva a la más vieja, con la fecha de su [[notificacion]].
2. Viaja cuántos avisos faltan leer, los de la cuenta y los de publicidad por separado.
3. Al tocar un aviso queda leído y se abre la pantalla que lo explica.
4. «Marcar todos» marca los recibidos hasta el más nuevo que se mostró.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El push o el correo no salieron | El aviso está igual en la bandeja (D-15, [[CU-80 Despachar una notificación]]) |
| 1b | Un operador con rol privilegiado abre su bandeja | Ve solo la suya, aunque la base le permita leer otras |
| 1c | Es un código de un solo uso | No se lista: quien use una sesión abierta ajena no puede leer ahí el segundo factor |
| 1d | Filtra la publicidad | Salen solo los avisos comerciales; el sorteo o el turno de un grupo son de su cuenta |
| 3a | El aviso es de otra persona | 404, igual que uno que no existe |
| 3b | Lo toca dos veces | Se conserva la primera lectura |
| 4a | Llega un aviso mientras mira la lista | Sigue sin leer |

## Postcondiciones

- Leer no cambia el aviso ni borra nada: solo queda cuándo se leyó.
- Un aviso comercial que se manda ([[CU-181 Enviar un aviso comercial a quienes lo aceptaron]]) deja una fila en la bandeja, una por envío.

## Contrato · `openapi/notificaciones.yaml`

`GET /bandeja`, `POST /bandeja/leidos` y `POST /bandeja/{avisoId}/leido`.

```ts
export const ErroresCU184 = {
  AVISO_INEXISTENTE: 'AP-CU184-01',
  CURSOR_A_MEDIAS: 'AP-CU184-02',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `AVISO_INEXISTENTE` | El aviso no existe, o no es de quien pregunta |
| `CURSOR_A_MEDIAS` | Llega la fecha sin el aviso, o al revés |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `BandejaRepositorio` | Leer, contar y marcar, siempre por la persona |
| Molécula | `CampanaEnBandeja` | El aviso comercial en la bandeja, una vez por envío |
| Organismo | `CU184LeerMisAvisos` | Página, contadores y lectura |
| Página | `apps/movil` — Notificaciones | Lista por día, filtro y contador |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — | — | `PARTICIPANTE` |

## Interfaz

- **App:** campana con los avisos de la cuenta sin leer, y pantalla «Notificaciones» con sus cuatro estados.
- **Backoffice:** No tiene pantalla: la bandeja es de la persona.

## Restricciones aplicables

`R-NOT-03`

## Evidencia que deja

[[bandeja_entrada]] (`leida_en`)

## Criterios de aceptación

```gherkin
Dado una persona con avisos
Cuando abre su bandeja
Entonces ve los suyos, del más nuevo al más viejo, y cuántos le faltan leer

Dado un aviso de otra persona
Cuando se intenta marcar como leído
Entonces responde 404 AVISO_INEXISTENTE y sigue sin leer

Dado un aviso que llega mientras la persona mira su bandeja
Cuando marca todos como leídos
Entonces el nuevo sigue sin leer

Dado un aviso comercial y uno del sorteo de un grupo
Cuando filtra la publicidad
Entonces sale solo el comercial, y el sorteo queda entre los de su cuenta

Dado un código de un solo uso
Cuando la persona abre su bandeja
Entonces el código no aparece

Dado varios avisos del mismo instante
Cuando se recorren las páginas
Entonces cada uno sale una vez

Dado avisos comerciales leídos dentro del mes, leídos después y sin leer
Cuando se calculan los avisos comerciales abiertos de ese mes
Entonces cuenta como leídos solo los leídos hasta el cierre, incluido marcar todos

Dado un mes sin avisos comerciales en la bandeja
Cuando se calculan los avisos comerciales abiertos de ese mes
Entonces no hay valor
```

## Ver también

[[CU-80 Despachar una notificación]] · [[CU-181 Enviar un aviso comercial a quienes lo aceptaron]] · [[bandeja_entrada]]
