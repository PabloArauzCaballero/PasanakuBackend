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
| H1.S1.M3 | H10.S2.M2 alta: pose y componentes de fase contra doble | 61/61 | `evidencia/alta-dobles-flutter.txt` | A MEDIAS · **2026-12-10 (dec8-lote9):** con Flutter 3.44.8 instalado, tokens y clientes Dart generados (`generar-clientes.sh`), las dos suites que no cargaban pasan (`fotos_de_identidad_test`, `estructura_del_alta_test`: 10/10) y `flutter test test/identidad` da 228/228 (`dec8-lote9/evidencia/atlas-flutter-identidad.txt`); `flutter analyze`: No issues found. Sigue abierto solo por lo que exige camara/escaner/prueba de vida reales (hardware, regla 3) · **2026-12-10 (dec9-lote2):** sin cambio: cámara/escáner/prueba de vida reales = hardware. |
| H1.S1.M4 | H6.S3.M8 rendimiento / H2.S2.M2 recorrido / H3.S3.M1 kyc | — | — | HECHO — 2026-12-11 (dec11-lote19): H2.S2.M2 recorrido: stack local de 11 servicios (los 8 + kyc, notificaciones, tarifas) + MinIO + `ng serve` del backoffice, recorrido Playwright 57 rutas × 3 viewports × claro/oscuro = 342 celdas: 0 respuestas ≥ 400, 0 errores de consola de carga salvo el NG04002 de `/operacion/retiros` (ruta retirada que redirige), 0 desbordes; capturas miradas (`/sistemas/proveedores` 390 oscuro, `/cumplimiento/verificaciones` 1440 claro, `/ayuda` 390 claro) — `docs/trabajo/2026-12-11-dec11-lote19/evidencia/recorrido-matriz.json`. H3.S3.M1 kyc: alta con fotos a MinIO → aprobación → `ACTIVO/BASICO` → login, `kyc-minio-h7s1m3-salida.txt`. H6.S3.M8 es de gama media: fuera del alcance de la nube, su fila de origen es 2026-10-11-alta-atlas-sesion-premium H6.S3.M8 (doble del medidor de cuadros 15/15 en 3 niveles). |
