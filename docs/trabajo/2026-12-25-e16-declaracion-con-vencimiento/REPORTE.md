# Reporte — CU-25: declarar con la fecha de la cuota

> **AVANCE: 8 / 8 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-mora-sin-vencer-20261225` · Destino: producción
- Peldaño de evidencia alcanzado: `TESTED`. Falta la revisión de otra persona, el CI y los servicios desplegados juntos.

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
| H1.S1.M8 | Regresión | garantía 556, aportes 709 | 0 fallas |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
- [rojo-antes.txt](./evidencia/rojo-antes.txt) · [verde-despues.txt](./evidencia/verde-despues.txt)
- Capturas: ninguna, sin cambio visual.

## No cubierto
- Los dos servicios levantados juntos: cada lado se probó contra el pacto.
- Lo que pide la regla 91.6 no aplica: no se mueve dinero ni se generan asientos.

## Desvíos del plan
- La prueba que daba por válido declarar con saldo cero se corrigió, no se borró: sigue probando el reintento, ahora con saldo, y el saldo cero pasó a ser un rechazo probado. Motivo en el PLAN y en la propia prueba.

## Riesgos residuales
- **Orden de publicación:** `aportes` antes que `garantia`. Al revés, no se declara nada (503) y los avisos automáticos se reintentan hasta agotar sus intentos.
- Declarar otra vez una cuota ya pagada, con otra clave de idempotencia, ahora da 422 en lugar de devolver el expediente que había. El expediente no cambia.
- `aportes` manda en `diasMora` un número guardado que no se actualiza al pasar la cuota a mora; por la ruta, un expediente puede decir 0 días. No se tocó.
- `despliegue/ensayos/integracion/h14.py` todavía manda a esta ruta dos campos que el contrato retiró el 2026-12-10. No se tocó.

## Decisiones y ambigüedades
- La fecha y el saldo se exigen para los tres tipos de atraso y para el origen `AUTOMATICO_VENCIMIENTO`. Fraude, comprobante falso, abandono y los demás no dependen de ellos. CU-25 no lo distingue: a confirmar con Pablo.
- La versión final del contrato de `aportes` la pone quien junta sus cambios; acá no se subió.
