# Plan — Mora, tope del recargo y grupo perfecto sobre la base actual

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend (`aportes`, `garantia`, `transparencia`) · Predecesor: `2026-12-26-tanda-tres`
- Base: `b192dbb85` · Rama: `claude/f1-g3-mora-20261227` · Destino: la tanda siguiente a la del domingo
- Resultado observable: el expediente por una cuota atrasada se abre y se muestra solo cuando se confirmó que se debe.
- Kill-test: pagar la cuota mientras se abre el expediente, en los dos órdenes, y que la persona reciba el aviso.

## Alcance
- IN: tres piezas ya escritas, cada una en su commit, con solo sus cambios propios.
- OUT: #1061, la cuota con segundo factor y `f4ba6eaa7` (esperan a la persona dueña). La app y el portal.

### Qué commits son propios de cada pieza
Salen de `git log $(git merge-base <punta> b192dbb85)..<punta>`; se lleva el resultado final, sin fusionar la rama.

| Pieza | Punta | Partida | Commits propios |
|---|---|---|---|
| Condiciones 230 y 240 (reemplazan a #1188 y #1019) | `e59ece0c7` | `9c52b00de` | `16b79c9b2` `be3a8bc5d` `128a4e35b` `6bd7c10b9` `af463d54b` `b1f00a343` `3c95034d3` `53a503106` `70a4fa288` `6a771a092` `e59ece0c7` |
| #1137 | `d69597056` | `1129bedfa` | `e46ca84f7` `bd42aab4b` `d69597056` |
| #1150 | `96d577833` | `b5a47bbe8` | `96d577833` |

Los archivos generados no se copian: se regeneran con `scripts/regenerar.sh --rapido`.

## H1 — Las tres piezas sobre la base actual
**CA:** Dada la base actual, cuando se suma cada pieza, entonces su comportamiento queda probado y el resto no cambia.
**DoD:** suites de los módulos tocados en verde · `regenerar.sh --rapido` sin cambios · los `verificar_*.py` en verde.
**Estado:** EN CURSO

### H1.S1 — Expediente solo a quien debe (R-GAR-30, R-GAR-31)
**CA:** Dada una cuota avisada, cuando se paga, se anula o se le corre la fecha antes de confirmar, entonces a la persona no se le avisa ni se le muestra nada.
**DoD:** pruebas de `aportes` y `garantia` con PostgreSQL, rol del servicio, Kafka y `aportes` reales.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `aportes` informa saldo exigible, días, fin de gracia y pago en curso | pacto en los dos lados | `CU67ObligacionParaDeclaracionTest`, `ObligacionParaDeclaracionPactoWebTest` | TODO |
| H1.S1.M2 | `garantia` guarda el aviso en su cola y confirma antes de avisar | una fila por cuota | `CU25ColaDeAvisosDeMoraTest` | TODO |
| H1.S1.M3 | Se conserva `aFavor.aplicar` y la lectura de la apelación | sus pruebas siguen en verde | `CU25AtrasoDesestimadoTest`, `CU25LecturaDeApelacionesTest` | TODO |
| H1.S1.M4 | Carrera entre el pago y la apertura, en los dos órdenes | sin aviso si pagó antes; un solo expediente si no | prueba con `aportes` real | TODO |
| H1.S1.M5 | Avisos repetidos y fuera de orden | un expediente y un aviso | prueba con Kafka real | TODO |
| H1.S1.M6 | Mensajes en vuelo durante el despliegue | lo ya leído por la versión anterior no se repite | prueba de la cola | TODO |
| H1.S1.M7 | El esquema se aplica sobre una base que ya existe | dos veces, sin perder filas | `scripts/ci/esquema_sobre_base_existente.sh b192dbb85` | TODO |

### H1.S2 — El tope del recargo dice su moneda (#1137)
**CA:** Dada una política con tope, cuando se calcula el recargo de una cuota de otra moneda, entonces el tope no se aplica a otra moneda.
**DoD:** se mira primero si la pieza fija la moneda del valor 100. Si la fija, queda afuera hasta que decida la persona dueña.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Separar lo que no depende de la decisión | escrito en el REPORTE | lectura del cambio | TODO |

### H1.S3 — El grupo perfecto espera el descargo (#1150)
**CA:** Dado un ciclo cerrado con un descargo abierto, cuando el descargo se resuelve, entonces el logro se evalúa una vez.
**DoD:** `GrupoPerfectoPendienteResilienciaTest` y la suite de `transparencia`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | El logro queda pendiente y se retoma | una fila por ciclo, un logro | prueba con PostgreSQL y rol reales | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `garantia` se publica antes que `aportes` | no se declara (503) | `aportes` primero; los avisos esperan en su cola |
| Regla sin número libre | choque con otra rama | R-GAR-30 y R-GAR-31, contrastados con la base y las ramas remotas |
