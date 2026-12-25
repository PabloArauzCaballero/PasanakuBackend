> **AVANCE: 3 / 3 — 100 %.**

# Reporte — No dejar acusado a quien pagó mientras se le abría el expediente

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h30`, sobre `dev` 9c52b00de
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Si el pago entra mientras se abre, el expediente queda anulado; si `aportes` se cae en ese momento, el reintento termina la revisión | `CU25AvisoViejoTest` | PASS |
| H1.S1.M2 | Con saldo pero sin días de mora (cuota reprogramada) no se abre | ídem | PASS |
| H1.S1.M3 | Un expediente anulado por error nuestro no cuenta como reincidencia | ídem | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
```text
Contra dev 9c52b00de, sin el arreglo:
  ✗ el pago entra entre la pregunta y la apertura   expected: 0 but was: 1
  ✗ la cuota se reprogramó                          expected: 0 but was: 1
Con el arreglo, garantia: unidad 168/0 · web 98/0 · integración 282/0 · contratos y barrido 0
```
Artifact de capturas: ninguno, sin cambio visual.

**Debido proceso (91.4) y seguridad (90.6).** Amenaza: imputarle un atraso, con su plazo de descargo y su reincidencia, a quien no debe. Control:
`ExpedientePorCuotaEnMora.enMoraHoy`, antes y después de abrir. Prueba negativa: las de arriba. No se edita ni se borra el expediente: se le agrega la transición a
`ANULADO_POR_ERROR`, con su motivo.

## No cubierto
- El recorrido con `aportes` y Kafka reales.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- La persona pudo recibir el aviso de «expediente abierto» y no recibe uno de «anulado»; en la app lo ve cerrado. Para antes de PRODUCCIÓN.
- Los avisos consumidos antes de este cambio no se revisan.
- Un expediente anulado ocupa el lugar de esa cuota: no se abre otro automático por ella.

## Decisiones y ambigüedades
- Los días de mora siguen siendo los del aviso más los que pasaron, como ya hacía `dev`; los de `aportes` solo deciden si hay mora.
