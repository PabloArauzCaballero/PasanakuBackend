---
tags:
  - caso-uso
  - modulo/02-grupos-cupos-turnos-y-gobernanza
codigo: CU-63
criticidad: alta
actores: [Participante proponente, Participantes votantes, Sistema]
normas: [Gobernanza del grupo, debido proceso]
---

# CU-63 — Proponer y votar un acuerdo

> **Objetivo.** Que las decisiones que afectan a todos **no las tome uno solo**.
> Reemplazar a un participante por una persona invitada o disolver el grupo
> son actos colectivos: se proponen, se votan con quórum y quedan registrados con
> el voto de cada uno.

## Actores y disparador

- **Actor principal:** cualquier participante habilitado (según reglamento).
- **Disparador:** una acción que el sistema clasifica como no unilateral, o una
  propuesta espontánea.

## Precondiciones

1. El [[grupo]] está `EN_CURSO` y tiene `quorum_decisiones` configurado.
2. El proponente es [[participante]] `ACTIVO`.

## Flujo principal

1. Se crea [[acuerdo]] con `tipo` (`TRASPASO_CUPO`, `DISOLUCION`; desde 2026-12-10, H3.S4.M5/M6, el grupo
   ya no vota condonaciones, expulsiones ni cambios de reglamento: la mora se resuelve por expediente). `PERMUTA` y `REPETIR_SORTEO` se retiraron (2026-12-02, ADR-059): el orden
   de cobro sale solo de la calificación al iniciar, no se sortea ni se permuta,
   `referencia_afectada_id`, `descripcion`, `quorum_requerido` copiado del grupo y
   `fecha_limite_votacion`. Estado `EN_VOTACION`.
2. Se notifica a todos los participantes con el plazo.
3. Cada uno emite [[voto_participante]] (`A_FAVOR`, `EN_CONTRA`, `ABSTENCION`).
   **El voto es único por participante y acuerdo** (`R-GRP-08`) y no se puede
   cambiar una vez emitido.
4. El peso del voto es el de sus cupos: quien tiene dos manos pesa doble, quien
   tiene media pesa la mitad. La ponderación se guarda en el voto, no se recalcula.
5. Al alcanzarse el quórum o vencer el plazo, **en la misma transacción**:
   - se computa el resultado sobre los votos emitidos;
   - el acuerdo pasa a `APROBADO` o `RECHAZADO` con `fecha_resolucion`;
   - si fue aprobado, se ejecuta el efecto asociado a su tipo;
   - se emite `evento_dominio` `acuerdo.resuelto`.
6. Se notifica el resultado con el detalle de la votación, visible para el grupo.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | El participante que sale en un reemplazo vota | Su voto pondera por sus cupos como el de cualquiera (ya no hay tipos con parte interesada) |
| 5a | Vence el plazo sin quórum | `RECHAZADO_POR_QUORUM`. El acto no se ejecuta y se puede volver a proponer una sola vez |
| 5b | El efecto falla al ejecutarse | La transacción revierte: el acuerdo no queda aprobado sin su efecto |
| 1b | Quien la propuso se arrepiente | La cancela solo si todavía nadie votó. Quien administra el grupo no puede cancelar una ajena |
| 1c | Soporte o Riesgos detectan un abuso | La detienen con un motivo aunque tenga votos: queda `CANCELADO`, no se aplica nada y no se reabre. Se guarda el motivo, quién y cuándo (`R-GRP-25`) y se avisa a todo el grupo, sin el motivo ni nombres |
| 1a | Ya hay un acuerdo abierto del mismo tipo sobre el mismo objeto | Rechazo: no se vota dos veces lo mismo en paralelo |

## Postcondiciones

- Toda decisión colectiva tiene proponente, votos individuales y resultado.
- Ningún efecto colectivo se ejecutó sin acuerdo aprobado.

## Contrato · `openapi/grupos.yaml`

```ts
export const EntradaCU63 = z.object({
  claveIdempotencia: z.string().uuid(),
  grupoId:  z.string().uuid(),
  tipo:     z.enum(['TRASPASO_CUPO','DISOLUCION']),
  referenciaAfectadaId: z.string().uuid().optional(),
  descripcion: z.string().min(20).max(1000),
  diasVotacion: z.number().int().min(1).max(15).default(5),
}).strict()

export const EntradaVotoCU63 = z.object({
  acuerdoId: z.string().uuid(),
  voto:      z.enum(['A_FAVOR', 'EN_CONTRA', 'ABSTENCION']),
}).strict()

export const SalidaCU63 = z.object({
  acuerdoId: z.string().uuid(),
  estado:    z.enum(['EN_VOTACION','APROBADO','RECHAZADO','RECHAZADO_POR_QUORUM']),
  pesoAFavor: z.string(), pesoEnContra: z.string(),
  quorumRequerido: z.string(), fechaLimite: z.string().datetime(),
}).strict()

export const ErroresCU63 = {
  PROPONENTE_NO_HABILITADO: 'AP-CU63-01',
  ACUERDO_DUPLICADO:        'AP-CU63-02',
  VOTO_YA_EMITIDO:          'AP-CU63-03',
  VOTACION_CERRADA:         'AP-CU63-04',
  PARTE_INTERESADA:         'AP-CU63-05',
  TRASPASO_SIN_ENTRANTE:    'AP-CU63-06',
  DISOLUCION_NO_DISPONIBLE: 'AP-CU63-07',  // interruptor apagado: no se propone ni se vota
  VOTACION_YA_TERMINADA:    'AP-CU63-08',  // no se puede cancelar
  TRASPASO_NO_DISPONIBLE:   'AP-CU63-09',  // interruptor apagado: no se propone ni se vota
  VOTACION_CON_VOTOS:       'AP-CU63-10',  // con un voto ya no se cancela
  VOTACION_NO_SE_PUEDE_FRENAR: 'AP-CU63-11',  // ya había terminado
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PROPONENTE_NO_HABILITADO` | No es participante activo del grupo o el reglamento reserva ese tipo al organizador |
| `ACUERDO_DUPLICADO` | Ya hay un acuerdo abierto del mismo tipo y objeto en el grupo |
| `VOTO_YA_EMITIDO` | El participante ya votó; el voto no se cambia |
| `VOTACION_CERRADA` | Se votó fuera de plazo o sobre un acuerdo ya resuelto |
| `PARTE_INTERESADA` | El votante es el afectado directo: su voto se registra como `ABSTENCION_FORZADA` y no pondera |
| `TRASPASO_SIN_ENTRANTE` | Un `TRASPASO_CUPO` sin el cupo, sin la persona que entra, o con alguien que no participa del grupo |
| `DISOLUCION_NO_DISPONIBLE` | El interruptor `REEMPLAZO_Y_DISOLUCION_HABILITADO` está apagado (así viene): la disolución no se propone ni se vota |
| `VOTACION_YA_TERMINADA` | Se quiso cancelar una votación que ya no está abierta |
| `TRASPASO_NO_DISPONIBLE` | El interruptor `TRASPASO_DE_CUPO_HABILITADO` está apagado (así viene): el traspaso no se propone ni se vota |
| `VOTACION_CON_VOTOS` | Quien la propuso la quiso cancelar cuando ya había un voto: sigue hasta terminar o vencer |
| `VOTACION_NO_SE_PUEDE_FRENAR` | Soporte o Riesgos la quisieron detener cuando ya había terminado |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `computarVotacion(votos, quorum)` | Suma ponderada y veredicto; puro y con pruebas de propiedad |
| Átomo | `esParteInteresada(acuerdo, participante)` | Regla de abstención forzada |
| Molécula | `AcuerdoRepositorio` · `VotoRepositorio` | Persistencia |
| Molécula | `EjecutorDeAcuerdo` | Despacha al efecto según `tipo` |
| Organismo | `CU63ResolverAcuerdo` | Transacción: computa, resuelve y ejecuta |
| Organismo | `FrenarVotacion` | Transacción: cierra, guarda la constancia y avisa |
| Página | `POST /acuerdos` · `POST /acuerdos/:id/votos` · `GET /acuerdos/votaciones` · `POST /acuerdos/:id/freno` | |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `acuerdo.propuesto` | Notificación al grupo con plazo | `PARTICIPANTE` |
| `acuerdo.voto_emitido` | Actualización del tablero del grupo | `PARTICIPANTE` |
| `acuerdo.resuelto` | Ejecución del efecto + notificación con el detalle | — |
| `grupos.votacion_frenada` | Aviso a cada integrante, sin el motivo | `VOTACION_FRENAR` |
| — | Trabajo programado que cierra la votación al vencer el plazo | — |

## Interfaz

- **App:** *Grupo → Decisiones*: tarjeta por acuerdo con la propuesta, el plazo, el
  avance del quórum y los botones de voto. El resultado muestra quién votó qué. A quien
  la pidió le dice, antes de confirmar su voto, que con un voto ya no se cancela.
- **Backoffice:** auditoría de acuerdos por grupo, con el efecto ejecutado. *Soporte →
  Votaciones*: buscar por el nombre o el código del grupo y detener una con su motivo.

## Restricciones aplicables

`R-GRP-08` · `R-GRP-09` · `R-AUD-01` · `R-AUD-04`

## Evidencia que deja

[[acuerdo]] · [[voto_participante]] · 
`evento_dominio` · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un acuerdo con quórum de 66% y seis cupos de peso 1
Cuando cuatro votan A_FAVOR
Entonces el acuerdo queda APROBADO y su efecto se ejecuta

Dado un reemplazo por invitación
Cuando el participante que sale vota
Entonces su voto pondera por sus cupos

Dado un participante que ya votó
Cuando intenta votar otra vez
Entonces se rechaza con VOTO_YA_EMITIDO

Dado un acuerdo cuyo plazo venció sin quórum
Cuando corre el trabajo de cierre
Entonces queda RECHAZADO_POR_QUORUM y no se ejecuta ningún efecto

Dado un acuerdo con votos pendientes que aun pueden alcanzar el quorum
Cuando entra el primer voto
Entonces la votacion NO se cierra

Dado un acuerdo en el que ni con todo el peso que falta a favor se alcanza el quorum
Cuando entra un voto
Entonces se cierra RECHAZADO

Dada una votación abierta que ya tiene votos
Cuando Soporte o Riesgos la frenan con un motivo
Entonces queda CANCELADO, sin aplicar nada, con el motivo, quién y cuándo

Dada una votación frenada
Cuando se avisa al grupo
Entonces cada integrante recibe un solo aviso, sin el motivo ni nombres

Dada una votación frenada
Cuando el evento sale hacia notificaciones
Entonces lleva exactamente los campos del pacto

Dadas dos propuestas sobre la misma persona a la vez
Cuando ninguna ve a la otra
Entonces queda una votación y la otra recibe AP-CU63-02

Dada una votación abierta sobre una persona
Cuando se propone otra
Entonces se puede sobre otra persona, y sobre la misma recién cuando la anterior termina

Dada una votación de un grupo
Cuando Soporte la busca por nombre, código o identificador
Entonces la encuentra, y ya frenada solo si pide todas
```

## Ver también

[[CU-60 Sortear los turnos]] · [[CU-62 Permutar turnos entre participantes]] · [[CU-64 Traspasar un cupo]] · [[CU-67 Disolver el grupo anticipadamente]]
