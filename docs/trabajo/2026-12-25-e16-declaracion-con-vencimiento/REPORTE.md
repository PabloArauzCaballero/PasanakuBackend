# Reporte — CU-25: declarar con la fecha de la cuota

> **AVANCE: 19 / 20 — 95,0 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-mora-sin-vencer-20261225` · Destino: producción
- Peldaño de evidencia alcanzado: `TESTED`. Incluye los dos servicios juntos por HTTP, sin Kafka. Falta la revisión de otra persona y el CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `aportes` responde `finDeGracia`; el pacto lo lleva en los dos lados | pruebas del pacto en los dos servicios | PASS |
| H1.S1.M2 | Prueba negativa en rojo antes de la regla | `CU25DeclararCuotaExigibleTest` | 6 de 8 en rojo, como se esperaba |
| H1.S1.M3 | Garantía rechaza sin vencer, en gracia o sin saldo: `AP-CU25-16`, sin expediente ni aviso | la misma | PASS |
| H1.S1.M4 | El camino automático comprueba la misma fecha y reintenta | `CU25AvisoViejoTest` | PASS |
| H1.S1.M5 | Vencimiento, último día y último segundo de gracia en Bolivia: no; el instante siguiente: sí | la primera | PASS |
| H1.S1.M6 | Sin la fecha, o ilegible, no se declara (503) | `ObligacionesEnMoraPorHttpTest` | PASS |
| H1.S1.M7 | Contratos, catálogos, simulado y CU-25 al día | verificadores del CI | PASS |
| H1.S1.M8 | Regresión, con todo unido | garantía 584, aportes 724 (sin cambios desde entonces) | 0 fallas |
| H1.S1.M9 | Una sola regla para la ruta y para el aviso automático, unida con la 240 | suites de los dos servicios | PASS |
| H1.S1.M10 | Una cuota anulada o exonerada ya no figura con saldo; antes la fila seguía diciendo la cuota entera | `CU67ObligacionParaDeclaracionTest` | PASS (8 en rojo antes) |
| H1.S1.M11 | Repetir una declaración ya hecha devuelve ese expediente, aunque se haya pagado en el medio | `CU25DeclararConLaObligacionDeSuDuenoTest` | PASS |
| H1.S1.M12 | `aportes` real pasa la cuota a mora con su propio trabajo y `garantia` le pregunta por HTTP: abre a quien debe, con sus días reales, y a nadie más; caído, se reintenta y abre uno solo | `CU25MoraContraAportesRealTest` | 9 de 9 |
| H1.S1.M13 | En el camino automático la persona recibe el aviso recién cuando se confirmó que debe: a quien se le anula nunca se le dijo que debía | `CU25AbrirYConfirmarTest` | PASS |
| H1.S1.M14 | Con un pago confirmándose, 409 `AP-CU25-17` por la ruta y reintento en el automático; si el pago falla, se abre | las de la ruta y la de `aportes` real | PASS |
| H1.S1.M15 | Otro expediente por la misma cuota solo si el anterior se anuló por error nuestro: número, plazo y aviso nuevos, enlazado y sin contar como reincidencia. Lo garantiza la base (`R-GAR-23`) | `CU25ReemplazoDeExpedienteTest` | PASS |
| H1.S1.M16 | El esquema se aplica dos veces sobre una base de `dev` con datos, por los dos caminos, y queda igual que una nueva | `esquema_sobre_base_existente.sh 9c52b00de` | OK, 2431 filas; repetido con la tabla nueva: OK |
| H1.S1.M18 | Cola propia de avisos de mora: una fila por cuota, con lo que falta y cuándo se vuelve a preguntar. Dos copias a la vez no abren dos ni avisan dos veces, y uno que falla no frena a los demás | `CU25ColaDeAvisosDeMoraTest` | PASS, 9 casos |
| H1.S1.M19 | El expediente que nació solo no se avisa por ningún camino ni se muestra hasta confirmar la deuda; pedirlo a mano antes es 409 `AP-CU25-19` | la misma | PASS |
| H1.S1.M20 | El código no pasa de 20 caracteres desde el décimo reemplazo | `CodigoDelExpedienteAutomaticoTest` | PASS |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M17 | TODO | La pantalla del expediente cambia en la condición 214; se hace cuando esa rama esté en `dev`. El dato (`reemplazaA`) ya sale por la API |

## Evidencia
- [rojo-antes.txt](./evidencia/rojo-antes.txt) · [verde-despues.txt](./evidencia/verde-despues.txt)
- Capturas: ninguna, sin cambio visual.

## No cubierto
- Kafka entre los dos servicios: la prueba le entrega al consumidor la fila que `aportes` dejó para publicar. La identidad y el titular son dobles.
- La cuota de quien se retiró se anula en la fila; no se disparó el retiro desde `grupos`.
- Lo que pide la regla 91.6 no aplica: no se mueve dinero ni se generan asientos.

## Desvíos del plan
- La prueba que daba por válido declarar con saldo cero se corrigió, no se borró: sigue probando el reintento, ahora con saldo, y el saldo cero pasó a ser un rechazo probado. Motivo en el PLAN y en la propia prueba.

## Riesgos residuales
- **Orden de publicación:** `aportes` antes que `garantia`. Al revés, no se declara nada (503) y los avisos automáticos esperan en su cola.
- Si se reprograma una cuota ya avisada, el aviso espera el fin de la gracia nueva. Hoy ningún código reprograma cuotas.
- `REPROGRAMADO` contesta saldo cero. Hoy nadie escribe ese estado; quien agregue la reprogramación tiene que decidirlo.
- Si `aportes` queda caído después de abrir, el expediente espera sin avisar ni mostrarse. Pasado un día hábil aparece en la lista para revisar, y `fn_ops_avisos_de_mora_demorados()` deja de dar cero. Falta conectar esa función a una alarma: la regla la define quien lleva las alarmas.
- **Al publicar:** el consumidor estrena grupo y relee lo que el tema conserve. Así recupera los avisos que habían agotado sus reintentos, mientras el tema los retenga; los más viejos hay que buscarlos en la cola muerta. No hay expedientes abiertos sin confirmar de antes: lo publicado hasta hoy avisa al abrir.
- Los expedientes anulados antes de este cambio no tienen motivo de lista cerrada y no se pueden reemplazar.
- `despliegue/ensayos/integracion/h14.py` todavía manda a esta ruta dos campos que el contrato retiró el 2026-12-10. No se tocó.

## Decisiones y ambigüedades
- La fecha y el saldo se exigen para los tres tipos de atraso y para el origen `AUTOMATICO_VENCIMIENTO`. Fraude, comprobante falso, abandono y los demás no dependen de ellos. CU-25 no lo distingue: a confirmar con Pablo, igual que si `BENEFICIARIO_NO_CONTINUA_APORTANDO` también tiene que esperar la gracia.
- Reemplazar un expediente anulado: provisorio, a confirmar con Pablo. El modelo ya decía que el anulado no debía bloquear a otro, pero el índice de la base no lo cumplía.
- La versión final del contrato de `aportes` la pone quien junta sus cambios; acá no se subió.
