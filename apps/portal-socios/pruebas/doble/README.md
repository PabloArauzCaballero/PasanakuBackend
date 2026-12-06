# Doble declarado del contrato (regla 65)

**Datos SINTÉTICOS.** Ninguna razón social, nombre, correo ni importe es real. Estos objetos cumplen los esquemas de
`publicidad.yaml` 1.4.0, `nucleo-financiero.yaml` 1.10.0 e `identidad.yaml` 1.3.0 (tipados contra los clientes
generados de `clientes/angular/*`) y reemplazan al backend de la Ola 2 mientras L1–L3 no estén en TEST.

Cada operación tiene sus tres niveles:

- **correcto** — la respuesta 2xx con datos (`*.ok`).
- **límite** — colección vacía, saldo en cero, un solo elemento, `retirosHabilitados = false`, rango sin reseñas.
- **inválido** — el cuerpo de error del contrato (`{ codigo, mensaje, trazaId }`) con su estado HTTP, y el 501 de hoy.

Los usan las pruebas de componente (`src/**/*.spec.ts`, por `HttpTestingController`) y el E2E (`e2e/`, por
`page.route` sobre el simulado `yarn dev:mock`). **Lo verificado contra este doble no es la integración real**: queda
pendiente contra TEST cuando L1–L3 publiquen (ver `docs/trabajo/2026-12-05-marketplace-socios/OLA-2/L4/REPORTE.md`).
