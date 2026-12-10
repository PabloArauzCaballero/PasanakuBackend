# Plan — dec7 atlas: filas abiertas de alta-atlas, campaña, dec4 y dec5

- Fecha: 2026-12-10 · Repos afectados: este (solo docs/evidencia) · Predecesor: `2026-12-10-dec5-atlas`
- Resultado observable: cada fila abierta queda HECHO contra doble declarado, o abierta con causa de dispositivo/entorno demostrada.
- Kill-test: `flutter test` de las suites del alta sin el cliente OpenAPI generado.

## Alcance
- IN: H10.S2.M4, H10.S2.M2, H6.S3.M8, H2.S2.M2 (recorrido-real-local), H3.S3.M1.
- OUT: teléfono real, TEST/producción, merge, despliegues, cambios de producto.
- Ambigüedades: candado en arranque en frío web. Supuesto (opción recomendada): la web NO bloquea al arrancar (no hay biometría; el código ya lo hace). A confirmar con Pablo.

## H1 — Cierre de filas
**CA:** Dado el estado de dec5, cuando se corren las suites con dobles, entonces cada fila cambia de estado solo con salida pegada.
**DoD:** `evidencia/alta-dobles-flutter.txt`.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Flutter 3.44.8 y tokens generados | `flutter --version` = 3.44.8 | salida | HECHO |
| H1.S1.M2 | H10.S2.M4 candado contra doble (correcto/límite web/inválido) + decisión web | 9/9 control_de_bloqueo | `evidencia/alta-dobles-flutter.txt` | HECHO (contra doble) |
| H1.S1.M3 | H10.S2.M2 alta: pose y componentes de fase contra doble | 61/61 | `evidencia/alta-dobles-flutter.txt` | A MEDIAS |
| H1.S1.M4 | H6.S3.M8 rendimiento / H2.S2.M2 recorrido / H3.S3.M1 kyc | — | — | A MEDIAS |
