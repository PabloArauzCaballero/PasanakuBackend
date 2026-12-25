> **AVANCE: 5 / 5 — 100 %.**

# Reporte — No abrir un expediente por mora a quien ya pagó

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h7`, sobre #1002
- Peldaño de evidencia: `TESTED` (PostgreSQL real y rol `svc_garantia`; `aportes` es un doble de su puerto)

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Pagada antes del aviso: no se abre, y queda la constancia `garantia.expediente_no_abierto` | `CU25ExpedienteDeQuienYaPagoTest` | PASS |
| H1.S1.M2 | Pagada mientras se abría: el expediente se anula solo y no cuenta como reincidencia | ídem | PASS |
| H1.S1.M3 | `aportes` caído: no se abre ni se da por visto; si cae después de abrir, el reintento termina la revisión | ídem | PASS |
| H1.S1.M4 | Aviso repetido o viejo: ni abre otra vez ni le anula el expediente a quien pagó tarde | ídem | PASS |
| H1.S1.M5 | Suite de garantía y guardias | `evidencia/H1-suite.txt`, `H1-guardias.txt` | PASS |

Sin el arreglo, cinco de esas pruebas fallan: `evidencia/H1-rojo.txt`.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Ver la columna de verificación. Artifact de capturas: ninguno, sin cambio visual.

### Seguridad y debido proceso (reglas 90.6 y 91.4)
- **Amenaza:** imputarle un atraso, con su plazo de descargo y su reincidencia, a alguien que no debe nada.
- **Control:** `ExpedientePorCuotaEnMora.deudaDeHoy`: hay mora solo si `aportes` dice saldo y días de mora mayores que cero.
- **Prueba negativa:** cuota de otra persona, obligación inexistente y `aportes` sin respuesta: no se abre nada.
- **Riesgo residual:** abajo.

## No cubierto
- El recorrido con `aportes` y Kafka reales. La lectura por HTTP es la misma que ya usa la declaración manual, con su prueba de pacto.

## Desvíos del plan
ninguno

## Riesgos residuales
- **`aportes` avisa una sola vez por cuota.** Si la cuota estaba pagada, no se abre; si después ese pago se revierte y vuelve a mora, no hay un segundo
  aviso y el expediente automático no nace. Se puede declarar a mano. Es de `aportes` (E1).
- Un expediente anulado ocupa el lugar de esa obligación (`uq_registro_incumplimiento_obligacion_id`): no se puede abrir otro por la misma cuota.
- Si `aportes` cae justo después de abrir y la revisión recién se completa días más tarde, un pago hecho en ese lapso anula el expediente. Queda a
  favor de la persona.

## Decisiones y ambigüedades
- Los avisos consumidos antes de este cambio no se revisan: no se sabe si la persona pagó antes o después, y anular en bloque borraría atrasos reales.
