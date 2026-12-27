# Plan — Cierre de links, errores/latencia y anuncios

- Fecha: 2026-12-27 · Repo: PasanakuBackend · Rama: `claude/f1-cierre-links-20261227` (desde la tanda cuatro)
- Predecesores: planes E9, E10 y E8 del 2026-12-25. El CA detallado de cada tarea es el de su plan de origen.
- Resultado observable: los enlaces tienen página pública, estadísticas y abren la app; los pendientes trabados se ven y se reprocesan; una factura de publicidad sin cobrar se puede corregir.
- Kill-test: publicar una página, abrirla sin sesión y ver sumar la vista.

## Alcance
- IN: las 19 filas de PENDIENTES.txt de `25-e9-*`, `25-e10-*` y `25-e8-*`, más la unión de E9 H1 (PR #985), de la que dependen.
- OUT: PR de Pablo, dependabot, #972, `dev`, `test`, `main`.
- Ambigüedades: dominio de enlaces, Team ID de Apple y huella de firma de producción quedan como configuración (dueño).

## H0 — Base
**CA:** el enlace corto (E9 H1) está en la rama y sus pruebas pasan. **DoD:** pruebas de `publicidad`. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Unir `claude/e9-motor-links-20261225` y regenerar | sin conflictos ni deriva | `scripts/regenerar.sh`, `verificar_boveda.py` | HECHO |
| H0.S1.M2 | Comprobar la unión | suites de `publicidad` en verde | `./gradlew :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest` | EN CURSO |

## Trabajo (CA y DoD en el plan de origen; estado aquí)
**CA:** el de cada plan de origen. **DoD:** su comando. **Estado:** EN CURSO

| ID | Origen | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | E9 H2.S1.M1 | Modelo de página y versión inmutable | editar una versión se rechaza | `integrationTest --tests '*CU186*'` | TODO |
| H1.S1.M2 | E9 H2.S1.M2 | Borrador, publicar, restaurar, aprobación | destino fuera de lista espera a otra persona | `integrationTest --tests '*CU186*'` | TODO |
| H1.S1.M3 | E9 H2.S1.M3 | Editor y vista previa | mismo componente que el público | pruebas del backoffice | TODO |
| H1.S1.M4 | E9 H2.S1.M4 | Página pública en `apps/web` | un `<script>` en un título se ve como texto | vitest de `apps/web` | TODO |
| H1.S2.M1 | E9 H3.S1.M1 | Contador diario atómico | 50 aperturas suman 50 | `integrationTest --tests '*CU187*'` | TODO |
| H1.S2.M2 | E9 H3.S1.M2 | Bots aparte y sin IP | la tabla no tiene IP ni agente | `integrationTest --tests '*CU187*'` | TODO |
| H1.S2.M3 | E9 H3.S1.M3 | Contar no frena la redirección | con el contador caído redirige | `webTest` | TODO |
| H1.S2.M4 | E9 H3.S1.M4 | Pantalla de estadísticas | dice «aperturas» | pruebas del backoffice y capturas | TODO |
| H1.S3.M1 | E9 H4.S1.M1 | Android e iPhone declaran `/e/` y `/q/` | dominio variable | `flutter test` | TODO |
| H1.S3.M2 | E9 H4.S1.M2 | Archivos de asociación por configuración | sin Team ID, 404 | nginx real | TODO |
| H1.S3.M3 | E9 H4.S1.M3 | La app resuelve el código | propio abre pantalla; ajeno, navegador | `flutter test` | TODO |
| H1.S3.M4 | E9 H4.S1.M4 | Sin la app: web o tienda | sin tienda configurada va a la web | `integrationTest --tests '*CU188*'` | TODO |
| H2.S1.M1 | E10 H1.S2.M1 | App web sin fuentes sobrantes | primer cuadro idéntico | build real y comparación | TODO |
| H2.S1.M2 | E10 H1.S2.M2 | Brotli y huella en la app web | segunda visita con un pedido propio | medición | TODO |
| H2.S2.M1 | E10 H4.S1.M1 | Lista de colas muertas y fallidos sin cuerpo | cada pendiente con motivo | prueba con Kafka | TODO |
| H2.S2.M2 | E10 H4.S1.M2 | Reproceso con permiso, motivo y rastro | dos pedidos, un efecto | prueba con Kafka | TODO |
| H2.S2.M3 | E10 H4.S1.M3 | Pantalla | cuatro estados y confirmación | pruebas y capturas | TODO |
| H2.S3.M1 | E10 H5.S1.M1 | Medir primer pedido con `minimum-idle` 0 y 1 | tabla p50/p95 | script | TODO |
| H2.S3.M2 | E10 H5.S1.M2 | Aplicar lo medido | no supera `max_connections` | cuenta | TODO |
| H2.S3.M3 | E10 H5.S1.M3 | Qué lectura pública justifica caché | candidatas medidas | informe | TODO |
| H3.S1.M1 | E8 H3.S1.M7 | Corregir factura de publicidad no cobrada | la original no cambia; dos personas | `integrationTest --tests '*CorreccionDeFactura*'` | TODO |

`H2.S3.M1` y `M2` de E8 aparecen en PENDIENTES por cómo se parte la tabla: en su plan están DESCARTADO (pasaron a E5 y E12).

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Base 1.969 commits adelante de E9 | errores de unión | regenerar y correr las suites |
