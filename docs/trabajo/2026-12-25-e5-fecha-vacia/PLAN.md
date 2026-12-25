# Plan — Una fecha que no está no se muestra como 1969

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`packages/ui`, `apps/backoffice`) · Predecesor: ninguno
- Resultado observable: donde no hay fecha, la persona ve «—» y el lector de pantalla dice «Sin fecha»; nunca «31 dic 1969» ni
  «NaN». Y un vencimiento se muestra el día que es, no el anterior.
- Kill-test: `formatearFecha(null)` da un texto con un año.

## Hallazgos (con ruta)
- `packages/ui/src/fecha/fecha.ts`: `new Date(null)` es 1970 y en La Paz cae en 1969; con `''` sale «NaN undefined NaN».
- Un `format: date` («2027-05-10») pasado a `ap-fecha` se corre un día: es medianoche UTC. Pasa hoy en Facturas de compra y en
  Cobros (`erp.yaml`, `fechaVencimiento: format: date`).
- `apps/portal-socios` usa la misma pieza. #1085 (comprobante de retiro) es de servidor: no hay choque.

## Alcance
- IN: `formatearFecha`, `formatearDia`, `ap-fecha`, sus pruebas, y los usos donde «—» no alcanza.
- OUT: los contratos y los datos que llegan vacíos; la app Flutter.

## H1 — Las fechas dicen la verdad
**CA:** Dado un dato sin fecha o con una ilegible, cuando se muestra, entonces se ve «—» con «Sin fecha» para el lector de pantalla.
**DoD:** unitarias de `ui`, backoffice y portal en verde; tipos; controles del CI.
**Estado:** HECHO

### H1.S1 — La pieza y sus usos
**CA:** ningún borde produce un año inventado ni corre el día.
**DoD:** `fecha.spec.ts` y las suites.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Vacía, nula o ilegible da «—» | null, undefined, '', 'x' | `fecha.spec.ts` → PASS | HECHO |
| H1.S1.M2 | `ap-fecha` lo dice al lector de pantalla y admite otra palabra | texto oculto y axe limpio | `fecha.spec.ts` → PASS | HECHO |
| H1.S1.M3 | (Encontrada en el camino) un día sin hora no se corre | '2027-05-10' → 10 may | `fecha.spec.ts` → PASS | HECHO |
| H1.S1.M4 | Revisar los usos: cuáles necesitan otra palabra | tabla en el REPORTE | REPORTE | HECHO |
| H1.S1.M5 | (Encontrada en el camino) una factura no está vencida el día que vence, en hora de La Paz | 23:59 no, 00:00 sí | `cu103-facturas.spec.ts` → PASS | HECHO |
