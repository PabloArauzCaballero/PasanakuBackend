# Plan — décima tanda, lote ERP: los cinco bloques de la empresa

- Fecha: 2026-12-30 · Repo: PasanakuBackend · Predecesor: `2026-12-28-uif-medicion-en-bolivianos` (H2.S1.M1–M5)
- Resultado observable: Contabilidad ve en el backoffice el libro de compras y ventas, el cruce con el banco de la empresa, el
  flujo de caja, las rendiciones de gastos y los contratos con proveedores.
- Kill-test: una pantalla que no llama a `erp`, o una ruta de `erp` sin permiso.

## Alcance
- IN: `servicios/erp`, una lectura de servicio en `nucleo-financiero` (movimientos de 1.1.04), modelo/reglas/roles del ERP,
  `apps/backoffice` (contabilidad).
- OUT: garantia, aportes, tarifas, publicidad, semilla de impuestos; asientos nuevos; pagos automáticos; conexión bancaria.
- Ambigüedades: formato oficial del libro para Impuestos (no se inventa: se exportan los datos); formato del archivo del banco
  (CSV propio declarado); qué asiento genera un reembolso de gasto (no se asienta); quién rinde y quién aprueba (provisorio);
  días de aviso de contrato (30, provisorio).

## H1 — Los cinco bloques
**CA:** dado el permiso, cada bloque se consulta u opera desde el backoffice; sin permiso, 403.
**DoD:** CI del PR en verde (pruebas de erp, nucleo-financiero, backoffice y E2E).
**Estado:** A MEDIAS (falta la CI)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Libro de compras y ventas | lista y exporta por mes; anuladas marcadas | pruebas `LibrosDeErp*` y spec de la pantalla en verde en la Mac (`evidencia/pruebas.md`) | HECHO |
| H1.S2.M1 | Cruce con el banco | carga un archivo una sola vez y propone sin escribir | pruebas `CruceBancario*` y spec en verde en la Mac (`evidencia/pruebas.md`) | HECHO |
| H1.S3.M1 | Flujo de caja | saldo del mayor + vencimientos por tramo | pruebas `FlujoDeCaja*` y spec en verde en la Mac (`evidencia/pruebas.md`) | HECHO |
| H1.S4.M1 | Rendición de gastos | quien rinde no aprueba, ni por SQL | pruebas `Rendicion*` y spec en verde en la Mac (`evidencia/pruebas.md`) | HECHO |
| H1.S5.M1 | Contratos con proveedores | marca por vencer y vencido; reemplazado no avisa | pruebas `Contratos*` y spec en verde en la Mac (`evidencia/pruebas.md`) | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cinco bloques en una pasada | pruebas fallan en CI | un commit por bloque |

Contratos de lo que falta (regla 65): banco real → archivo CSV propio, probado correcto, límite e inválido.
