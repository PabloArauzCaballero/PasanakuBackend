# Reporte — lote ERP de la décima tanda

> **AVANCE: 14 / 14 — 100 %.** Los dos hitos siguen A MEDIAS hasta que la CI quede en verde.

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Ramas: `claude/f1-decima-erp-20261230` (#1249), `claude/f1-decima2-erp-20261230`
- Peldaño: `TESTED` (pruebas dirigidas). Pantallas vistas con datos simulados; sin uso contra servicios levantados.

## Completado
| ID | Qué se logró | Prueba |
|---|---|---|
| H1.S1.M1 | Libro de compras y ventas por mes, con exportación | `LibrosDeErpRepositorioTest`, spec de la pantalla |
| H1.S2.M1 | Extracto por archivo (una sola vez) y cruce que solo propone | `CU106CruceBancarioTest`, `CruceDeBancoTest`, spec |
| H1.S3.M1 | Flujo de caja con el saldo del mayor | `FlujoDeCajaTest`, `FlujoDeCajaRepositorioTest`, spec |
| H1.S4.M1 | Rendición de gastos: quien rinde no aprueba (también en la base) | `CU103RendicionDeGastosTest`, spec |
| H1.S5.M1 | Contratos con aviso de vencimiento en pantalla | `CU102ContratosTest`, spec |

| H2.S1.M1–M7 | Flujo sumado por mes; comprobante una sola vez (R-CTB-65); aviso de ventas sin fecha; notas de crédito en negativo; lista cortada avisada; importe enorme = 422; índice duplicado quitado | `BancoPropioRepositorioTest`, `CU102`, `CU103`, `CU104`, `LibrosDeErpRepositorioTest`, `FlujoDeCajaTest`, specs |
| H2.S1.M8 | El reintento manual ya conservaba la clave (la da el contenido); quedó con prueba, sin cambiar código | `reintento-de-rendicion.spec.ts` |
| H2.S2.M1 | 30 casos (5 pantallas × 3 anchos × 2 temas) sin desborde ni errores de consola | `erp-empresa-visual.e2e.ts`, 30 passed |

## A medias
### H1 y H2 — CI
- Qué anda: las pruebas dirigidas, los barridos de erp y nucleo-financiero, `contractTest` de comun-pruebas y los verificadores.
- Qué no anda: en la suite completa del backoffice (2917 de 2918) una prueba ajena, `pantalla-por-autorizar`, venció su plazo de 5 s con la Mac cargada; corrida sola, 21 de 21.
- Qué falta exactamente: la CI completa.
- Dónde quedó: empujado a `claude/f1-decima2-erp-20261230`, unido con `origin/dev` (#1252).

## Pendiente
ninguno.

## Evidencia
[evidencia/pruebas.md](./evidencia/pruebas.md) y, de los arreglos:
```text
playwright erp-empresa-visual → 30 passed (36.8s)
gradle testBarrido (erp, nucleo-financiero) · contractTest comun-pruebas · integrationTest dirigidas → BUILD SUCCESSFUL
```

## No cubierto
Uso real contra los servicios levantados; el aviso no envía mensajes. De las 30 capturas se miraron 10; no se versionan.
El E2E usa respuestas simuladas y descarta el 404 de la consulta del correo de la sesión, que no tiene doble.

## Desvíos del plan
`nucleo-financiero` suma una lectura de servicio (`/contabilidad/banco-propio`) para no leer su base desde `erp`.
Las microtareas H2 se anotaron en el plan con los arreglos ya empezados.

## Riesgos residuales
- El control de comprobante repetido (R-CTB-65) se evita cambiando la fecha, el emisor o los ceros a la izquierda del número.
- Dos cargas cruzadas (los mismos comprobantes en distinto orden) pueden trabarse entre sí; la base corta una y hay que reintentar.
- Las coincidencias del cruce no se guardan como confirmadas.
- Las ventas abiertas antes de guardar su fecha no figuran en el libro (la pantalla dice cuántas).
- Los gastos anteriores no tienen emisor: chocan con cualquiera del mismo número y fecha.

## Decisiones y ambigüedades (a confirmar)
| Pregunta | Supuesto tomado | Quién |
|---|---|---|
| Formato oficial del libro para Impuestos | No se inventa: se muestran y exportan los datos | Contabilidad |
| Formato del archivo del banco | CSV `fecha;referencia;descripcion;ingreso;egreso` | Contabilidad |
| Cuenta del banco de la empresa | 1.1.04 (provisoria) | Contabilidad |
| Tolerancia de fechas del cruce | 3 días, provisorio | Contabilidad |
| Días de aviso de contrato | 30, provisorio | Contabilidad |
| Quién aprueba una rendición | **Decidido por el dueño el 2026-12-30:** Contabilidad y Dirección, nunca quien rindió | — |
| Quién rinde; qué asiento genera el reembolso | Rinden Contabilidad y Tesorería (provisorio); no se asienta | Dueño |
| Facturas de comisión en el libro de ventas | No entran: el libro es el del ERP | Contabilidad |
