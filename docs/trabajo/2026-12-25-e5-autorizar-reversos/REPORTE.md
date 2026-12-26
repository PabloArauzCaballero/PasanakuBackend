# Reporte — Autorizar y rechazar reversos, devoluciones de comisión y reembolsos

> **AVANCE: 9 / 10 — 90 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h16`
- Peldaño de evidencia alcanzado: servidor y pantalla `TESTED`. La pantalla se probó contra un backend simulado, declarado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Tres listas de lo que espera la segunda firma, con el motivo por el que quien mira no puede firmar | suites de los tres servicios | PASS |
| H1.S1.M4 | Un reembolso pedido se rechaza o se retira, con motivo, rastro y sin vuelta atrás | `CU19RechazoTest`, `ReembolsosPorAutorizarWebTest` | PASS |
| H1.S1.M5 | Lo mismo para una devolución de comisión | `CU33RechazoTest`, `DevolucionesPorAutorizarWebTest` | PASS |
| H1.S2.M1–M2 | Pantalla `/operacion/por-autorizar`: ver, autorizar, rechazar y retirar las tres clases | `ng test`, `playwright test` | PASS |
| H1.S2.M5 | Un reverso muestra lo ya devuelto y lo que queda; si ya volvió, no se ofrece autorizar | `CU14UnaSolaDevolucionTest` | PASS |
| H1.S2.M4 | Tres anchos y dos temas, capturas miradas | `por-autorizar.e2e.ts` | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M3 | DESCARTADO acá | Pedir un reverso necesita una lista de transacciones o el libro de asientos, que el backoffice no tiene: rama aparte |

## Evidencia
```text
aportes            740 pruebas, 0 fallas
tarifas            440 pruebas, 0 fallas
grupos             881 pruebas, 0 fallas
entregas           515 pruebas, 0 fallas
nucleo-financiero 1495 pruebas, 0 fallas
backoffice unitarias  327 archivos, 2055 pruebas, 0 fallas
backoffice E2E        678 passed (25.1m), antes de los ajustes de R3; después, e2e/operacion: 18 passed
regenerar.sh, segunda corrida: Todo al dia: no cambio ningun archivo generado.
Base evolucionada desde test, dos veces, contra una nueva: 0 diferencias.
Desde dev: 1 permiso (DELETE en reaccion_chat), que dev sumó después de la base de esta rama.
```
- **Dinero (regla 91.6).** Rechazar no genera asiento ni aviso contable: la prueba comprueba que no sale el evento de ejecución
  del reembolso. Repetir el mismo rechazo no agrega fila. Rechazar y autorizar a la vez, diez veces: gana uno solo. El tope
  vuelve entero: después del rechazo se puede pedir otro por todo el pago. No hay cálculo ni redondeo nuevos.
- **Seguridad (regla 90.6).** Amenaza: que alguien rechace lo ajeno sin ser del cargo, o sepa si existe. Control: sin el permiso
  solo se retira lo propio y lo ajeno se contesta como inexistente. Pruebas negativas: sin sesión 401, sin permiso 403, motivo
  corto o campo de más 400.
- Artifact de capturas: ninguno publicado todavía; las genera `por-autorizar.e2e.ts` y las sube la corrida de CI del PR.

## No cubierto
- La pantalla contra los tres servicios reales a la vez.
- Lector de pantalla: se probó teclado, foco y axe.

## Desvíos del plan
- `CU14ReversaNoAplicadaTest` escribía el rechazo a mano porque no existía el caso de uso. Ahora usa el real.
- La condición 160 sumó M4 y M5 a mitad de camino.
- El primer cierre de la 160 usaba números que E11 ya tenía (`R-BIL-52` y `AP-CU19-07`) y pedía motivo también al cierre automático
  de sus ramas, que no tiene persona. Pasó a `R-BIL-56` y `AP-CU19-08`, y el motivo se le exige solo a una persona. El 07 queda
  documentado con el texto de E11: esta rama no lo emite.
- Rechazar toma el mismo candado que autorizar y reversar. `CU19RechazoConReversaTest` lo corre diez veces en paralelo.
- Hallazgos de R3 corregidos: al resolver lo último de una página se trae la siguiente; si el rechazo no sale, el diálogo queda
  abierto con lo escrito; cada lista se puede actualizar; el foco pasa al resultado cuando la tarjeta se va.
- Unión con la base `e49283b03`, que trae la reversa y el cierre de E11: `CU19RechazoConReversaTest` corre rechazar y reversar a la
  vez, diez veces, y comprueba que el reembolso pedido sale de la lista cuando se reversa la cuota.
- «Es ajeno al negocio» exige la respuesta propia de `publicidad`. Un 404 de otro origen es «no se sabe» y se rechaza la firma.
- `LoQueSePuedeReversar` salió de `CU14ReversarTransaccion`, que pasaba de 300 líneas con las dos partes juntas.

## Riesgos residuales
- A quien pidió el reembolso no le llega aviso cuando otra persona se lo rechaza: solo lo ve si mira.
- Al rechazar una devolución que venía de un reclamo, quien lo atiende no se entera solo. El diálogo lo dice. El aviso y el dato de
  origen del reembolso van en rama aparte porque cruzan servicios.
- Si alguna base tuviera un reembolso o una devolución rechazados a mano y sin motivo, la restricción nueva frenaría la
  actualización. Ningún código los escribía.

## Decisiones y ambigüedades
- La reversa a mano de una cuota pagada con QR queda apagada (`AP-CU14-13`, `REVERSO_DE_CUOTA_CON_QR_HABILITADO=false`). Decisión
  provisoria de la orquestadora: falta registrar que la persona vuelve a deber y el usuario decide a dónde vuelve la plata.
- Separar el aviso al caso de origen y el pedido de reverso en otras ramas lo decidió E5. A confirmar con la orquestadora.
