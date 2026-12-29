> **AVANCE: 5 / 10 — 50 %.** La medición en bolivianos quedó traída con sus correcciones; los cinco bloques de ERP no se empezaron.

# Reporte — medición UIF de operaciones en bolivianos

- Fecha: 2026-12-29 · [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-erp-20261227`
- Peldaño: `TESTED` en local y sin Docker. Sin CI, sin servidor y sin revisión independiente.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Con solo la fila de la carga diaria, una operación en bolivianos se mide | `:servicios:cumplimiento:integrationTest` | 569 pruebas; las 3 que fallan necesitan Kafka |
| H1.S1.M2 | Cotización manual pedida y autorizada por dos personas | `:servicios:tarifas:{test,integrationTest,webTest,testBarrido,contractTest}` | 0 fallas |
| H1.S1.M3 | Una cotización manual se frena, se corrige y se vuelve a medir (R-UIF-23) | las dos de arriba | ver arriba |
| H1.S1.M4 | Pantalla «Cotización del dólar», motivo corto rechazado y consulta previa de la primera corrida | `yarn lint` y `yarn test:front` en `apps/backoffice`; `*PrimeraCorridaRepositorioTest` | en verde |
| H1.S1.M5 | Regresión y verificadores | `cumplimiento` `test`, `webTest`, `testBarrido`, `spotlessCheck`, `*DiligenciaElevadaPactoContratoTest`; `verificar_*.py` | en verde |

Además: unida la séptima (`ed537ea0e`), `cumplimiento` 5.1.0 y `tarifas` 8.1.0.

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1 a M5 | BLOQUEADO (DECISION_REQUIRED) | La lista de los cinco bloques de ERP; está en la página privada de traspaso |

## Evidencia
Salidas de Gradle y del backoffice de las corridas de arriba, en la máquina; no se versionan.

## No cubierto
- Las 3 pruebas de `OperacionesPorKafkaRepositorioTest` (Docker apagado, necesitan Kafka).
- El humo del esquema corrió antes de la última unión de la séptima; no se repitió después.
- Capturas y visuales de la pantalla nueva: no se sacaron ni se miraron en esta sesión.
- La pantalla contra el servidor real y la descarga real del Banco Central.
- La regresión de los demás servicios que trae la séptima.

## Desvíos del plan
- El orden de los commits traídos fue `c83281fa9`, `fa39aa18b`, `6d312fdf8`, `19cf8138e`, `b92081eee`, que es su orden real.
- Esos cinco commits traídos no llevan `[skip ci]` en su mensaje; los de unión y arreglo sí.
- Una prueba usaba `Random` con semilla y el control de seguridad la rechaza: ahora usa `SplittableRandom`, como otra prueba del repo.

## Riesgos residuales
- La vigencia de la cotización y el desvío que obliga a explicar son provisorios hasta que los fije Cumplimiento.
- La base cambia. Orden: base, `tarifas`, `cumplimiento`, backoffice.
- La unión con las otras ramas de la octava cambiará conteos (tablas, restricciones, tablas selladas del humo): hay que recalcularlos.

## Decisiones y ambigüedades
- **La revisión de UIF:** se entendió como las correcciones de la condición 102 que faltaba traer. El detalle de la revisión está en la
  página privada, que no se pudo leer: hay que confirmar contra ella que no quede un hallazgo sin atender.
- **Cumplimiento:** cotización que corresponde, vigencia, desvío y qué hacer con un formulario que deja de alcanzar.
- **Numeración:** la regla `R-TAR-28` de esta rama no está en la tabla de números repartidos; confirmar que ninguna otra la usa.
