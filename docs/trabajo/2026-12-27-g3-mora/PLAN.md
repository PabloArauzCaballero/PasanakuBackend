# Plan — Mora, tope del recargo y grupo perfecto sobre la base actual

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend (`aportes`, `garantia`, `grupos`, `transparencia`) · Predecesor: `2026-12-26-tanda-tres`
- Base: `b192dbb85` · Rama: `claude/f1-g3-mora-20261227` · Destino: la tanda siguiente a la del domingo
- Resultado observable: el expediente por una cuota atrasada se abre y se muestra solo cuando se confirmó que se debe.
- Kill-test: pagar la cuota mientras se abre el expediente, en los dos órdenes, y que la persona reciba el aviso.

## Alcance
- IN: tres piezas ya escritas, cada una en su commit, con solo sus cambios propios.
- OUT: #1061, la cuota con segundo factor y `f4ba6eaa7` (esperan a la persona dueña). El portal: no tiene pantalla de reglamento.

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
**Estado:** HECHO

### H1.S1 — Expediente solo a quien debe (R-GAR-30, R-GAR-31)
**CA:** Dada una cuota avisada, cuando se paga, se anula o se le corre la fecha antes de confirmar, entonces a la persona no se le avisa ni se le muestra nada.
**DoD:** pruebas de `aportes` y `garantia` con PostgreSQL, rol del servicio, Kafka y `aportes` reales.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `aportes` informa saldo exigible, días, fin de gracia y pago en curso | pacto en los dos lados | `CU67ObligacionParaDeclaracionTest`, `ObligacionParaDeclaracionPactoWebTest` | HECHO |
| H1.S1.M2 | `garantia` guarda el aviso en su cola y confirma antes de avisar | una fila por cuota | `CU25ColaDeAvisosDeMoraTest` | HECHO |
| H1.S1.M3 | Se conserva `aFavor.aplicar` y la lectura de la apelación | sus pruebas siguen en verde | `CU25AtrasoDesestimadoTest`, `CU25LecturaDeApelacionesTest` | HECHO |
| H1.S1.M4 | Carrera entre el pago y la apertura, en los dos órdenes | sin aviso si pagó antes; un solo expediente si no | prueba con `aportes` real | HECHO |
| H1.S1.M5 | Avisos repetidos y fuera de orden | un expediente y un aviso | prueba con Kafka real | HECHO |
| H1.S1.M6 | Mensajes en vuelo durante el despliegue | lo ya leído por la versión anterior no se repite | prueba de la cola | HECHO |
| H1.S1.M8 | El expediente guarda la moneda de lo que se debía | un grupo en dólares no lee «BOB» | `CU25AbrirYConfirmarTest` | HECHO |
| H1.S1.M7 | El esquema se aplica sobre una base que ya existe | dos veces, sin perder filas | `scripts/ci/esquema_sobre_base_existente.sh b192dbb85` | HECHO |

### H1.S2 — Cada grupo fija el tope de su recargo por mora (#1137, R-GRP-24)
**Decisión de la persona dueña (2026-12-27):** el tope lo fija cada grupo y nunca pasa de 100. Reemplaza lo que hacía #1137 (saltear el
recargo de un grupo en otra moneda).
**CA:** Dado un grupo que fija su tope al crearse, cuando se vence una cuota, entonces el recargo llega como mucho a ese tope, en la moneda
del grupo, y nunca a más que la cuota.
**DoD:** pruebas de `grupos` y `aportes` con PostgreSQL y el rol de cada servicio, que fallan sin el cambio.
**Estado:** HECHO
**Supuestos:** (1) se fija al crear el grupo; con el grupo en marcha no cambia. (2) Sin tope propio rige el de la política general, leído en
la moneda del grupo. (3) El tope es mayor que cero: un grupo no se queda sin recargo por esta vía. (4) La tasa no la elige el grupo.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `grupos` recibe y guarda el tope, y lo pone en el reglamento | 100 entra, 100,01 no | `CU20TopeDelRecargoTest` | HECHO |
| H1.S2.M2 | El tope viaja en `grupo_iniciado` y con el grupo en marcha no cambia | campo opcional en el pacto | `CU69TopeDelRecargoAlIniciarTest`, `PactoGrupoIniciadoTest` | HECHO |
| H1.S2.M3 | `aportes` crea la política del grupo y calcula con ella | dos grupos, dos topes; uno en dólares | `CU21TopeDelGrupoTest` | HECHO |
| H1.S2.M4 | El campo opcional al crear el grupo en la app, y el tope a la vista antes de unirse | vacío no viaja; 100,00 pasa; 100,01, cero y un texto que no es un monto no; el rechazo AP-CU20-11 se lee en su campo | `crear_grupo_tope_test.dart`, `crear_grupo_tope_rechazo_test.dart`, `reglamento_con_tope_test.dart` | HECHO |

### H1.S3 — El grupo perfecto espera el descargo (#1150)
**CA:** Dado un ciclo cerrado con un descargo abierto, cuando el descargo se resuelve, entonces el logro se evalúa una vez.
**DoD:** `GrupoPerfectoPendienteResilienciaTest` y la suite de `transparencia`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | El logro queda pendiente y se retoma | una fila por ciclo, un logro | prueba con PostgreSQL y rol reales | HECHO |

### H1.S4 — Ajustes de la revisión de `d53d79f7e`
**CA:** Dada la revisión, cuando se aplica cada ajuste, entonces queda probado o escrito dónde se mira y qué se hace.
**DoD:** cada prueba nueva falla sin lo que cuida · las dos alarmas se leen con `rol_alarmas` y suenan con sus datos.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Un aviso repetido no reinicia uno abierto ni confirmado | la fila queda igual en los tres estados | `CU25AvisoRepetidoYSinConfirmarTest` | HECHO |
| H1.S4.M2 | Sin confirmar no se avisa, tampoco al recuperar la cuenta | cero avisos antes, uno después | `CU25AvisoRepetidoYSinConfirmarTest` | HECHO |
| H1.S4.M3 | Alarma ALR-70: avisos de mora que esperan hace más de un día | suena a las 25 horas, no a las 23 | `probar_con_el_rol.py`, `AlarmasContratoTest` | HECHO |
| H1.S4.M4 | Alarma ALR-71: grupo perfecto pendiente hace más de 30 días | suena pasado el plazo, no antes ni ya resuelto | `probar_con_el_rol.py`, `AlarmasContratoTest` | HECHO |
| H1.S4.M5 | Encontrar un grupo que arrancó con `grupos` antes que `aportes` | solo aparece el grupo sin su política | `grupos_con_tope_sin_politica_propia.sql` en una base real | HECHO |
| H1.S4.M6 | R-GRP-24 dice qué condiciones conserva un grupo con tope propio | escrito en la regla y en el reporte | lectura | HECHO |

### H1.S5 — Ajustes de la revisión de la app (`93c10fd57`)
**CA:** Dado un rechazo al crear el grupo, cuando la persona lo lee y corrige, entonces el texto es cierto, se lee entero y se va.
**DoD:** cada prueba falla sin su cambio · `test_front.sh`, accesibilidad, `dart format` y `flutter analyze` sin observaciones.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S5.M1 | AP-CU20-02 dice que el grupo puede estar creado | corte de red, un dato cambiado: misma clave y texto nuevo | `crear_grupo_tras_corte_test.dart` | HECHO |
| H1.S5.M2 | El error del tope se lee entero a 320 px con letra al 200 % | ningún renglón cortado | `crear_grupo_tope_rechazo_test.dart` | HECHO |
| H1.S5.M3 | El campo queda marcado aunque el máximo recibido no sea menor | hasta que cambia el valor | `crear_grupo_tope_rechazo_test.dart` | HECHO |
| H1.S5.M4 | El aviso «Revisá lo marcado» se va al corregir | y si no se marcó nada, se explica | `crear_grupo_tope_rechazo_test.dart`, `crear_grupo_plan_test.dart`, `crear_grupo_tras_corte_test.dart` | HECHO |
| H1.S5.M5 | La clave ya usada se suelta al salir de la pantalla | adentro es la misma; al volver a entrar, otra; tras un corte, la misma | `crear_grupo_tras_corte_test.dart` | HECHO |
| H1.S5.M6 | «Grupos» se vuelve a pedir si el grupo pudo crearse | sí con AP-CU20-02, sin respuesta o con un 5xx; no con otro rechazo | `crear_grupo_tras_corte_test.dart` | HECHO |
| H1.S5.M7 | Cambio de cuenta en el mismo teléfono con una clave pendiente | a definir en su propio plan: toca los pagos en duda | — | HECHO — 2026-12-30: cada persona tiene sus claves de intento; otra cuenta en el mismo teléfono no las hereda y quien vuelve las retoma (`apps/movil/lib/proveedores/idempotencia.dart`; `idempotencia_por_persona_test.dart`: correcto, límite e inválido, falla sin el cambio). Los pagos en duda guardados ya iban por persona → `evidencia/H1.S5.M7-claves-por-persona.txt` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `garantia` se publica antes que `aportes` | no se declara (503) | `aportes` primero; los avisos esperan en su cola |
| Regla sin número libre | choque con otra rama | R-GAR-30 y R-GAR-31, contrastados con la base y las ramas remotas |
