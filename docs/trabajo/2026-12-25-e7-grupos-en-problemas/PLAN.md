# Plan — Grupos en problemas: reemplazo y disolución operables

- Fecha: 2026-12-25 · Rama: `claude/e7-kyp-proveedores-20261225`, en commits aparte · Predecesor: E7 KYP (espera a #977 y #993)
- Resultado observable: quien opera ve qué grupos están trabados por alguien que no paga y puede reemplazarlo o disolver, y
  la plata llega a cada integrante.
- Kill-test: después de «ejecutar», ¿el cupo cambió de titular? Después de «cerrar», ¿cada integrante tiene su plata?

## Diagnóstico (leído en el código sobre `690260de1`; no ejecutado)
La pantalla sola no destraba nada: el servidor no exige lo que pide el encargo ni produce el efecto.

| # | Qué pide CU-66 / CU-67 | Qué hace hoy | Dónde |
|---|---|---|---|
| G1 | Reemplazar solo con el incumplimiento firme (`AP-CU66-01`) | No mira el plazo ni la firmeza; ese código significa «no existe». `CU66Test` propone apenas declara | `CU66ReemplazarParticipante.proponer` |
| G2 | Acuerdo de expulsión con quórum (`AP-CU66-02`) | No lo pide ni lo guarda (`acuerdo_grupo_id` queda nulo). `grupos` retiró ese tipo de acuerdo: quedan traspaso de cupo y disolución | `GestionRepositorio.proponerReemplazo`, `TipoDeAcuerdo` |
| G3 | Al ejecutar, el cupo cambia de titular y el saliente queda expulsado | Solo pasa la fila a `EJECUTADO`; nadie escucha `garantia.reemplazo_ejecutado` | `CU66…ejecutar` |
| G4 | Dos personas y código de confirmación | La misma persona propone, aprueba y ejecuta; no se guarda quién aprobó | `aprobar`, `ejecutar` |
| G5 | Disolver con acuerdo aprobado o causal del reglamento (`AP-CU67-01`) | Alcanza con elegir una causal y escribir un motivo | `CU67DisolverGrupo.iniciar` |
| G6 | No disolver con una entrega en curso (`AP-CU67-02`) | No se comprueba | igual |
| G7 | Vista previa antes de confirmar | Calcular ya guarda. Repetir devuelve la lista vacía, y no hay consulta para volver a verla | igual |
| G8 | Una liquidación por integrante, guardada | `liquidacion_participante` existe y nadie la escribe | `DisolucionRepositorio` |
| G9 | Pagar a cada uno y dejar la cuenta en cero | Nadie paga. El cierre exige saldo cero, así que con plata en el grupo no cierra | `cerrar`, `tg_disolucion_cuadra` |
| G10 | El grupo deja de aceptar aportes | Nadie lo suspende | `grupos` no escucha la disolución |
| G11 | Alguien del backoffice puede hacerlo | `GRUPO_ADMINISTRAR` lo tiene solo `ORGANIZADOR` | semilla `10-roles-y-permisos` |

Mostrar «reemplazo ejecutado» o «disuelto» sobre esto sería informar algo que no pasó.

## Alcance propuesto (a confirmar por la orquestadora)
- IN de E7: H1 y H2. H3, solo si se me asigna `garantia`.
- OUT: mover el cupo (`grupos`), pagar la liquidación (`nucleo-financiero`), MODELO_A.

## H1 — Ver los grupos trabados
**CA:** Dado un grupo con un expediente por falta de pago, cuando quien opera abre «Grupos en problemas», entonces ve los días de atraso, a quién frena y en qué estado está el expediente. **DoD:** suites, recorrido real y capturas. **Estado:** TODO

### H1.S1 — Lectura y pantalla
**CA:** nadie sin permiso la lee. **DoD:** matriz negativa y capturas en tres anchos y dos temas. **Estado:** TODO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Consulta de grupos con expediente abierto | Paginada, sin datos personales de más | `garantia:integrationTest` → verde | TODO |
| H1.S1.M2 | Pantalla con enlace al descargo existente | Cargando, datos, vacío y error | specs y e2e → verde | TODO |

## H2 — Saber cuánto recibe cada uno antes de decidir
**CA:** Dado un grupo, cuando se pide la vista previa, entonces se ve lo que recibe o debe cada integrante y nada se guarda. **DoD:** suites y cuadre al centavo. **Estado:** TODO

### H2.S1 — Vista previa
**CA:** la suma coincide con la masa. **DoD:** prueba de cuadre. **Estado:** TODO
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Cálculo sin guardar | No queda ninguna fila | `garantia:integrationTest` → verde | TODO |
| H2.S1.M2 | Vista previa en pantalla | Total y detalle cuadran | spec y capturas → verde | TODO |

## H3 — Reemplazar y disolver de verdad
**CA:** el kill-test da que sí en los dos. **DoD:** recorrido contra servicios reales con cuadre desde el mayor, repetición y reversa. **Estado:** BLOQUEADO

### H3.S1 — Decisiones y reparto
**CA:** cada pieza tiene dueño y regla. **DoD:** respuesta escrita. **Estado:** BLOQUEADO (`DECISION_REQUIRED`: es una decisión de negocio y de reparto entre servicios)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | ¿El reemplazo necesita voto del grupo? CU-66 dice que sí; `grupos` retiró ese acuerdo | Regla escrita | respuesta → registrada | BLOQUEADO (`DECISION_REQUIRED`) |
| H3.S1.M2 | ¿Quién del backoffice propone y quién aprueba? | Dos roles nombrados | respuesta → registrada | BLOQUEADO (`DECISION_REQUIRED`) |
| H3.S1.M3 | Dueño de G1 a G10 en `garantia`, `grupos` y `nucleo-financiero` | Un responsable por servicio | respuesta → registrada | BLOQUEADO (`DECISION_REQUIRED`) |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| E6 cambia `garantia` (#1008, #1012, #1019) | Conflictos | Un solo dueño antes de tocar |
| Botones sobre un servidor que no exige firmeza | Expulsar a alguien con el plazo de descargo abierto | Sin botones hasta H3 |
