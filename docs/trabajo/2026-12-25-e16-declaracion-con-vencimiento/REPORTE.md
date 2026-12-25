# Reporte — CU-25: declarar con la fecha de la cuota

> **AVANCE: 12 / 12 — 100 %.**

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
| H1.S1.M8 | Regresión, con todo unido | garantía 567, aportes 724 | 0 fallas |
| H1.S1.M9 | Una sola regla para la ruta y para el aviso automático, unida con la 240 | suites de los dos servicios | PASS |
| H1.S1.M10 | Una cuota anulada o exonerada ya no figura con saldo; antes la fila seguía diciendo la cuota entera | `CU67ObligacionParaDeclaracionTest` | PASS (8 en rojo antes) |
| H1.S1.M11 | Repetir una declaración ya hecha devuelve ese expediente, aunque se haya pagado en el medio | `CU25DeclararConLaObligacionDeSuDuenoTest` | PASS |
| H1.S1.M12 | `aportes` real pasa la cuota a mora con su propio trabajo y `garantia` le pregunta por HTTP: abre a quien debe, con sus días reales, y a nadie más; caído, se reintenta y abre uno solo | `CU25MoraContraAportesRealTest` | 7 de 7 |

## A medias
Ninguna.

## Pendiente
Ninguna.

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
- **Orden de publicación:** `aportes` antes que `garantia`. Al revés, no se declara nada (503) y los avisos automáticos se reintentan hasta agotar sus intentos.
- Si se reprograma una cuota ya avisada, el aviso se reintenta hasta su tope y termina en la cola muerta. Hoy ningún código reprograma cuotas.
- Un pago todavía en proceso no baja el saldo: el aviso automático ya excluye esas cuotas, la declaración a mano no.
- `despliegue/ensayos/integracion/h14.py` todavía manda a esta ruta dos campos que el contrato retiró el 2026-12-10. No se tocó.

## Decisiones y ambigüedades
- La fecha y el saldo se exigen para los tres tipos de atraso y para el origen `AUTOMATICO_VENCIMIENTO`. Fraude, comprobante falso, abandono y los demás no dependen de ellos. CU-25 no lo distingue: a confirmar con Pablo, igual que si `BENEFICIARIO_NO_CONTINUA_APORTANDO` también tiene que esperar la gracia.
- La versión final del contrato de `aportes` la pone quien junta sus cambios; acá no se subió.
