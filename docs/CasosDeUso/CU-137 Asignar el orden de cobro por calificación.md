---
tags:
  - caso-uso
  - modulo/02-grupos-cupos-turnos-y-gobernanza
codigo: CU-137
criticidad: alta
actores: [Organizador, Participantes, Sistema]
normas: [Transparencia con el consumidor, RF-19]
---

# CU-137 — Asignar el orden de cobro por calificación

> **Objetivo.** Que el orden de cobro lo decida el historial de pago de cada integrante y no el azar ni una
> persona: **mejor calificación cobra primero**, quien no tiene historial va al final, y el orden queda **congelado**
> con la calificación que lo decidió. Reemplaza a [[CU-60 Sortear los turnos]] (retirado) según
> [[ADR-059 Orden de cobro por calificación|ADR-059]] (decisión del usuario 2026-12-01/02).

## Actores y disparador

- **Actor principal:** el sistema, dentro del inicio del grupo.
- **Actor que dispara:** el organizador, al iniciar el grupo (`POST /grupos/{grupoId}/inicio`,
  [[CU-69 Invitar a un contacto y registrar sus referencias|CU-69]]). Es el único paso a `CONFORMADO`: la última firma
  ya no conforma el grupo.
- **Servicio consultado:** `transparencia`, dueño del puntaje ([[CU-71 Recalcular el puntaje de reputación]]).

## Precondiciones

1. El [[grupo]] está `ABIERTO_A_INSCRIPCION`, alcanza el mínimo para iniciar y no tiene cupos `RESERVADO`
   (precondiciones del inicio, CU-69).
2. El grupo no tiene [[turno]] (ningún grupo sin iniciar los tiene).
3. `transparencia` contesta por su contrato la calificación de **cada** titular de un cupo `OCUPADO`.

## Flujo principal

1. **Antes de abrir la transacción del inicio**, y solo si quien pide organiza el grupo, `grupos` lee los titulares de los cupos `OCUPADO` y le pide a
   `transparencia` su calificación (`GET /reputacion/calificaciones/de-personas`, identidad de servicio
   `SERVICIO_GRUPOS`, 1 s de conexión / 3 s de lectura, circuit breaker). En un reintento con la misma clave o en un
   grupo que no se puede iniciar no se pregunta nada.
2. En la transacción del inicio, con la fila del grupo tomada, el grupo se achica, se publica el reglamento, se arma
   el calendario, se abre el período 1 y se emite `grupos.grupo_iniciado` (CU-69).
3. Se ordena el plantel (`OrdenPorCalificacion`):
   - con historial antes que sin historial;
   - entre quienes tienen historial, **mayor puntaje primero**;
   - empate entre quienes tienen historial: **fecha de ingreso al grupo**, la más antigua primero; después, el número
     de cupo (P-17 abierta; ambigüedad A8);
   - entre quienes **no tienen historial**: la posición en un **sorteo verificable** (decisión P-19 de Pablo,
     2026-12-02), no la fecha de ingreso ni el número de cupo. Es el mismo protocolo de CU-60/CU-61
     (`SorteoVerificable`: semilla de azar criptográfico, compromiso SHA-256 atado al snapshot del plantel,
     calendario y reglas, y Fisher-Yates). Se baraja el plantel completo y queda publicado como sorteo `REVELADO` en
     [[sorteo_turnos]] + [[snapshot_sorteo]]: con la semilla, las entropías y el snapshot cualquiera recomputa la
     permutación (CU-61). El paquete no dice quién no tiene historial.
   - El organizador **no tiene posición especial** (RN-18): sin historial, va donde lo pone el sorteo.
4. Se crea un [[turno]] por período, en ese orden, con `criterio_asignacion = 'REPUTACION'`, `estado = 'PROGRAMADO'`
   y el monto estimado (aporte × cupos).
5. Por cada cupo se guarda la **foto** de la calificación usada en [[calificacion_turno]] (append-only, `R-GRP-21`,
   con política de fila: la leen su titular y la auditoría): puntaje o sin historial, versión del modelo, fecha de cálculo,
   factores y fecha de ingreso.
6. Se emite `grupos.turnos_asignados` por outbox (sin puntajes), que consume `entregas`.
7. Cada integrante ve en el detalle del grupo el **orden de todos** (`integrantes[].turno`), el **criterio**
   (`ordenDeCobro.criterio = CALIFICACION`) y **solo su** calificación (`ordenDeCobro.miCalificacion`).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | `transparencia` no contesta (caída, circuito abierto, 403, 5xx, cuerpo ilegible, demora) | `AP-CU137-01`. Nada cambia: el grupo sigue `ABIERTO_A_INSCRIPCION`, sin calendario ni turnos ni eventos. El organizador reintenta con la misma clave |
| 1b | La respuesta no trae a un titular, o trae a alguien que no se pidió | Se trata como 1a: nunca se ordena con un hueco ni se supone «sin historial» porque la red falló |
| 3a | Entró alguien entre la consulta y la transacción | `AP-CU137-02`, sin cambios; reintentar |
| 4a | Reintento del inicio con la misma clave | Devuelve el resultado original; no reordena ni vuelve a preguntar |
| — | Grupo sorteado antes del 2026-12-02 | Conserva sus turnos `SORTEO`; el detalle dice `criterio = SORTEO` |
| 3b | Un integrante con historial y puntaje 0.00 frente a otro sin historial | Cobra antes el de 0.00: es el literal de «sin historial al final» (intencional, a confirmar con Pablo; REV-11 R11-09) |
| — | Alguien pide permutar o subastar | 410 (`AP-CU62-06`, `AP-CU64-07`): el orden es inamovible |

## Postcondiciones

- Cada cupo tiene exactamente un turno y cada turno un orden único (`R-GRP-06`), con su foto (`R-GRP-21`).
- El orden se puede explicar a cada integrante con su propia foto, aunque su puntaje cambie después.

## Contrato · `openapi/grupos.yaml`

```ts
// No tiene ruta propia: corre dentro de POST /grupos/{grupoId}/inicio (iniciarGrupo, CU-69).
export const OrdenDeCobro = z.object({
  criterio:       z.enum(['CALIFICACION', 'SORTEO']),
  asignadoEn:     z.string().datetime().nullable(),
  miCalificacion: z.object({
    turno:          z.number().int().min(1),
    tieneHistorial: z.boolean(),
    puntaje:        z.string().regex(/^\d+\.\d{2}$/).nullable(),   // nulo sin historial
    modeloVersion:  z.string().max(20).nullable(),
    calculadoEn:    z.string().datetime().nullable(),
    factores:       z.array(z.object({ codigo: z.string(), contribucion: z.string() })),
  }).strict().optional(),
}).strict()

export const ErroresCU137 = {
  CALIFICACIONES_SIN_RESPUESTA:     'AP-CU137-01',   // transparencia no contesto; nada cambio
  PLANTEL_CAMBIO_DURANTE_EL_INICIO: 'AP-CU137-02',   // entro alguien sin calificacion; reintentar
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CALIFICACIONES_SIN_RESPUESTA` | `AP-CU137-01` · `transparencia` no contestó entera. El inicio no ocurre y el grupo queda exactamente como estaba |
| `PLANTEL_CAMBIO_DURANTE_EL_INICIO` | `AP-CU137-02` · Un titular del grupo no tiene calificación en la respuesta: el plantel cambió entre la consulta y la transacción |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `OrdenPorCalificacion.ordenar(plantel, calificaciones)` | El orden, puro y determinista; rechaza huecos |
| Molécula | `CalificacionesPorHttp` (puerto `CalificacionesParaOrden`) | Pregunta a `transparencia` con tiempo máximo, circuito y token de servicio; vacío ante la duda |
| Organismo | `CU137AsignarOrdenPorCalificacion` | Turnos, foto y evento dentro de la transacción del inicio |
| Página | `POST /grupos/{grupoId}/inicio` (`CU69IniciarGrupo`) | Consulta fuera de la transacción y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `grupos.turnos_asignados` (sin puntajes) | `entregas` sabe a quién le toca cada pozo | `GRUPO_ADMINISTRAR` (iniciar) · `SERVICIO_GRUPOS` (consulta a transparencia) |

## Interfaz

- **App:** detalle del grupo → el orden de cobro con la leyenda «ordenado por calificación» y una tarjeta «Mi
  calificación» con el puntaje congelado y sus factores (o «todavía sin historial: vas al final»). Sin pantalla de
  sorteo.
- **Portal:** detalle del grupo → criterio del orden; nunca el puntaje de nadie.

## Restricciones aplicables

`R-GRP-06` · `R-GRP-21`

## Evidencia que deja

[[turno]] · [[calificacion_turno]] (*append-only*) · `evento_dominio` (`grupos.turnos_asignados`) ·
[[historial_estado_grupo]]

## Criterios de aceptación

```gherkin
Dado un grupo listo para iniciar con puntajes distintos
Cuando el organizador lo inicia
Entonces el mejor puntaje cobra primero y cada turno queda con criterio REPUTACION

Dado dos integrantes con el mismo puntaje
Cuando se inicia el grupo
Entonces cobra antes quien ingreso primero al grupo

Dado integrantes sin historial
Cuando se inicia el grupo
Entonces van al final, entre ellos en el orden del sorteo verificable

Dado un grupo donde nadie tiene historial
Cuando el organizador lo inicia
Entonces el orden es el del sorteo revelado y cualquiera lo recomputa con lo publicado

Dado el sorteo de desempate publicado
Cuando se verifica con la semilla cambiada o sin semilla
Entonces el compromiso no cierra

Dado dos integrantes con historial y dos sin historial
Cuando se inicia el grupo
Entonces primero los de historial por puntaje y despues los otros en el orden del sorteo

Dado un solo integrante sin historial
Cuando se inicia el grupo
Entonces cobra al final

Dado que todos tienen historial con puntajes distintos
Cuando se inicia el grupo
Entonces el sorteo queda publicado pero el orden es el del puntaje

Dado un grupo iniciado con integrantes sin historial
Cuando se pide el paquete publico del sorteo
Entonces el verificador de CU-61 lo recomputa y el paquete no trae puntajes

Dado el organizador con el peor puntaje
Cuando inicia el grupo
Entonces cobra al final como cualquier integrante

Dado un grupo iniciado
Cuando se intenta modificar la foto de la calificacion
Entonces la base lo rechaza y la foto conserva el puntaje usado

Dado un grupo ya iniciado
Cuando se reintenta el inicio con la misma clave
Entonces no se reordena ni se vuelve a consultar la calificacion

Dado un grupo sorteado antes de la regla
Cuando se consulta su orden
Entonces conserva sus turnos de sorteo intactos

Dado transparencia sin responder
Cuando el organizador inicia el grupo
Entonces falla con AP-CU137-01 y el grupo queda sin cambios

Dado un integrante sin calificacion en la respuesta
Cuando se inicia el grupo
Entonces falla con AP-CU137-02 y el grupo queda sin cambios

Dado un grupo iniciado por calificacion
Cuando un integrante consulta el detalle
Entonces ve el orden de todos y solo su propia calificacion
```

## Ver también

[[ADR-059 Orden de cobro por calificación|ADR-059]] · [[CU-60 Sortear los turnos]] (retirado) ·
[[CU-61 Verificar públicamente el sorteo]] (verifica el desempate) · [[CU-69 Invitar a un contacto y registrar sus referencias]] ·
[[CU-71 Recalcular el puntaje de reputación]]
