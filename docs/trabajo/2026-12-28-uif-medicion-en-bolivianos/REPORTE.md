> **AVANCE: 15 / 15 — 100 %.** La medición en bolivianos quedó con los hallazgos de la revisión atendidos; los cinco bloques de ERP se cerraron el 2026-12-30 (`evidencia/h2-bloques-erp.txt`).

# Reporte — medición UIF de operaciones en bolivianos

- Fecha: 2026-12-29 · [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-erp-20261227`
- Peldaño: `TESTED` en local y sin Docker. Sin CI, sin servidor y sin revisión independiente.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Con solo la fila de la carga diaria, una operación en bolivianos se mide | `:servicios:cumplimiento:integrationTest` | 569 pruebas; las 3 que fallan necesitan Kafka |
| H1.S1.M2 | Cotización manual pedida y autorizada por dos personas | `:servicios:tarifas:{test,integrationTest,webTest,testBarrido,contractTest}` | 0 fallas |
| H1.S1.M3 | Una cotización manual se frena, se corrige y se vuelve a medir (R-UIF-23) | las dos de arriba | ver arriba |
| H1.S1.M4 | Pantalla «Cotización del dólar» y motivo corto rechazado. La consulta previa traída **no** estaba probada en bolivianos y contaba mal (multiplicaba en vez de dividir): se corrigió en H1.S2.M1 | `yarn lint` y `yarn test:front` en `apps/backoffice` | en verde para la pantalla |
| H1.S1.M5 | Regresión y verificadores | `cumplimiento` `test`, `webTest`, `testBarrido`, `spotlessCheck`, `*DiligenciaElevadaPactoContratoTest`; `verificar_*.py` | en verde |
| H1.S2.M1 | La consulta previa elige y aplica la cotización como el motor (fuente, vigencia, reemplazada, división, empate al par); en bolivianos anuncia lo que el motor crea, con borde y sin cotización | `*PrimeraCorridaRepositorioTest` | 0 fallas |
| H1.S2.M2 | Reproducido: una fila vieja en bolivianos no se podía cotejar (`violates check constraint ck_opevaluif_con_cotizacion`). Ahora la cotización se exige al insertar o al pasar a medida, con un disparador | `*CotizacionTardiaRepositorioTest`, `*CU41RechazosDeCotizacionTest`, humo del esquema | 0 fallas |
| H1.S2.M3 | Un día más viejo que la vigencia se carga a mano, con dos personas, si tiene operaciones esperando; al medirlas se vuelven a medir las ventanas posteriores | `*CotizacionDeDiaViejoRepositorioTest`, `*CotizacionTardiaRepositorioTest`, `*DiasSinCotizacionPorHttpTest` | 0 fallas |
| H1.S2.M4 | #1217 cuenta y lista los registros nacidos después del reporte de su mes (R-UIF-24) | lectura de su carpeta (`fd136237f`): catálogo, `CU43RemitirReportes`, contrato | comprobado por lectura, sin ejecutar |
| H1.S2.M5 | Un solo valor de vigencia, «provisorio» en pantalla y las correcciones de más de 30 días ya no se pierden | `tarifas` y `cumplimiento`, `yarn typecheck`, `lint`, `test:front` | 0 fallas |

Retoques tras la aprobación: `tarifas` le pregunta a `cumplimiento` antes de abrir la transacción; lo revisado no se vuelve a leer;
una medida en dólares no pasa a bolivianos sin cotización; el pacto se prueba también del lado de `cumplimiento`. Corrida dirigida de
ambos servicios (cotización, barrido, pacto, formato) y verificadores: 0 fallas; no se repitieron las suites completas.

Corridas de esta vuelta: `cumplimiento` `test` 76, `webTest` 167 e `integrationTest` completo 574 con 3 fallas de Kafka y 1 de una
prueba nueva mal armada; arreglada, se repitió lo de cotización, UIF y CU-41/42 (65, 0 fallas). `tarifas` `test` 96,
`integrationTest` 356, `webTest` 126, `contractTest` 1: 0 fallas. `verificar_*.py` y humo del esquema: sin fallas.

Además: unida la séptima (`ed537ea0e`), `cumplimiento` 5.1.0 y `tarifas` 8.1.0.

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1 a M5 | HECHO el 2026-12-30 | Libros, cruce, flujo, rendiciones y contratos (#1249 a #1256) |

## Evidencia
Salidas de Gradle y del backoffice de las corridas de arriba, en la máquina; no se versionan.

## No cubierto
- Las 3 pruebas de `OperacionesPorKafkaRepositorioTest` (Docker apagado, necesitan Kafka).
- `tarifas` preguntándole a `cumplimiento` de verdad: cada lado se probó por separado, contra un doble.
- El `integrationTest` completo de `cumplimiento` no se repitió entero después del último arreglo, que fue de pruebas y de `tarifas`.
- Capturas y visuales de la pantalla nueva: no se sacaron ni se miraron en esta sesión.
- La pantalla contra el servidor real y la descarga real del Banco Central.
- La regresión de los demás servicios que trae la séptima.

## Desvíos del plan
- El orden de los commits traídos fue `c83281fa9`, `fa39aa18b`, `6d312fdf8`, `19cf8138e`, `b92081eee`, que es su orden real.
- Esos cinco commits traídos no llevan `[skip ci]` en su mensaje; los de unión y arreglo sí.
- Una prueba usaba `Random` con semilla y el control de seguridad la rechaza: ahora usa `SplittableRandom`, como otra prueba del repo.

## Riesgos residuales
- La vigencia de la cotización y el desvío que obliga a explicar son provisorios hasta que los fije Cumplimiento.
- La base cambia. Orden: base, `cumplimiento`, `tarifas`, backoffice.
- **#1222 y #1217 van en el mismo despliegue:** un formulario creado después de generar el reporte del mes no se remite, y es
  #1217 el que lo cuenta y lo lista. La regla de remisión no se tocó.
- `tarifas` ahora llama a `cumplimiento` (`URL_CUMPLIMIENTO`, con valor por omisión) solo para días más viejos que la vigencia; si
  no contesta, ese día no se carga.
- `cumplimiento` lee la vigencia de `TIPO_CAMBIO_ANTIGUEDAD_MAXIMA_DIAS`, la misma de `tarifas`. La consulta previa la lleva
  escrita: si se cambia la variable, hay que cambiarla también ahí.
- El trabajo que vuelve a medir mira toda la historia una vez al arrancar y después solo lo cargado desde su última pasada completa
  (marca en memoria, por instancia). La cuenta de pendientes de la pantalla de control sigue mirando todo cuando alguien la consulta.
- La unión con las otras ramas de la octava cambiará conteos (tablas, restricciones, tablas selladas del humo): hay que recalcularlos.

## Decisiones y ambigüedades
- **La revisión de UIF:** se entendió como las correcciones de la condición 102 que faltaba traer. El detalle de la revisión está en la
  página privada, que no se pudo leer: hay que confirmar contra ella que no quede un hallazgo sin atender.
- **Cumplimiento:** cotización que corresponde, vigencia y desvío.
- **Cumplimiento, para decidir:** un formulario que deja de alcanzar al corregirse la cotización entra igual al reporte con el
  importe viejo, y si el reporte ya se envió no hay rectificación.
- **Numeración:** la regla `R-TAR-28` de esta rama no está en la tabla de números repartidos; confirmar que ninguna otra la usa.
