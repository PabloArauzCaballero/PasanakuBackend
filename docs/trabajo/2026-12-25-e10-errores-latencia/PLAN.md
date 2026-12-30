# Plan — Errores de los clientes, pendientes y latencia (E10)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-25-brechas-experiencia` (O-1, O-5, V-2, V-3, V-4)
- Rama: `claude/e10-errores-latencia-20261225` · Números: ADR-090, CU-189 a 191 · Revisa: R3
- Resultado observable: la segunda visita a la app web y a las webs no vuelve a preguntar por los archivos que no cambiaron, y tras un despliegue nadie queda con la versión vieja; un operador ve en el backoffice qué errores tuvo la gente (cuántas veces, en cuántas sesiones, desde qué versión) y qué quedó trabado, y puede reprocesarlo sin duplicar el efecto.
- Kill-test: abrir la app web dos veces y contar pedidos a nuestro servidor; provocar un error en el backoffice y buscarlo en Sistemas › Errores.

## Hechos
- `apps/movil/docker/nginx.conf`, `apps/backoffice/docker/nginx*.conf`: `Cache-Control: no-cache` para todo y sin compresión propia. Flutter no pone huella en ningún nombre; Angular sí en `*-HASH.js|css`.
- `apps/web/src/server.ts`: `express.static` con `maxAge: '1y'` para TODO, también lo que no lleva huella (imágenes, `robots.txt`): riesgo inverso, versión vieja un año.
- Ningún cliente tiene un manejador global de errores que envíe algo (búsqueda de `ErrorHandler`, `FlutterError.onError`, `runZonedGuarded`).
- Dueño de lo operativo de la plataforma: `servicios/auditoria` (`/plataforma`, `incidente_operativo`, `OutboxPorServicio`).
- `plataforma/comun-mensajeria` ya tiene `Relevo`, `ReprocesoDeColaMuerta` (acotado, por arranque) y consumidores idempotentes por `event_id`. `auditoria` no puede leer el esquema de otro servicio (regla 98.1).
- `generar_compose.py` fija en TEST `HIKARI_MINIMUM_IDLE: 0`: cada servicio en reposo se queda sin conexiones. El archivo es de E6.

## Alcance
- IN: nginx de `apps/movil` y `apps/backoffice`, estáticos de `apps/web`, arranque de la app web; captura en app, web y backoffice; recepción y agrupado en `auditoria`; `rutas/sistemas/errores`, `outbox`, `incidentes`; reproceso; medición de conexiones y caché.
- OUT: Grafana, alertas y `generar_compose.py` (E6) · `nucleo/menu.ts` y el bloque WebSocket (E5) · `lib/navegacion` y la carga del inicio (E2) · `apps/portal-socios` (E3) · `test`, `main` y el servidor de TEST.
- Ambigüedades: cuánto se conservan los errores (supuesto a declarar en el ADR-090; confirma el usuario) · quién puede reprocesar (supuesto en CU-191; confirma el usuario).

## H1 — La segunda visita no vuelve a bajar ni a preguntar (PR 1)
**CA:** Dado alguien que ya abrió la app o el backoffice, cuando vuelve a entrar, entonces solo se pregunta por lo que decide la versión; y dado un despliegue nuevo, cuando recarga, entonces corre la versión nueva.
**DoD:** antes y después medidos con el build real servido por nginx y Chromium; despliegue simulado A→B; `nginx -t`; cabeceras de seguridad intactas.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Medir el antes del backoffice | Hay pedidos, bytes y tiempo de las dos visitas | `medir-carga.mjs` → `evidencia/h1-antes-despues-backoffice.txt` | HECHO |
| H1.S1.M2 | Backoffice: huella → un año e `immutable`; el resto → `no-cache`; huella inexistente → 404 sin guardar | Las cabeceras son esas en las dos conf | `probar-nginx.sh` → `evidencia/h1-nginx.txt` | HECHO |
| H1.S1.M3 | Compresión en los nginx del backoffice | `Content-Encoding: gzip` en el código | `probar-nginx.sh` | HECHO |
| H1.S1.M4 | Sitio público: un año solo a lo que lleva huella, y huella para las fuentes | `robots.txt` y páginas se revalidan; código y fuentes no | `evidencia/h1-sitio.txt` | HECHO |
| H1.S1.M5 | Pestaña abierta durante un despliegue: recarga una sola vez en la sección pedida | Navegar tras el despliegue abre la versión nueva | `probar-despliegue.mjs` → `evidencia/h1-despliegue.txt` | HECHO |
| H1.S1.M6 | Medir el después del backoffice | Tabla antes/después | `medir-carga.mjs` | HECHO |
| H1.S1.M7 | Observación P2 de R3 en #984: sin conexión, abrir una sección avisa y ofrece reintentar | No se cae en la página de error del navegador | Chromium sin conexión → `evidencia/h2-clientes-web.txt` | HECHO |
| H1.S2.M1 | App web: sacar las fuentes que nadie usa (2,3 MB comprimidos) | El primer cuadro es idéntico y no se bajan | build real + comparación de capturas | HECHO: `d9cd01a8b0`, `2026-12-27-cierre-links/evidencia/e10-h1-s2-app-web.txt` |
| H1.S2.M2 | App web: brotli precompilado y huella para assets y arranque | Segunda visita con un solo pedido propio | build real + medición | HECHO: `d9cd01a8b0`, misma evidencia (segunda visita: 3 pedidos, los 3 en 304) |

> H1.S2 va en otro PR, sobre el #980 de E2, que ya puso la huella de `main.dart.js` y el WebSocket en ese nginx. Hay un
> prototipo medido en local (ver REPORTE); no se sube acá para no pisarla. Cambio del plan original: antes H1.S1 incluía la app.

## H2 — Los errores de los clientes llegan (PR 2)
**CA:** Dado un error en la app, la web o el backoffice, cuando ocurre, entonces queda registrado con pantalla, versión, plataforma y `correlationId`, sin datos personales, y la app sigue igual aunque el registro falle.
**DoD:** suite de `auditoria` con `svc_auditoria`; pruebas de cada cliente; ADR-090 y CU-189.
**Estado:** HECHO en local, sin subir

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | ADR-090 y CU-189, con el estándar investigado | Están y pasa el verificador de la bóveda | `scripts/verificar_boveda.py` | HECHO |
| H2.S1.M2 | Tablas de grupo y ocurrencia, permisos y retención | El esquema aplica en limpio y dos veces | `aplicar.sql` + `prueba_humo.sql` | HECHO |
| H2.S1.M3 | Contrato de recepción con lista blanca y tope de tamaño | Un campo de más da 400 y uno grande 413 | pruebas web | HECHO |
| H2.S1.M4 | Limpieza en el servidor: correos, números largos, tokens, importes, URL con datos | Ninguno sobrevive en la base | prueba con casos hostiles | HECHO |
| H2.S1.M5 | Agrupado por huella y tope de frecuencia | 1.000 iguales = 1 grupo, y la tabla no crece sin límite | prueba concurrente | HECHO |
| H2.S2.M1 | Captura en backoffice y sitio | Un error provocado llega; con el servidor caído la pantalla sigue | Vitest + Chromium | HECHO |
| H2.S2.M2 | Captura en la app | Ídem en Flutter | `flutter test` | HECHO |
| H2.S2.M3 | Métricas de errores para el tablero de E6 | Nombres y etiquetas entregados por mensaje | `curl` a métricas | HECHO |

## H3 — Errores agrupados en el backoffice (PR 3)
**CA:** Dado un operador con permiso, cuando abre Sistemas › Errores, entonces ve cada grupo con veces, sesiones, versiones y estado, y puede cambiar el estado; un error resuelto que vuelve en una versión posterior figura como reapareció.
**DoD:** suite, matriz de permisos, capturas en tres anchos y dos temas miradas. CU-190.
**Estado:** HECHO en local, sin subir

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Lectura paginada, ficha y cambio de estado con rastro | Sin permiso 403; dos a la vez: uno 409 | suite de `auditoria` | HECHO |
| H3.S1.M2 | Reapareció | Resuelto + ocurrencia nueva posterior = `REAPARECIO` | prueba | HECHO |
| H3.S1.M3 | Pantalla con sus cuatro estados | Carga, datos, vacío y error | Vitest + axe + capturas | HECHO |

### H3.S2 — Lo que pidió R3 al aprobar #995
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Un solo emisor no deja ciego el registro, y lo descartado se ve | Tope por IP menor que el total; aviso en pantalla | gateway y suites | HECHO |
| H3.S2.M2 | «Reapareció» no depende del detalle por sesión | Con el detalle lleno o borrado, una versión conocida no reabre | `CU189Test` | HECHO |

## H4 — Bandeja única de pendientes (PR 4)
**CA:** Dado un mensaje fallido o una cola trabada, cuando un operador con permiso lo reprocesa con un motivo, entonces se procesa una vez, queda quién y por qué, y repetirlo no duplica el efecto.
**DoD:** prueba con Kafka real de doble reproceso; matriz de permisos; capturas. CU-191.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Lista de colas muertas y fallidos con motivo en palabras, sin cuerpo del mensaje | Aparece cada pendiente con su motivo | prueba con Kafka | A MEDIAS. **Anda:** la cola muerta se lista con su motivo, sin cuerpo (`a27ae66ba5`, `CU191Test`). **No anda:** los envíos fallidos del outbox solo se cuentan por servicio, no se listan uno por uno. **Falta:** que cada servicio exponga sus fallidos por su API (o que se autorice en un ADR la lectura entre esquemas) y probarlo con un envío que falle contra Kafka. **Dónde quedó:** hay un intento rechazado en la rama `claude/f1-erp-cierre-20261230` (`8685db2bbf`): leía los outbox ajenos con `svc_auditoria`, que ADR-017 y ADR-031 no cubren; no está en `dev` |
| H4.S1.M2 | Reproceso con permiso, motivo y rastro | Dos pedidos iguales = un efecto | prueba con Kafka | HECHO: `a27ae66ba5`, `CU191Test` |
| H4.S1.M3 | Pantalla | Cuatro estados y confirmación | Vitest + axe + capturas | HECHO: `08e8c2e1d1`, `pantalla-colas-muertas.spec.ts` (con axe) y capturas |

## H5 — Servidor (PR 5)
**CA:** Dado un servicio en reposo, cuando llega el primer pedido, entonces no paga abrir la conexión a la base; y ninguna respuesta privada ni saldo se guarda en caché.
**DoD:** antes y después medidos contra PgBouncer.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Medir el primer pedido con `minimum-idle` 0 y con 1 | Tabla con p50/p95 y conexiones totales | script de medición | HECHO: `392c8c5108`, `evidencia/e10-h5.txt` |
| H5.S1.M2 | Aplicar lo medido (el compose lo cambia E6) | El total no supera lo que admite la base | cuenta contra `max_connections` | HECHO: `392c8c5108`, `evidencia/e10-h5.txt` |
| H5.S1.M3 | Buscar qué lectura pública justifica caché | Cada candidata medida, o «ninguna» con el número | informe | HECHO: «ninguna», con el número en `evidencia/e10-h5.txt` |

## H6 — Una prueba de recargas que falla a veces (pedido de la orquestadora)
**CA:** Dada una falla intermitente en carga de saldo, cuando se investiga, entonces se sabe si es la prueba o el producto.
**DoD:** caso mínimo que da siempre lo mismo y repeticiones con y sin la causa.
**Estado:** HECHO

### H6.S1 — Causa y clase
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Reproducir la falla y demostrar la causa | Misma línea y mensaje; sin la causa, cero | `integrationTest` repetido → `evidencia/cu10-consulta-intermitente.txt` | HECHO |
| H6.S1.M2 | Comprobar dev con el contexto vivo y con carga | 0 rojas | ídem | HECHO |
| H6.S1.M3 | Apagar los trabajos programados en las pruebas de los demás servicios (pedido de la orquestadora) | No quedan registrados; las suites siguen en verde y sin tocar una prueba | sonda en `ArranqueTest` y suites → misma evidencia | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un `immutable` sobre un 404 o sobre `index.html` | Alguien queda con la versión vieja un año | La cabecera depende del estado de la respuesta y de la huella; hay prueba de despliegue A→B |
| La recepción de errores abierta se usa para llenar la base | Disco y costo | Topes por origen, por grupo y por tamaño; se cuenta en vez de guardar |
| Un error lleva datos de la persona en su texto | Fuga | Limpieza en el cliente y otra vez en el servidor; no se guarda texto libre |
| E5 y E6 tocan los mismos archivos | Conflictos | Partir de su versión y pedir el cambio a la dueña |
