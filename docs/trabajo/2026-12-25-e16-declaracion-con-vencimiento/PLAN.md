# Plan — CU-25: declarar con la fecha de la cuota

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`aportes`, `garantia`) · Predecesor: ninguno
- Base: `dev` 9c52b00de · Rama: `claude/e16-mora-sin-vencer-20261225` · Destino: PRODUCCIÓN
- Resultado observable: un expediente por cuota atrasada solo se abre si la gracia de esa cuota terminó y queda saldo (CU-25, precondición 1).
- Kill-test: declarar una cuota el último día de su gracia y que se abra.

## Alcance
- IN: el fin de la gracia en la respuesta que `aportes` ya da a `garantia`; la comprobación en `garantia`, por la ruta y por el aviso automático; pactos, pruebas, contrato y CU-25.
- OUT: `dias_mora` de aportes, que no se actualiza al pasar a mora; los tipos de incumplimiento que no son por cuota atrasada.
- Ambigüedades: CU-25 no distingue tipos. Supuesto: la fecha y el saldo se exigen para los tres tipos de atraso y para todo lo de origen AUTOMATICO_VENCIMIENTO; fraude, abandono y los demás siguen igual. A confirmar con Pablo.
- Ambigüedad resuelta: una prueba daba por válido declarar con saldo cero. Nació el 2026-12-10 como caso límite de la lectura de cifras; ni ese trabajo ni CU-25 lo justifican, y CU-25 pide «la obligación impaga». Se corrige la prueba.

## H1 — Garantía comprueba la fecha por sí misma
**CA:** Dada una cuota cuya gracia no terminó, o sin saldo, cuando se la declara por cualquiera de los dos caminos, entonces no se abre ningún expediente.
**DoD:** suites de `aportes` y `garantia` completas en verde.
**Estado:** EN CURSO

### H1.S1 — Dato, regla y papeles
**CA:** la fecha viaja, se exige y está documentada.
**DoD:** las microtareas de abajo.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `aportes` responde el fin de la gracia | el pacto lo lleva en los dos lados | `ObligacionParaDeclaracionPactoWebTest`, `ObligacionesEnMoraPorHttpTest` | HECHO |
| H1.S1.M2 | Prueba negativa en rojo | falla sin la regla | `CU25DeclararCuotaExigibleTest` → rojo | HECHO |
| H1.S1.M3 | La ruta rechaza sin vencer, en gracia y sin saldo | AP-CU25-16 y nada escrito | misma prueba → verde | HECHO |
| H1.S1.M4 | El aviso automático tampoco abre antes de tiempo | se reintenta y nada escrito | `CU25AvisoViejoTest` → verde | HECHO |
| H1.S1.M5 | Límites en hora de Bolivia | vencimiento y último de gracia no; el siguiente sí | misma prueba → verde | HECHO |
| H1.S1.M6 | Sin la fecha, no se declara | 503 AP-CU25-12 | `ObligacionesEnMoraPorHttpTest` → verde | HECHO |
| H1.S1.M7 | Contratos, derivados y CU-25 | verificadores en verde | scripts del CI | HECHO |
| H1.S1.M8 | Regresión | 0 fallas | `:servicios:aportes` y `:servicios:garantia`, `check` e `integrationTest` | HECHO |
| H1.S1.M9 | Unir con la 240 (E6): una sola regla para la ruta y para el aviso | `Lectura.estaEnMora` decide en los dos | suites de los dos servicios → verde | HECHO |
| H1.S1.M10 | Solo se informa saldo de lo que se debe, por lista de estados exigibles (revisión) | anulada, exonerada y las demás dan 0.00 | `CU67ObligacionParaDeclaracionTest` → verde | HECHO |
| H1.S1.M11 | Repetir una declaración ya hecha devuelve ese expediente aunque se haya pagado (revisión) | mismo expediente, sin 422 | `CU25DeclararConLaObligacionDeSuDuenoTest` → verde | HECHO |
| H1.S1.M12 | `garantia` con `aportes` real al lado | debe → expediente; pagó, se retiró, exonerada, reprogramada, en gracia → no; caído → reintento | `CU25MoraContraAportesRealTest` → verde | HECHO |
| H1.S1.M13 | A la persona se le avisa cuando se confirmó otra vez que debe (revisión) | el anulado no emite aviso; confirmado, uno solo | `CU25AbrirYConfirmarTest` → verde | HECHO |
| H1.S1.M14 | Con un pago confirmándose no se señala a nadie (revisión) | 409 AP-CU25-17 por la ruta; el aviso se reintenta | `CU25DeclararCuotaExigibleTest`, `CU25MoraContraAportesRealTest` → verde | HECHO |
| H1.S1.M15 | Un expediente nuevo reemplaza al anulado por error nuestro, y solo a ese (R-GAR-23) | la base rechaza dos vivos | `CU25ReemplazoDeExpedienteTest` → verde | HECHO |
| H1.S1.M16 | El esquema se aplica sobre una base que ya existe | dos veces, sin perder filas, igual que una nueva | `scripts/ci/esquema_sobre_base_existente.sh 9c52b00de` → OK | HECHO |
| H1.S1.M17 | El portal muestra a cuál reemplaza, con enlace | Cumplimiento abre el anterior desde el nuevo | prueba de portal | HECHO — `10ae240b5`, `ng test` de cumplimiento (`claude/f1-cierre-tableros-20261227`) |
| H1.S1.M18 | El aviso que no se puede resolver al llegar se guarda y se retoma solo (R-GAR-24, revisión) | aportes caído, pago en curso o gracia nueva no pierden el aviso ni abren dos | `CU25ColaDeAvisosDeMoraTest` → verde | HECHO |
| H1.S1.M19 | Sin confirmar la deuda, ni se avisa ni se muestra el expediente (revisión) | cero avisos a las siete horas, a pedido y al recuperar la cuenta; la persona y su grupo no lo ven | misma prueba → verde | HECHO |
| H1.S1.M20 | El código del expediente cabe siempre en su columna (revisión) | 20 caracteres o menos hasta el reemplazo 120 | `CodigoDelExpedienteAutomaticoTest` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Garantía se publica antes que aportes | no se puede declarar (503) | aportes primero; el aviso automático se reintenta |
