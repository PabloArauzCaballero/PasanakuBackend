---
tags:
  - arquitectura
  - adr
  - grupos
  - reputacion
  - producto
titulo: "ADR-059 — El orden de cobro se decide por la calificación, no por sorteo"
estado: aceptada
fecha: 2026-12-02
---

# ADR-059 — El orden de cobro se decide por la calificación, no por sorteo

> El orden en que cobran los integrantes de un grupo ya no se sortea: se calcula **al iniciar el grupo** con la
> **calificación interna** de cada uno (el puntaje de reputación de Pasanaku), **mejor puntaje primero**, y queda
> **congelado e inamovible**. Cada integrante ve el orden de todos y que el criterio fue la calificación, y **solo su
> propia** calificación con los factores que la explican.

> Reemplaza parcialmente a [[ADR-056 Tu garantía vuelve y la puntualidad vale plata|ADR-056]] («orden de turnos por
> nivel y sorteo dentro del nivel») y a [[ADR-054 Grupos sin organizador humano|ADR-054]] /
> [[ADR-055 Sin aprobaciones en el circuito|ADR-055]] en lo que dicen del «sorteo automático»: ya no hay sorteo.

> **Constancia de aceptación (veraz).** Decisión del usuario, dueño del producto, del 2026-12-01 (puntos 1 a 4) y
> del 2026-12-02 (puntos 5 a 8, respuesta «1a, 2a, 3a, 4a»), registrada en la rama `claude/nice-mayer-29szbv`,
> `docs/trabajo/2026-12-01-mvp-ciclo-central/INVENTARIO.md` §C3b (R-01, R-03). Este ADR **no agrega reglas de
> negocio**: lo que la decisión no resuelve queda como ambigüedad o `DECISION_REQUIRED` (§Consecuencias) para
> confirmar con Pablo. Trabajo que lo implementa: `docs/trabajo/2026-12-01-ejec11-orden-por-calificacion/`.

## Contexto

Hasta hoy el orden de cobro lo fijaba un sorteo verificable en dos actos (compromiso y revelación,
[[CU-60 Sortear los turnos]]) que cualquiera podía recomputar ([[CU-61 Verificar públicamente el sorteo]]). El sorteo
resolvía una sola desconfianza —«el organizador acomodó el orden»— pero dejaba otra sin resolver: **quien cobra
primero recibe un préstamo sin interés de los demás**, y el sorteo se lo podía dar a quien tiene peor historial de
pago. [[ADR-056 Tu garantía vuelve y la puntualidad vale plata|ADR-056]] ya había decidido que la puntualidad da
beneficios concretos, entre ellos turnos tempranos.

Además había tres caminos que movían el orden después de fijado: la permuta ([[CU-62 Permutar turnos entre participantes]]),
la subasta de cupo (retirada del lado de `entregas` en la tanda 7, `EntregasController`, AP-CU130-10) y el sorteo
mismo, que se podía repetir por acuerdo.

El puntaje vive en `transparencia` (`puntaje_reputacion` + `componente_score`, [[CU-71 Recalcular el puntaje de reputación]])
y **se reescribe** en cada recálculo (`ReputacionRepositorio.borrarPuntaje`). `grupos` no puede leer esa base
(regla 98.1.1) y hasta ahora solo recibía la **etapa** de otra persona, nunca su puntaje (decisión del dueño
2026-10-30, regla 90.2.8).

## Decisión

1. **Criterio.** El orden de cobro de un grupo es el de la calificación interna de cada ocupante: **mejor puntaje
   cobra primero**, menor puntaje al final. Quien **no tiene historial** va **al final**, sea cual sea el puntaje de
   los demás. **Entre quienes no tienen historial** (decisión P-19 de Pablo, 2026-12-02, vinculante; reemplaza a A1):
   la posición en un **sorteo verificable** hecho al iniciar, no la fecha de ingreso ni el número de cupo. No es un
   mecanismo nuevo: es el protocolo de CU-60/CU-61 (`SorteoVerificable`, átomo `DesempateSorteado`): semilla de azar
   criptográfico, compromiso SHA-256 atado al snapshot del plantel, calendario y reglas, y Fisher-Yates sobre el
   plantel **completo** (así el paquete no revela quién no tiene historial). Queda como sorteo `REVELADO` en
   [[sorteo_turnos]] + [[snapshot_sorteo]], verificable con el paquete y [[CU-61 Verificar públicamente el sorteo|CU-61]].
   Compromiso y revelado van en la misma transacción del inicio: protege contra cambiar el resultado después (el
   compromiso es inmutable), no contra la plataforma que genera la semilla; el organizador no la elige ni la ve antes.
   Empate **con historial** (mismo puntaje): fecha de ingreso al grupo, la más antigua primero; si también empata, el
   número de cupo (P-17 abierta; ambigüedad A8). Nunca queda un empate abierto. El organizador **no tiene posición
   especial** (RN-18). Átomo: `OrdenPorCalificacion`.
2. **Momento.** El orden se calcula y **congela al iniciar el grupo** ([[CU-69 Invitar a un contacto y registrar sus referencias|CU-69]]
   `POST /grupos/{id}/inicio`), en la **misma transacción** que lo achica, arma el calendario y abre la cuota 1: o el
   grupo queda iniciado con todos sus turnos, o no queda nada. Caso de uso nuevo:
   [[CU-137 Asignar el orden de cobro por calificación]]. `turno.criterio_asignacion = 'REPUTACION'` y
   `grupo.modalidad_turnos = 'POR_REPUTACION'` (ambos valores ya existían en el modelo).
3. **Único paso a CONFORMADO.** La última firma con todos los cupos ocupados **ya no conforma** el grupo: queda
   `ABIERTO_A_INSCRIPCION` con `puedoIniciar` y lo inicia quien organiza. Así todo grupo pasa por el mismo inicio
   (orden, calendario, cuota 1 y evento `grupos.grupo_iniciado`).
4. **Foto inmutable.** Por cada cupo se guarda la calificación usada en `grupos.calificacion_turno` (append-only,
   R-GRP-21): puntaje (o sin historial), versión del modelo, fecha de cálculo, factores y fecha de ingreso. El
   puntaje de `transparencia` se reescribe; la foto no. Es lo que permite explicarle a cada uno por qué le tocó su
   turno y defenderlo en una disputa.
5. **Contrato entre servicios.** `transparencia` expone `GET /reputacion/calificaciones/de-personas`
   ([CONTRATO · SOLO SERVICIO], `@Permiso("SERVICIO_GRUPOS")`, 1 a 60 personas). Es la única ruta que entrega el
   puntaje exacto de otra persona, y solo a la identidad de servicio de `grupos`.
6. **Resiliencia (regla 98.2).** `grupos` la consulta **antes** de abrir la transacción del inicio, con tiempo
   máximo (1 s de conexión, 3 s de lectura), circuit breaker propio y token de servicio; sin reintento automático
   (es una lectura por inicio). Degradación declarada: si no contesta, contesta a medias o con alguien de más, el
   inicio falla con `AP-CU137-01` (o `AP-CU137-02` si el plantel cambió en el medio) **y el grupo queda exactamente
   como estaba**; el organizador reintenta con la misma clave. El inicio nunca queda a medias.
7. **Privacidad.** Todos los integrantes ven el **orden** (`integrantes[].turno`) y el **criterio**
   (`ordenDeCobro.criterio = CALIFICACION`); cada uno ve **solo su** calificación (`ordenDeCobro.miCalificacion`:
   turno, puntaje, versión, fecha y factores), buscada por **su** participante. Ningún puntaje ajeno viaja en
   respuestas, eventos (`grupos.grupo_iniciado`, `grupos.turnos_asignados`) ni bitácoras.
8. **Inamovible.** Sin permutas ni subastas: `POST /turnos/permutas` → 410 `AP-CU62-06`; las tres rutas de subasta
   de cupo → 410 `AP-CU64-07`. Aplica a todos los grupos.
9. **Sorteo retirado.** `POST /grupos/{id}/sorteo` y `/sorteo/revelacion` → 410 `AP-CU60-13`. Los grupos **ya
   sorteados conservan su orden** y su verificación pública. Desde P-19, [[CU-61 Verificar públicamente el sorteo|CU-61]]
   y el paquete del sorteo **dejan de estar deprecados**: sirven a los sorteos históricos y al sorteo de desempate
   que deja cada inicio. Expandir y contraer (regla 98.1.3): las rutas siguen
   publicadas mientras la app y el portal las sueltan; `CU60Sortear`, `CU62Permutar`, `CU64TraspasoPorSubasta` y sus
   tablas quedan hasta la contracción.

## Motivo

- **Quien cobra primero recibe crédito de los demás.** Dárselo a quien mejor pagó es la regla que protege al grupo:
  si el primero en cobrar deja de pagar, el daño lo pagan todos los que todavía no cobraron.
- **El orden deja de depender de una persona** sin necesitar azar: sale de un historial que el usuario construyó y
  puede ver, con factores que lo explican. La foto congelada lo hace defendible.
- **Congelar al iniciar** evita que un recálculo de reputación durante el ciclo reordene un calendario de pagos que
  todos ya planificaron, y evita una ventana para «mejorar el puntaje» después de ver el orden.
- **Sin historial al final** es lo único coherente con «mejor puntaje primero» sin confundir «no se sabe» con
  «malo»: no se le asigna un puntaje que no tiene, simplemente no se le adelanta crédito.
- **La consulta fuera de la transacción** no retiene una conexión mientras se espera la red, y el fallo cerrado
  impide ordenar con huecos (nadie queda «sin historial» porque la red falló).

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| Seguir sorteando y usar la calificación solo como desempate | Contradice la decisión del usuario (el sorteo se elimina) |
| Calcular el orden en `transparencia` y devolver solo posiciones | `grupos` no podría guardar la foto que explica el orden ni mostrarle a cada uno su propio puntaje sin volver a preguntar; la foto debe vivir con el orden |
| Leer el puntaje en cada consulta del detalle | El puntaje se reescribe: el número mostrado dejaría de ser el que decidió el orden |
| Conformar también en la última firma y asignar el orden ahí | La firma es un acto del participante: haría depender firmar de `transparencia`; además ese camino no abría la cuota 1 ni emitía `grupo_iniciado` |
| Tratar a quien no tiene historial con el puntaje base del modelo | Mezcla «no se sabe» con un número; la decisión dice explícitamente «al final» |
| Reintentar la consulta automáticamente dentro del inicio | Alarga un pedido del usuario con esperas; el reintento con la misma clave es explícito y seguro |

## Consecuencias

- **Contrato `grupos.yaml` 2.0.0, INCOMPATIBLE** (reglas 96.4.1 y 98.1.3: seis operaciones vivas pasan a 410 y la
  última firma deja de conformar). Período de convivencia: las rutas siguen publicadas, deprecadas, y se quitan en la
  próxima versión mayor cuando la app y el portal confirmen que no las llaman; el despliegue se coordina con ellos
  (96.4.3). Lo agregado es compatible: `DetalleDelGrupo.ordenDeCobro` nuevo; `puedeSortear` deprecado y
  siempre `false`; `sorteo` deprecado (solo grupos sorteados); `EntradaGrupo.modalidadTurnos` deprecado, ya no
  obligatorio e ignorado; `SalidaFirmaDeReglamento.grupoConformado` deprecado y siempre `false`; 410 con código
  estable en sorteo, permuta y subasta. `transparencia.yaml` 1.1.0: ruta de servicio nueva y `verificarSorteo`
  deprecada (compatible: solo agrega).
- **Esquema**: tabla `grupos.calificacion_turno` (append-only, R-GRP-21) desde la fuente única
  (`docs/entidades/02_grupos_turnos.puml`, `docs/Restricciones.md`).
- **Intencional (REV-11 R11-09):** alguien con historial y puntaje 0.00 cobra antes que quien no tiene historial: es
  el literal de «sin historial al final» y queda a confirmar por Pablo sabiendo ese efecto.
- **La foto tiene política de fila** (FORCE): la lee su titular y la auditoría (sesión AUDITOR o rol de base `rol_auditor`, solo lectura, con registro R-SEG-02); backoffice y cumplimiento no. El detalle la lee con el contexto de la sesión; `asignadoEn` sale del historial del grupo, así todos los integrantes lo ven igual.
- **R-GRP-20 (cuota 1 antes del sorteo) deja de condicionar el orden**: el orden se fija al iniciar, antes de que se
  cobre la cuota 1 y antes de que todos acepten la versión del reglamento que publica el inicio. Que no se entregue
  un pozo sin plata sigue en `entregas`.
- **App y portal**: deben dejar de llamar al sorteo, la permuta y la subasta; mostrar el criterio y «mi
  calificación»; dejar de esperar que la última firma conforme el grupo (inventario en el REPORTE del trabajo).
- **Ambigüedades a confirmar con Pablo**: (A1) **resuelta por P-19**: entre quienes no tienen historial manda el
  sorteo verificable; (A8) el empate entre quienes SÍ tienen historial y el mismo puntaje sigue por fecha de ingreso; (A2) permuta y subasta retiradas también para los grupos sorteados antes; (A3, `DECISION_REQUIRED`) el
  traspaso ordinario de cupo (CU-64) sigue vigente y lleva el turno al entrante: ¿se limita?; (A6) la última firma ya
  no conforma; (A7, `DECISION_REQUIRED`) grupos que ya estaban `CONFORMADO` sin sorteo al 2026-12-02 no tienen camino
  para obtener orden.

- **Un solo modelo (decisiones de Pablo del 2026-12-02, EJEC11 H9).** En DEV no hay grupos viejos que conservar: se
  quitaron, sin período de convivencia, las seis rutas 410 (sorteo, permuta y subasta) y sus casos de uso
  (`CU60Sortear`, `CU62Permutar`, `CU64TraspasoPorSubasta`), los campos `puedeSortear`, `grupoConformado`,
  `modalidadTurnos` y `permitePermutaDeTurnos`, el criterio `SORTEO` del detalle y, en el esquema, `solicitud_permuta`,
  `turno.descuento_subasta`, `turno.permutado_con_turno_id`, el estado `PERMUTADO` y
  `configuracion_grupo.permite_permuta_turnos`. Los grupos de sorteo de DEV se descartaron por los seeds (orden por
  calificación), nunca con `DELETE` manual. Queda pendiente de los dueños de las otras fixturas estrechar
  `ck_grupo_modalidad_turnos` a `POR_REPUTACION`. Esto deja sin objeto A2 y A7 (P-17.1 y P-17.4).
- **P-17.2 (resuelve A3):** quien recibe un cupo por traspaso (CU-64) **hereda el turno** del cupo, sin condición de
  calificación; si el grupo ya inició, `grupos.turnos_asignados` republica ese turno con el titular nuevo y versión
  `1 + traspasos del cupo`, en la misma transacción, para que `entregas` pague al entrante.
- **P-17.3 (confirma A6):** la última firma no conforma el grupo; solo `/inicio` fija el orden por calificación y lo
  arranca.

## Cómo se verifica

- `CU137AsignarOrdenPorCalificacionTest` (Postgres real, `SET LOCAL ROLE svc_grupos`): mejor primero, empate por
  ingreso, sin historial al final, organizador sin posición especial, foto inmutable, reintento sin reordenar, grupo
  sorteado intacto, `transparencia` caída y respuesta con hueco sin cambios, detalle con solo mi calificación,
  eventos sin puntajes.
- `OrdenPorCalificacionTest` (átomo), `CalificacionesPorHttpTest` (cliente contra servidor HTTP real: correcto,
  límite, inválido), `CalificacionesParaOrdenRepositorioTest` y `CalificacionesParaOrdenWebTest` en `transparencia`
  (rol real y matriz negativa de la ruta de servicio).
- Pruebas web de los 410 (`TurnosControllerWebTest`, `GruposSubastaWebTest`, `GruposSorteoRetiradoWebTest`).
- `python3 scripts/verificar_boveda.py` y `python3 scripts/verificar_criterios.py` en verde.

## Referencias

[[CU-137 Asignar el orden de cobro por calificación]] · [[CU-60 Sortear los turnos]] ·
[[CU-61 Verificar públicamente el sorteo]] · [[CU-62 Permutar turnos entre participantes]] ·
[[CU-64 Traspasar un cupo]] · [[ADR-040 Fronteras de transparencia, reputación y riesgo|ADR-040]] ·
[[ADR-056 Tu garantía vuelve y la puntualidad vale plata|ADR-056]] · reglas 90.2.8, 91.5 (RN-18), 98.1, 98.2.
