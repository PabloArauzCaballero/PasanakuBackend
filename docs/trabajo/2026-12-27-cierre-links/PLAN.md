# Plan — Cierre de links, errores/latencia y anuncios

- Fecha: 2026-12-27 · Repo: PasanakuBackend · Rama: `claude/f1-cierre-links-20261227` (desde la tanda cuatro)
- Predecesores: planes E9, E10 y E8 del 2026-12-25. El CA detallado de cada tarea es el de su plan de origen.
- Resultado observable: los enlaces tienen página pública, estadísticas y abren la app; los pendientes trabados se ven y se reprocesan; una factura de publicidad sin cobrar se puede corregir.
- Kill-test: publicar una página, abrirla sin sesión y ver sumar la vista.

## Alcance
- IN: las filas de PENDIENTES.txt (21 por hacer y 2 descartadas) de `25-e9-*`, `25-e10-*` y `25-e8-*`, más la unión de E9 H1 (PR #985), de la que dependen.
- OUT: PR de Pablo, dependabot, #972, `dev`, `test`, `main`.
- Ambigüedades: dominio de enlaces, Team ID de Apple y huella de firma de producción quedan como configuración (dueño).

## H0 — Base
**CA:** el enlace corto (E9 H1) está en la rama y sus pruebas pasan. **DoD:** pruebas de `publicidad`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Unir `claude/e9-motor-links-20261225` y regenerar | sin conflictos ni deriva | `scripts/regenerar.sh`, `verificar_boveda.py` | HECHO |
| H0.S1.M2 | Comprobar la unión | suites de `publicidad` en verde | `./gradlew :servicios:publicidad:test :servicios:publicidad:webTest :servicios:publicidad:integrationTest` | HECHO |

## Trabajo (CA y DoD en el plan de origen; estado aquí)
**CA:** el de cada plan de origen. **DoD:** su comando. **Estado:** A MEDIAS (ver filas)

| ID | Origen | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | E9 H2.S1.M1 | Modelo de página y versión inmutable | editar una versión se rechaza | `integrationTest --tests '*CU186*'` | HECHO: `bc51bcc18b`, `CU186Test` |
| H1.S1.M2 | E9 H2.S1.M2 | Borrador, publicar, restaurar, aprobación | destino fuera de lista espera a otra persona | `integrationTest --tests '*CU186*'` | HECHO: `bc51bcc18b`, `CU186Test` |
| H1.S1.M3 | E9 H2.S1.M3 | Editor y vista previa | mismo componente que el público | pruebas del backoffice | HECHO: `9f47ac061f`, `ficha-de-pagina.spec.ts` (mismo componente que la página pública) |
| H1.S1.M4 | E9 H2.S1.M4 | Página pública en `apps/web` | un `<script>` en un título se ve como texto | vitest de `apps/web` | HECHO: `3425ea72bb`, `pagina-de-enlaces.spec.ts` y `web-pagina-de-enlaces.e2e.ts` |
| H1.S2.M1 | E9 H3.S1.M1 | Contador diario atómico | 50 aperturas suman 50 | `integrationTest --tests '*CU187*'` | HECHO: `d19d95f23f`, `CU187Test` |
| H1.S2.M2 | E9 H3.S1.M2 | Bots aparte y sin IP | la tabla no tiene IP ni agente | `integrationTest --tests '*CU187*'` | HECHO: `d19d95f23f`, `CU187Test` |
| H1.S2.M3 | E9 H3.S1.M3 | Contar no frena la redirección | con el contador caído redirige | `webTest` | HECHO: `d19d95f23f`, `ContadorDeAperturasTest` y `AperturasDeEnlaceWebTest` |
| H1.S2.M4 | E9 H3.S1.M4 | Pantalla de estadísticas | dice «aperturas» | pruebas del backoffice y capturas | HECHO: `352e4bbcb8`, `ficha-de-pagina.spec.ts`, `enlaces.a11y.spec.ts` y capturas |
| H1.S3.M1 | E9 H4.S1.M1 | Android e iPhone declaran `/e/` y `/q/` | dominio variable | `flutter test` | HECHO contra doble (regla 65): contrato de asociación de iOS en sus tres niveles, aceptado, límite e inválido (`asociacion_ios_doble_test.dart`, `probar-nginx.sh`). Pendiente con iPhone real: el dueño firma con `RunnerConEnlaces.entitlements` desde su cuenta de Apple |
| H1.S3.M2 | E9 H4.S1.M2 | Archivos de asociación por configuración | sin Team ID, 404 | nginx real | HECHO: `2eb2b05e99`, `probar-nginx.sh`. Los valores de producción (Team ID, huella, dominio) los pone el dueño |
| H1.S3.M3 | E9 H4.S1.M3 | La app resuelve el código | propio abre pantalla; ajeno, navegador | `flutter test` | HECHO: `8e05434f17`, `flutter test test/enlaces` |
| H1.S3.M4 | E9 H4.S1.M4 | Sin la app: web o tienda | sin tienda configurada va a la web | `integrationTest --tests '*CU188*'` | HECHO: `d19d95f23f`, casos `cu188_*` de `CU187Test` |
| H2.S1.M1 | E10 H1.S2.M1 | App web sin fuentes sobrantes | primer cuadro idéntico | build real y comparación | HECHO: `d9cd01a8b0`, `2026-12-27-cierre-links/evidencia/e10-h1-s2-app-web.txt` |
| H2.S1.M2 | E10 H1.S2.M2 | Brotli y huella en la app web | segunda visita con un pedido propio | medición | HECHO: `d9cd01a8b0`, misma evidencia (segunda visita: 3 pedidos, los 3 en 304) |
| H2.S2.M1 | E10 H4.S1.M1 | Lista de colas muertas y fallidos sin cuerpo | cada pendiente con motivo | prueba con Kafka | A MEDIAS. **Anda:** la cola muerta se lista con su motivo, sin cuerpo (`a27ae66ba5`, `CU191Test`). **No anda:** los envíos fallidos del outbox solo se cuentan por servicio, no se listan uno por uno. **Falta:** que cada servicio exponga sus fallidos por su API (o que se autorice en un ADR la lectura entre esquemas) y probarlo con un envío que falle contra Kafka. **Dónde quedó:** hay un intento rechazado en la rama `claude/f1-erp-cierre-20261230` (`8685db2bbf`): leía los outbox ajenos con `svc_auditoria`, que ADR-017 y ADR-031 no cubren; no está en `dev` |
| H2.S2.M2 | E10 H4.S1.M2 | Reproceso con permiso, motivo y rastro | dos pedidos, un efecto | prueba con Kafka | HECHO: `a27ae66ba5`, `CU191Test` |
| H2.S2.M3 | E10 H4.S1.M3 | Pantalla | cuatro estados y confirmación | pruebas y capturas | HECHO: `08e8c2e1d1`, `pantalla-colas-muertas.spec.ts` (con axe) y capturas |
| H2.S3.M1 | E10 H5.S1.M1 | Medir primer pedido con `minimum-idle` 0 y 1 | tabla p50/p95 | script | HECHO: `392c8c5108`, `evidencia/e10-h5.txt` |
| H2.S3.M2 | E10 H5.S1.M2 | Aplicar lo medido | no supera `max_connections` | cuenta | HECHO: `392c8c5108`, `evidencia/e10-h5.txt` |
| H2.S3.M3 | E10 H5.S1.M3 | Qué lectura pública justifica caché | candidatas medidas | informe | HECHO: «ninguna», con el número en `evidencia/e10-h5.txt` |
| H3.S1.M1 | E8 H3.S1.M7 | Corregir factura de publicidad no cobrada | la original no cambia; dos personas | `integrationTest --tests '*CorreccionDeFactura*'` | HECHO: `57c80f9787` y `9f47ac061f`, `CU114CorreccionDeFacturaTest` |

`H2.S3.M1` y `M2` de E8 aparecen en PENDIENTES por cómo se parte la tabla: en su plan están DESCARTADO (pasaron a E5 y E12).

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Base 1.969 commits adelante de E9 | errores de unión | regenerar y correr las suites |

## H4 — Octava: cerrar los seis puntos de publicidad (retomado 2026-12-29)
**CA:** dado el commit `6e55b814a4` (escrito sin verificar), cuando se corren sus pruebas sobre la séptima final, entonces cada
punto tiene una prueba nombrada y un resultado literal. **DoD:** `testClasses`, `spotlessCheck`, `testBarrido`, `contractTest`,
`test`/`webTest`/`integrationTest` de `publicidad`, `erp`, `auditoria` y mensajería, y `scripts/verificar_*.py`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Unir la séptima final `7831a185d` | sin choques | `git merge` | HECHO: `37118af7c` |
| H4.S1.M2 | P1 · anular el último cobro reabre la corrección | la factura vuelve a admitirla | `CU104CorreccionDePublicidadTest`, `CU114CondicionesDeCorreccionTest`, `CU114AvisosDeErpKafkaTest` | HECHO (2026-12-30): incluido el caso con Kafka real (`CU114AvisosDeErpKafkaTest` 3/3); `evidencia/h4-20261230.txt` |
| H4.S1.M3 | P2 · comprobante fiscal (AP-CU114-19) | se rechaza | `CU114CondicionesDeCorreccionTest` | HECHO |
| H4.S1.M4 | P3 · ALR-83 contada en el broker | suena hasta que se atiende | `MedidorDeColasMuertasTest`, `ensayo_metricas.py`, `contractTest` | HECHO |
| H4.S1.M5 | P4 · ALR-84 correcciones sin confirmar | la métrica sale de la base | `CU114CondicionesDeCorreccionTest`, `ensayo_metricas.py` | HECHO |
| H4.S1.M6 | P5 · nota sobre cuenta ya anulada | atendida sin efecto | `CU104CorreccionDePublicidadTest` | HECHO |
| H4.S1.M7 | P6 · contrato del aviso nuevo (pacto y esquema) | el consumidor cumple el pacto | `CU114AvisosDeErpKafkaTest`, `contractTest` | HECHO (2026-12-30): el consumidor cumple el pacto contra Kafka real; `evidencia/h4-20261230.txt` |
| H4.S2.M1 | Incidentes: evaluar el parche | aplica limpio o queda escrito qué falta | `git apply --check` | HECHO: no aplica (ver reporte) |

| H4.S2.M2 | Aplicar incidentes resolviendo los conflictos | sus pruebas dirigidas pasan | `cumplimiento` test/webTest/integrationTest, `ng test` de cumplimiento | HECHO (2026-12-30): `cumplimiento`, backoffice y las pruebas de repositorio y Kafka de `notificaciones`; `evidencia/h4-20261230.txt` |
| H4.S1.M8 | Reintento de compra igual fuera de UTC (CU-139) | el segundo pedido es igual al primero | `CU139ConfirmacionDeCompraTest` | HECHO |

El commit original no enumera «seis»: nombra cinco (P1–P5). P6 es la lectura de esta sesión, a confirmar con quien lo pidió.
