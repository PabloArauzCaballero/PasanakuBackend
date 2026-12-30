# Reporte — lote ERP de la décima tanda

> **AVANCE: 5 / 5 — 100 %.** El hito sigue A MEDIAS hasta que la CI del PR quede en verde.

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-decima-erp-20261230`
- Peldaño: `TESTED` (pruebas dirigidas). No ejercitado en runtime ni visualmente.

## Completado
| ID | Qué se logró | Prueba |
|---|---|---|
| H1.S1.M1 | Libro de compras y ventas por mes, con exportación | `LibrosDeErpTest`, spec de la pantalla |
| H1.S2.M1 | Extracto por archivo (una sola vez) y cruce que solo propone | `CU106CruceBancarioTest`, `CruceDeBancoTest`, spec |
| H1.S3.M1 | Flujo de caja con el saldo del mayor | `FlujoDeCajaTest`, `FlujoDeCajaRepositorioTest`, spec |
| H1.S4.M1 | Rendición de gastos: quien rinde no aprueba (también en la base) | `CU103RendicionDeGastosTest`, spec |
| H1.S5.M1 | Contratos con aviso de vencimiento en pantalla | `CU102ContratosTest`, spec |

## A medias
### H1 — CI
- Qué anda: las pruebas dirigidas en la Mac.
- Qué no anda: nada conocido; `tareas-por-rol` se corrigió y no se volvió a correr.
- Qué falta exactamente: la CI completa y el E2E.
- Dónde quedó: empujado a la rama, unido con `origin/dev`.

## Pendiente
ninguno.

## Evidencia
[evidencia/pruebas.md](./evidencia/pruebas.md)

## No cubierto
Capturas y revisión visual; E2E; uso real contra los servicios levantados; el aviso no envía mensajes.

## Desvíos del plan
`nucleo-financiero` suma una lectura de servicio (`/contabilidad/banco-propio`) para no leer su base desde `erp`.

## Riesgos residuales
- Las coincidencias del cruce no se guardan como confirmadas.
- Las ventas abiertas antes de guardar su fecha no figuran en el libro.

## Decisiones y ambigüedades (a confirmar)
| Pregunta | Supuesto tomado | Quién |
|---|---|---|
| Formato oficial del libro para Impuestos | No se inventa: se muestran y exportan los datos | Contabilidad |
| Formato del archivo del banco | CSV `fecha;referencia;descripcion;ingreso;egreso` | Contabilidad |
| Cuenta del banco de la empresa | 1.1.04 (provisoria) | Contabilidad |
| Tolerancia de fechas del cruce | 3 días, provisorio | Contabilidad |
| Días de aviso de contrato | 30, provisorio | Contabilidad |
| Quién rinde y quién aprueba; qué asiento genera el reembolso | Rinden Contabilidad y Tesorería, aprueban Contabilidad y Dirección; no se asienta | Dueño |
| Facturas de comisión en el libro de ventas | No entran: el libro es el del ERP | Contabilidad |
