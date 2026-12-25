> **AVANCE: 6 / 6 — 100 %.**

# Reporte — No dejar acusado a quien pagó mientras se le abría el expediente

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h30`, sobre `dev` 9c52b00de
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Si el pago entra mientras se abre, el expediente queda anulado; si `aportes` se cae en ese momento, el reintento termina la revisión | `CU25AvisoViejoTest` | PASS |
| H1.S1.M2 | A una cuota con la fecha corrida no se le abre expediente; si se le corre mientras se abre, se anula | ídem | PASS |
| H1.S1.M3 | Un expediente anulado por error nuestro no cuenta como reincidencia | ídem | PASS |
| H1.S2.M1 | `aportes` contesta los días de mora reales: antes decía 0 de toda cuota vencida, y ningún expediente automático se habría abierto | `CU25DiasDeMoraQueLeeGarantiaTest` | PASS |
| H1.S2.M2 | Una sola regla, por la fecha: queda saldo y terminó la gracia. Los días son solo el número que se guarda | `CU25AvisoViejoTest`, `CU25DeclararCuotaExigibleTest` | PASS |
| H1.S2.M3 | A quien se retiró del grupo no se le imputa la cuota que se le anuló | `CU25DiasDeMoraQueLeeGarantiaTest` | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
```text
Contra dev 9c52b00de, sin el arreglo:
  ✗ el pago entra entre la pregunta y la apertura   expected: 0 but was: 1
  ✗ la cuota se reprogramó                          expected: 0 but was: 1
P1 de la revisión, con la lectura vieja de `dias_mora`:
  ✗ la cuota que la corrida diaria pasó a mora tiene un día de mora   expected: 1 but was: 0
Con el arreglo:
  aportes:  unidad 132/0 · web 154/0 · integración 422/0 · contratos 6/0 · barrido 4/0
  garantia: unidad 169/0 · web 98/0 · integración 291/0 · contratos 8/0 · barrido 2/0
```
Artifact de capturas: ninguno, sin cambio visual.

**Debido proceso (91.4) y seguridad (90.6).** Amenaza: imputarle un atraso, con su plazo de descargo y su reincidencia, a quien no debe. Control:
`Lectura.estaEnMora`, antes y después de abrir. Prueba negativa: las de arriba. No se edita ni se borra el expediente: se le agrega la transición a
`ANULADO_POR_ERROR`, con su motivo.

## No cubierto
- El recorrido con `aportes`, `garantia` y Kafka levantados juntos.
- El lint de los paquetes de Dart: no hay Dart en este entorno. No se tocó nada de Dart.

## Desvíos del plan
- La rama se unió con `claude/e16-mora-sin-vencer-20261225` para que haya una sola regla.
- La subtarea H1.S2 se agregó por la revisión: la columna `dias_mora` nace en 0 y nadie la actualiza. También corrige la declaración manual, que anotaba 0 días.

## Riesgos residuales
- **Orden de publicación:** `aportes` antes que `garantia`.
- Una cuota avisada a la que se le corra la fecha antes de abrir termina en la cola muerta tras los reintentos. Hoy ningún código corre fechas.
- La persona pudo recibir el aviso de «expediente abierto» y no recibe uno de «anulado»; en la app lo ve cerrado. Para antes de PRODUCCIÓN.
- Los avisos consumidos antes de este cambio no se revisan.
- El reporte `CARTERA_EN_MORA` (semilla 19) también lee `dias_mora` y filtra por `VENCIDA`, un estado que no existe: sale siempre vacío, como si nadie estuviera en mora. Ya pasa en `dev` y `auditoria` lo ofrece. Fuera de alcance: no se tocó.
- Los expedientes manuales declarados antes de este cambio quedaron con 0 días de mora. No se tocan.
- Un expediente anulado ocupa el lugar de esa cuota: no se abre otro automático por ella.

## Decisiones y ambigüedades
- Los días de mora siguen siendo los del aviso más los que pasaron, como ya hacía `dev`; los de `aportes` son los que se guardan al declarar a mano. Ninguno decide si hay mora: decide la fecha.
