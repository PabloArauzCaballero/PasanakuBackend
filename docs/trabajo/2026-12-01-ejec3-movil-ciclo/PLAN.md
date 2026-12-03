# Plan — EJEC-3: la app móvil recorre el ciclo central del MVP

- Fecha: 2026-12-01 · Repos afectados: PasanakuBackend (solo `apps/movil/**`, `clientes/dart/**`, esta carpeta)
- Rama: `claude/mvp-ejec3-movil-ciclo` (base `dev` @ da44e755) · Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu
- Predecesor: `2026-10-30-arenas-e-inicio-75` (H3.S2.M1 quedó TODO)
- Resultado observable: una persona beneficiaria abre «Cobrar mi turno» desde su grupo, registra y verifica su cuenta
  bancaria destino (con la ventana de enfriamiento explicada), y ve su entrega con el detalle línea por línea y su
  estado; el organizador ve «esperando la primera cuota» con el sorteo bloqueado y el motivo; y el ciclo 1–6 se
  recorre en Flutter web contra el stack local.
- Kill-test: buscar «Cobrar mi turno» en `apps/movil/lib` → si no hay pantalla ni llamada a `/cuentas-bancarias`,
  M-01 no está hecho.

## Alcance
- IN: `apps/movil/lib/**`, `apps/movil/test/**`, `apps/movil/integration_test/entrega_test.dart`, `clientes/dart/**`
  (regenerados), `docs/trabajo/2026-12-01-ejec3-movil-ciclo/**` (plan, reporte, evidencia, receta del stack).
- OUT: `servicios/**` (EJEC-1/2), `apps/backoffice/**` (EJEC-4), `despliegue/**`, `sql/**`. Un bug de backend se
  registra con reproducción y se sigue contra un doble.
- Ambigüedades registradas:
  1. **No existe lectura de la entrega ni de las cuentas del beneficiario** en `entregas.yaml` v2.2.0 (solo
     `registrarCuentaDestino`, `verificarCuentaDestino`, `consultarDisponibilidad`, `designarCuentaPrincipal`, y las
     de operador). Supuesto: la app programa contra un **contrato de consumidor propuesto**
     (`GET /entregas/mias`, ver `evidencia/contrato-propuesto-entregas-mias.yaml`) detrás de un puerto, con un doble
     declarado en tres niveles (regla 65). Confirmar con EJEC-1/2 (dueños de `servicios/entregas`) y Pablo.
  2. `verificarCuentaDestino` recibe `metodo` libre (maxLength 20) sin catálogo; el único valor en el repo es
     `MICRODEPOSITO` (CuentasBancariasControllerWebTest:219), que la app NO hace. Supuesto: la app manda
     `DECLARACION_TITULAR` (lo que de verdad pasa: la persona declara que es suya). Confirmar con Pablo; riesgo
     anotado: el titular se auto-verifica.
  3. Estados de entrega que pidió la orquestadora (pendiente/autorizada/ejecutada/desembolsada) vs. la base
     (`entrega_fondo.estado`: PROGRAMADA, LISTA_PARA_ENTREGA, CONFIRMADA, AUTORIZADA, EN_PROCESO_DESEMBOLSO, ENTREGADA,
     BLOQUEADA_*, RECHAZADA_POR_BENEFICIARIO, ANULADA, REVERSADA). Supuesto: la app muestra la línea de tiempo
     «Programada → Autorizada → En desembolso → Entregada» agrupando los códigos reales; los bloqueos se muestran
     como aviso con motivo. Confirmar con Pablo.

## H0 — Entorno local
**CA:** Dado el contenedor de la nube, cuando se levanta el stack, entonces la base tiene esquema y semillas dev, los
servicios del ciclo responden y la app compila para web.
**DoD:** salidas pegadas en `evidencia/entorno-servicios.txt`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Infra base (postgres, pgbouncer, redis, kafka) | 4 contenedores healthy | `docker compose … up -d --wait` rc=0 | HECHO |
| H0.S1.M2 | Esquema + catálogos + semillas dev | ≥300 tablas | conteo `information_schema.tables` | HECHO |
| H0.S1.M3 | (M-06) QR_INTEROP activo en dev | `activo = t` | `select codigo, activo from aportes.proveedor_pago` | HECHO |
| H0.S1.M4 | Jars de los servicios del ciclo + gateway | 11 jars | `./gradlew …:bootJar` rc=0 | HECHO |
| H0.S1.M5 | Clientes Dart regenerados + baseline analyze | `No issues found!` | `dart analyze --fatal-infos` | HECHO |
| H0.S1.M6 | Servicios del ciclo arriba (jars en `eclipse-temurin:21-jre`, receta `evidencia/stack/override_jars.py`) | readiness UP | readiness por servicio | HECHO — evidencia/entorno-servicios.txt (10/10 + cumplimiento) |
| H0.S1.M8 | (descubierta) Tópicos de Kafka + cuentas de servicio (`aprovisionar_cuentas_servicio_test.sh`, secretos fuera del repo) | Sin 401 por lista de revocaciones; garantia arranca | llamada autenticada 200 | HECHO — 276 tópicos; ver REPORTE §Evidencia |
| H0.S1.M7 | App Flutter web compilada contra el gateway local | build web rc=0 | `flutter build web --profile --no-web-resources-cdn` | HECHO (desvío: proxy de mismo origen por CORS) |

## H2 — «Cobrar mi turno» (M-01, S1)
**CA:** Dado un integrante con turno, cuando entra a «Cobrar mi turno», entonces ve su cuenta destino (o el
formulario para registrarla), la ventana de enfriamiento con cuánto falta, y su entrega con bruto, cada deducción con
su descripción, neto y estado; los importes en decimal exacto con moneda; con estados de carga, vacío y error.
**DoD:** `flutter test test/pasanaku/cobrar_mi_turno_test.dart` verde (tres niveles del doble), `dart analyze
--fatal-infos`, lint del paquete, capturas 360/390/768/1280 × claro/oscuro miradas. **Estado:** HECHO contra doble; real A MEDIAS (H1.S1.M6)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Puerto `PuertoDelCobro` + adaptador real `CobroPorApi` (registrar, verificar, disponibilidad) | Llama a `DefaultApi` de entregas con el contrato real | `flutter test test/pasanaku/cobrar_mi_turno_test.dart` (grupo «adaptador real») | HECHO — evidencia/test-cobrar-mi-turno.txt |
| H2.S1.M2 | Lectura propuesta `GET /entregas/mi-cobro` + doble `CobroSimulado` | 3 niveles: correcto, límite (neto 0, sin deducciones, sin turno), inválido | mismo test (grupo «pantalla contra el doble») | HECHO — contra DOBLE |
| H2.S1.M3 | Pantalla «Cobrar mi turno»: entrega línea por línea + estado + 4 estados | Pozo, cada descuento y neto del servidor; sin float | test de widget | HECHO |
| H2.S1.M4 | Formulario de cuenta destino: error por campo, sin doble envío, datos preservados | 422 → mensaje en campo; botón bloqueado | test de widget («registrar y confirmar», «inválido: 422 AP-CU18-01») | HECHO |
| H2.S1.M5 | Ruta `/pasanaku/grupos/:grupoId/cobrar` + acceso desde el detalle del grupo | Botón visible para integrante del grupo | `flutter test test/pasanaku/detalle_del_grupo_test.dart` (grupo «acceso a cobrar mi turno») | HECHO — evidencia/test-detalle-del-grupo.txt |
| H2.S1.M6 | `integration_test/entrega_test.dart` alineado a los textos reales | Busca textos que existen | `dart analyze --fatal-infos` → No issues found | HECHO (no ejecutado: Patrol necesita dispositivo) |
| H2.S1.M7 | Capturas de «Cobrar mi turno» (4 anchos × 2 temas × datos/carga/vacío/error) | Miradas | `flutter test test/capturas/ejec3_capturas_test.dart --update-goldens` → +54 | HECHO — miradas en hojas de contacto |
| H2.S1.M8 | (descubierta) Sin la lectura propuesta (404 real) se avisa y se deja registrar la cuenta | Real: aviso + formulario; 422 AP-CU18-01 al campo | test «límite real» + recorrido real | HECHO |

## H3 — Esperando la primera cuota (M-04 = arenas H3.S2.M1)
**CA:** Dado un grupo CONFORMADO sin sorteo, cuando el organizador abre el detalle y faltan primeras cuotas, entonces
ve «Esperando la primera cuota: faltan N de M» y el botón de sorteo deshabilitado con el motivo; sin montos de otros.
**DoD:** `flutter test test/pasanaku/detalle_del_grupo_test.dart` verde. **Estado:** HECHO — posiblemente obsoleto: el orden deja de ser por sorteo (orquestadora 2026-12-01)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | ~~Proveedor sobre `aportes.consultarPrimeraCuota`~~ → `errorDelSorteo` conserva `detalle.cuposPendientes` de AP-CU60-11 | La app sabe qué cupos faltan | test de widget | HECHO — desvío: `consultarPrimeraCuota` exige `SERVICIO_GRUPOS` (AportesController:115) |
| H3.S1.M2 | La pantalla del sorteo muestra «Esperando la primera cuota: faltan N de M», quiénes, y el botón apagado con motivo | AP-CU60-11 → bloqueado; AP-CU60-12 → mensaje | `flutter test test/pasanaku/detalle_del_grupo_test.dart` (grupo «esperando la primera cuota») | HECHO |

## H4 — Matriz de capturas de `PantallaDelGrupo` (F-01)
**CA:** Existen y se miraron las capturas 360/768/1280 × claro/oscuro × datos/cargando/error. **DoD:** PNG +
índice en el reporte. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Harness de capturas de `PantallaDelGrupo` con doble de detalle | 18 PNG | `flutter test test/capturas/ejec3_capturas_test.dart` | HECHO — 18 PNG grupo-* miradas |

## H1 — Ciclo 1–6 en Flutter web contra el stack local
**CA:** Cada paso del ciclo se recorre en Chromium contra los servicios reales, o se declara contra doble con motivo.
**DoD:** capturas por paso + respuestas HTTP pegadas (sin PII). **Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Paso 1 alta/ingreso (+ KYC aprobado por API de backoffice) | Ingresa al inicio | captura + respuesta | HECHO (vuelta 8, por H1.S2.M3) — alta + 5 fotos en MinIO real + KYC aprobado + ingreso por la UI real (h1x-paso1.txt) |
| H1.S1.M2 | Paso 2 crear grupo | Grupo creado | captura + respuesta | HECHO con adaptador declarado (vuelta 8, por H1.S2.M4) — contrato y `POST /grupos` 202 desde la UI; el adaptador solo agrega `modalidadTurnos` (grupos 2.0.0 sin integrar) (h1x-paso2.txt) |
| H1.S1.M3 | Paso 3 unirse | Cupo ocupado | captura + respuesta | HECHO (vuelta 8, por H1.S2.M5) — enlace, pedidos, aceptación y firmas por la UI real, sin dobles (h1x-paso3.txt) |
| H1.S1.M4 | Paso 4 inicio (≥75 %) y sorteo | Turnos creados | captura + respuesta | DESCARTADO — orquestadora 2026-12-01: el orden ya no es por sorteo; se observó CONFORMADO real |
| H1.S1.M5 | Paso 5 aporte | Obligación pagada + asiento | captura + respuesta + consulta del mayor | HECHO (vuelta 9, por H1.S2.M6) — antes: PASS real con el código de la vuelta 1 (antes de UX-M-02); con el código actual el camino lee la cuota y no se recorrió contra el real (REV-3 R3-07a) → **HECHO en la vuelta 9 por H1.S2.M6** (h1x-paso5.txt) |
| H1.S1.M6 | Paso 6 cobrar mi turno | Cuenta registrada; entrega visible | captura | HECHO contra doble declarado en la lectura (vuelta 9, por H1.S2.M7) — antes: real: 404 de la lectura + 422 AP-CU18-01 en campo; camino feliz solo contra doble (semilla sin pimienta) → **registro real 201 en la vuelta 9 por H1.S2.M7**; la lectura sigue contra doble (h1x-paso6.txt) |

### H1.S2 — Vuelta 8 (EJEC-3x, nube, 2026-12-03): recorrido real de punta a punta, rama `claude/mvp-ejec3x-recorrido`
**CA:** Dado el stack real (15 servicios + gateway + nginx + base con semillas + MinIO real), cuando se recorre la app web
(Flutter web, Playwright/Chromium) paso por paso, entonces cada paso queda con captura + respuesta del servidor (sin PII)
y el aporte con consulta del mayor; lo que depende de la lectura de entrega se cierra contra doble declarado en 3 niveles.
**DoD:** archivos `evidencia/h1x-*` por fila. **Estado:** HECHO (vuelta 9) — todas las filas HECHO; dos contra doble/adaptador declarado (grupos 2.0.0 y `GET /entregas/mi-cobro` 2.4.0 sin integrar)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Entorno: MinIO real (compilado del código oficial vía proxy.golang.org; quay.io/Docker Hub/mirror.gcr.io sin la imagen) en lugar del doble s3mock, + stack con `despliegue/ensayos/ciclo_central_stack.sh` | 16/16 healthy, bucket `aportaya-archivos` en MinIO | `evidencia/h1x-entorno.txt` | HECHO — 16/16 healthy, nginx 200; MinIO real (fuente oficial vía proxy.golang.org) con `aportaya-archivos` versionado y privado; desvío: jars de entregas/grupos con su yaml previo a e41918a62 (h1x-entorno.txt) |
| H1.S2.M2 | App web compilada contra el stack (`flutter build web`) + arnés Playwright que escribe en el `<input>` de edición de Flutter | build rc=0; arnés escribe un texto completo | `evidencia/h1x-arnes.txt` | HECHO — build web rc=0; arnés con lectura del `<input>` y reintento; textos completos al servidor (h1x-arnes.txt) |
| H1.S2.M3 | Paso 1 alta + KYC por la UI real (OTP del buzón por el doble del guion existente) | persona nueva ingresa; KYC aprobado | capturas + `evidencia/h1x-paso1.txt` | HECHO — por la UI real: OTP 200, alta 202, 5 fotos 201 en MinIO real, KYC APROBADA por backoffice (participante 403), ingreso 200 con billetera; doble: solo el buzón (h1x-paso1.txt) |
| H1.S2.M3a | (descubierta, PRODUCT_BUG) En Flutter web la captura del KYC lee la foto con `dart:io File` (`captura_desde_archivo.dart:37`): `Unsupported operation` sin capturar → «Tomar foto»/«Elegir de la galería» quedan girando para siempre. Leer con `XFile` (como `cu02_subir_foto.dart`), vista previa y borrado sin `dart:io` en web | en Chromium la captura se acepta y vuelve a la lista | `flutter test --platform chrome test/web/captura_web_test.dart` rojo antes / verde después + `test/unidad/captura_desde_archivo_test.dart` | HECHO — rojo `+0 -3` (Unsupported _Namespace) → verde `+3: All tests passed!`; también `medir()` usaba `ImageDescriptor.width` (no existe en web); `test/identidad`+unidad `+148`, analyze No issues (h1x-paso1-m3a-captura-web.txt) |
| H1.S2.M3b | (descubierta, PRODUCT_BUG) Prueba de vida en web: `camara_en_vivo_plugin.dart` evaluaba `Platform.isIOS` al pedir detección → `Unsupported` → la cámara no arranca («Buscando tu cara…», «Tomar ahora» apagado). `formatoDelVideo` con `kIsWeb` → JPEG | en Chromium las 3 fotos de vida se toman | `flutter test --platform chrome test/web/camara_web_test.dart` rojo/verde + recorrido 5/5 | HECHO — rojo `Unsupported operation: Platform._operatingSystem` → verde `+5` (test/web); `test/identidad test/unidad` +534; recorrido real «Tus capturas (5 de 5)» (h1x-paso1-m3b-prueba-de-vida-web.txt) |
| H1.S2.M4 | Paso 2 crear grupo por la UI real | `POST /grupos` 202 desde la UI | `evidencia/h1x-paso2.txt` | HECHO (con adaptador declarado) — contrato de organizador 200 + rol 200 por la UI; `POST /grupos` sin adaptador 400 `modalidadTurnos` (servidor 1.0.0 vs app 2.0.0, EJEC-11 sin integrar); con el adaptador que agrega solo el campo ignorado: 202 real, grupo ABIERTO_A_INSCRIPCION; límite idempotencia mismo grupoId; inválido 400 (h1x-paso2.txt). Falta contra lo real: repetir sin adaptador con grupos 2.0.0 integrado |
| H1.S2.M5 | Paso 3 unirse por la UI real (`/g/:codigo`) | solicitud 201 desde la UI | `evidencia/h1x-paso3.txt` | HECHO — íntegro por la UI real, sin dobles: firma org 200, enlace 201, 2 × `/#/g/:codigo` consultar 200 + pedir 201, 2 aceptaciones 200, 2 firmas 200; base 3/4 cupos OCUPADO (h1x-paso3.txt) |
| H1.S2.M5b | (vuelta 9, EJEC-3x2) Paso 4 inicio por la UI real: la organizadora inicia con 3/4 (≥75 %) y cada integrante acepta el reglamento N+1 si hace falta | `POST /grupos/{id}/inicio` 200 CONFORMADO desde la UI; periodo 1 ABIERTO; cuota 1 creada en aportes | `evidencia/h1x-paso4.txt` | HECHO — por la UI real, sin dobles: «Iniciar el grupo» → hoja «Iniciar el grupo con 3 personas» → «Sí, iniciar»: `POST /inicio` 200 CONFORMADO 3 cupos/3 periodos; 3 firmas N+1 200 por la UI; base: periodo 1 ABIERTO, 3 obligaciones PENDIENTE 100.00 creadas por aportes; la app muestra «Aportar Bs 100,00 · vence el 16 dic 2026» (h1x-paso4.txt) |
| H1.S2.M8 | (vuelta 9, EJEC-3x2) Entorno re-creado: el contenedor de la nube es nuevo (sin docker, stack ni Flutter); stack con el guion + jars entregas/grupos con el desvío de M1 + Flutter 3.44.8 + build web; estado de los pasos 1–3 RE-CREADO por API con el guion existente (`stack/arnes/preparar_estado.py`), porque los pasos 1–3 por la UI ya están en h1x-paso1..3 | 16/16 healthy; P1–P3 PASS; build web rc=0 | `evidencia/h1x-entorno-v9.txt` | HECHO — 16/16 healthy, nginx 200, 1849=1849 filas (idempotencia), build web rc=0, proxy 200; P1/P2/P3 PASS por API, grupo 3/4 (h1x-entorno-v9.txt) |
| H1.S2.M9 | (descubierta en M5b, PRODUCT_BUG de texto) La confirmación de inicio dice «Los 1 cupos libres se cierran»: singular con 1 | con 1 cupo libre: «El cupo libre se cierra»; con 2+: «Los N cupos libres se cierran» | `flutter test` del test de textos nuevo rojo→verde | HECHO — rojo `+2 -1` → verde `+3: All tests passed!`; `iniciar_grupo_test` + `test/pasanaku` `+224`; analyze No issues; capturas reales 390/360/768/1280 claro y oscuro con «El cupo libre se cierra» (h1x-m9-texto-inicio.txt) |
| H1.S2.M6 | Paso 5 aporte real con el código actual (lee la cuota) + consulta del mayor + duplicado | obligación pagada; asiento cuadrado; duplicado rechazado | `evidencia/h1x-paso5.txt` | HECHO — por la UI real con el código actual: la app lee la cuota (`obligaciones-abiertas` 200 → `GET /obligaciones/{id}` 200) y paga con saldo: 3 × `POST …/pago-con-saldo` 201 PAGADO (un solo POST con doble toque); duplicado con la MISMA Idempotency-Key de la app: 200 mismo pagoId esNuevo=false, 1 fila; inválidos: cuota ajena 422 AP-CU21-06, sin clave 400; mayor: 3 asientos PAGO 100/100, Σ 300=300 = esperado; 3/3 obligaciones PAGADO. Dobles: solo la pasarela de dev (recarga QR de prueba). Hallazgos: recargas sin asiento, CU-24 sin traza (h1x-paso5.txt) |
| H1.S2.M7 | Paso 6 cuenta bancaria real (persona con documento con pimienta) + lectura de entrega contra doble 3 niveles | registrar 201 real; doble: correcto/límite/inválido | `evidencia/h1x-paso6.txt` | HECHO (lectura contra doble declarado) — REAL por la UI: carnet ajeno 422 AP-CU18-01 en el campo con lo escrito conservado; carnet propio `POST /cuentas-bancarias` 201 PENDIENTE (•••• 8217); disponibilidad real 200; límite real misma cuenta 200 mismo cuentaId esNueva=false; inválido real disponibilidad ajena 422 AP-CU18-04. DOBLE de red solo de `GET /entregas/mi-cobro` (2.4.0 sin integrar): límite (sin cuenta, neto 300) / correcto (AUTORIZADA, −5, neto 295) / inválido (503 AP-CU22-18 con reintento; sin `neto` → error accionable). Hallazgo: titular_documento en claro en entregas (h1x-paso6.txt). Falta contra lo real: mi-cobro con EJEC-10 integrado |

## H5 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Gates: analyze + lint + tests de lo tocado | rc=0 | evidencia/gates.txt | HECHO |
| H5.S1.M2 | REPORTE.md + push + mensaje a la orquestadora | Rama con SHA | `git push` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| quay.io bloqueado (minio) | KYC con documentos no sube archivos | KYC se aprueba por API del backoffice; se declara |
| Cuentas de servicio entre servicios (TOTP) sin aprovisionar en local | grupos/entregas no hablan con identidad | intentar el guion de aprovisionamiento en local; si no, doble declarado |
| Sin lectura de entrega en el contrato | la pantalla no puede mostrar datos reales | puerto + doble declarado + contrato propuesto |

## H6 — Auditoría UX REV-UX-1 (pedido de la orquestadora, 2026-12-02; informe en `claude/mvp-revux1-movil` @ 992289ff)
**CA:** Dado el ciclo en la app, cuando una persona tiene una cuota, entonces llega a pagarla desde la billetera, «mi aporte» y el grupo, ve monto y moneda leídos del servidor (nunca de la URL) y el botón se apaga con motivo si no hay obligación; crear grupo muestra cupos, día de cobro e inicio elegibles y un resumen; los demás hallazgos Alta del alcance quedan corregidos o registrados con ID.
**DoD:** tests dirigidos por hallazgo + `dart analyze --fatal-infos` + lint + `test:front` + capturas miradas. **Estado:** HECHO contra doble (lecturas de cuota propuestas; sin verificación contra el backend real en esta vuelta)
Hecho de contrato: no hay lectura de la obligación de una persona (`EstadoDelParticipante` sin `obligacionId`/vencimiento). Se propone `GET /aportes/obligaciones/{id}` y `GET /aportes/participantes/{id}/obligaciones-abiertas` y se programa contra un doble (regla 65), igual que «mi cobro».

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | UX-M-02: Aportar lee la obligación por id (puerto + doble + 404 honesto), sin `?monto`, botón apagado con motivo | Monto/moneda del servidor; sin obligación → apagado | `flutter test test/pasanaku/aportar_obligacion_test.dart` | HECHO — `flutter test test/widget/pantalla_aportar_test.dart test/pasanaku/aportar_obligacion_test.dart` +12 (contra doble + AP-VAL-05 real en test) |
| H6.S1.M2 | UX-M-01/M-10: caminos a aportar desde billetera, «mi aporte» y grupo; titular de estado único y CTA primario aportar | Botón «Aportar Bs X» navega a la obligación | ídem + tests de mi estado | HECHO — billetera → cuota que vence primero; «mi aporte» y grupo con «Aportar Bs X · vence…»; estado único (M-10) |
| H6.S1.M3 | UX-M-03/M-15/M-05(crear): cupos, día de cobro e inicio elegibles + resumen; 422 al campo | Lo enviado = lo elegido y visible | `flutter test test/pasanaku/pantalla_crear_grupo_test.dart` | HECHO — `crear_grupo_plan_test` + `pantalla_crear_grupo_test` +11; sin opción «Sorteo al azar» (default orden de ingreso) |
| H6.S1.M4 | UX-M-07/M-08/M-11/M-19/M-04(estado honesto) en el detalle del grupo | Chips ≥4,5:1; un primario; título real; aviso de datos que faltan | `flutter test test/pasanaku/detalle_del_grupo_test.dart` | HECHO — M-07/M-11/M-19/M-04 (subagente) + «Iniciar» primario solo si toca; `detalle_*_test` +29, `iniciar_grupo_test` ok; M-08 sin reproducir en apps/movil |
| H6.S1.M5 | UX-M-05(enlace)/M-12/M-13(registro): enlace vencido con estado propio; límite 0 explica causa | Textos verdaderos | tests de enlace y mis grupos | HECHO — M-05 enlace (AP-CU69-11 → «Este enlace ya no sirve» + «Escanear otro QR»), M-12, M-13 parcial (faltan campos en DetalleEnlaceDelGrupo); +54 regresión del alcance |
| H6.S1.M6 | UX-M-06/M-16/M-14…: lo que vive en `packages/diseno_flutter` se registra (fuera de alcance) | Registrado con ID | REPORTE | HECHO — registrado en REPORTE §UX (M-06, M-08, M-14, M-16, M-17, M-18, M-24, M-26) |
| H6.S1.M7 | Gates + capturas por paso + reporte + aviso | verde | gates.txt | HECHO — evidencia/gates-ux.txt (+1015), capturas +70 miradas |

## H7 — Vuelta 3: REV-3 FAIL (informe `claude/mvp-rev3-movil` @ 46604ca6), contratos reales
**CA:** La app consume los contratos reales (aportes 1.1.0 lecturas de obligación, entregas 2.4.0 `mi-cobro`, grupos 2.0.0 orden por calificación); nunca inventa importe/moneda ni afirma disponibilidad o ausencia de cuenta sin dato; la persona no se auto-verifica; no queda sorteo; Campo con nombre accesible y cabecera correcta al cambiar de tema.
**DoD:** tests dirigidos por hallazgo + gates de la app + `ci_pasos.sh` «FALLOS: ninguno» + recorrido contra el stack real si levanta (si no, declarado contra doble del contrato real). **Estado:** A MEDIAS (H7.S1.M5)
Desvío registrado: el merge completo de ejec10 y ejec11 sobre ejec1 choca en archivos de backend ajenos (sql, scripts, planes); se trajeron SOLO `entregas.yaml` 2.4.0 y `grupos.yaml` 2.0.0 de esas ramas (ejec1 sí mergeada entera).

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Aporte contra contrato real (R3-01/02/12/13/14/15/16) | cliente generado, paginado, 404; sin defaults de importe | tests de aporte | HECHO contra doble del contrato real — aporte_* + pantalla_aportar +49 |
| H7.S1.M2 | Cobro contra contrato real (R3-02/03/04/05/12/17/18/26) | 403/503/turnoNumero null; sin auto-verificación | `cobrar_mi_turno_test` | HECHO contra doble del contrato real — cobro_* + acceso_a_rutas +35 |
| H7.S1.M3 | Retiro del sorteo + Orden de cobro + Mi calificación + Iniciar + AP-CU137-01 (R3-06, R3-10, R3-21) | sin «sorteo» en lib | grep + tests de grupo | HECHO — grep sorteo en lib = 0 (salvo nombre de clase de ilustración); grupo +41 |
| H7.S1.M4 | Paquete de diseño: Campo accesible (R3-19/R3-11), cabecera en cambio de tema (R3-08), fecha (R3-20), reloj (R3-22) | nombre = etiqueta; color por build | tests del paquete | HECHO — paquete: +167 unidad/widget, +16 a11y, +20 goldens |
| H7.S1.M5 | Gates + `ci_pasos.sh` + stack real o doble declarado + REPORTE corregido (R3-07) + aviso | FALLOS: ninguno | salidas pegadas | A MEDIAS — gates app verdes (+1053); ci_pasos 4 FALLOS por entregas 2.4.0 sin implementación; stack real BLOQUEADO hasta la integración con ejec10/ejec11 |

## H8 — Vuelta 4 (sesión de nube, 2026-12-02): integración, 11 UX abiertos, P-19 y P-22
**Encargo:** tarea programada EJEC-3. Alcance IN: `apps/movil/**`, `packages/diseno_flutter/**` (ya tocado por esta rama en la vuelta 3), esta carpeta. OUT: `servicios/**`, `apps/backoffice/**`, `sql/**` (otras sesiones de nube los tocan ahora).
**CA:** Dado el merge de `claude/nice-mayer-29szbv`, cuando la app se compila, entonces los 11 ítems UX abiertos según REV-3 (UX-M-06, 14, 16, 17, 18, 20, 22, 23, 24, 25, 26) quedan corregidos o declarados con su motivo; el orden de cobro explica P-19 (sin historial → sorteo verificable, sin prometer posición) y una cuota reversada se ve PENDIENTE/EN MORA (P-22).
**DoD:** `flutter analyze` y `flutter test` de `apps/movil` con salida pegada; goldens solo en Linux con la imagen `pasanaku-flutter-linux`.
**Estado:** A MEDIAS — 1/15 HECHO (merge); 14 escritas sin correr (Flutter no disponible en la nube).

Hecho de entorno (2026-12-02, nube): `flutter` y `dart` no están en el PATH; el daemon de Docker no corre (`/var/run/docker.sock` ausente). El repo trae la receta de Flutter en `apps/movil/docker/Dockerfile.movil-web` (git clone del tag 3.44.8); el intento de ejecutarla en la sesión fue **rechazado por el control de permisos del entorno** (dos veces). Por eso, todo lo de este hito queda en peldaño `WRITTEN` hasta que se corra el DoD en una máquina con Flutter.

Ambigüedades registradas:
- A-H8-1 (P-19): el contrato `grupos.yaml` 2.0.0 sigue diciendo «empate por fecha de ingreso» y no expone el sorteo del desempate (`sorteoId`/hash). EJEC-11 (`claude/mvp-ejec11-orden-por-calificacion` @ 32cc78a1) ya lo implementa en `OrdenPorCalificacion`/`DesempateSorteado` sin cambiar el contrato. Supuesto: la app explica la regla con texto (sin enlace de verificación) y el doble declara los tres niveles; el enlace «verificar el sorteo» queda pendiente del campo en el contrato. Confirmar con EJEC-11/Pablo.
- A-H8-2 (P-19): el empate entre quienes SÍ tienen historial sigue por fecha de ingreso (ambigüedad A8 de EJEC-11); la app lo dice así.
- A-H8-3 (P-22): el contrato no marca que una cuota «viene de una reversa»: la app no inventa un estado «Reversada»; muestra PENDIENTE o EN MORA como cualquier otra cuota abierta.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Merge de `origin/claude/nice-mayer-29szbv` (sin rebase ni force) | merge sin conflictos, empujado | `git merge` + `git push` | HECHO — d7795280, sin conflictos; no toca `apps/movil` ni `packages/diseno_flutter` (`git diff --stat e19d67a3 HEAD -- apps/movil packages/diseno_flutter` vacío) |
| H8.S2.M1 | UX-M-06 campos sin nombre accesible | nombre = etiqueta | `flutter test test/widget packages/diseno_flutter a11y` | HECHO (vuelta 5) — `semantica_de_campos_test` `+12: All tests passed!` y `campo_de_ejemplo_test` `+5` rc=0 (evidencia/r5/tests-h8.txt) |
| H8.S2.M2 | UX-M-20 estados crudos y vocabulario lista/detalle | ningún código de catálogo crudo; fallback humano | `flutter test test/pasanaku/estados_visibles_test.dart` | HECHO (vuelta 5) — `estados_visibles_test` `+3: All tests passed!` rc=0 (evidencia/r5/tests-h8.txt) |
| H8.S2.M3 | UX-M-23 ayuda que repite el ejemplo en contraseña | la regla solo en la ayuda | `flutter test test/identidad` | HECHO (vuelta 5) — `paso_contrasena_test` `+6`, suite `test/identidad` dentro de `test:front` `+1068` rc=0; captura de alta regenerada y mirada (ayuda sin ejemplo) (evidencia/r5/tests-h8.txt) |
| H8.S2.M4 | UX-M-25 avatar de «Tú» vacío | iniciales del propio integrante | `flutter test test/pasanaku` | HECHO (vuelta 5) — `avatar_sin_foto_valida_test` `+2` rc=0; `pantalla_perfil_foto_test` corregido en H9.S2.M1 `+4` (evidencia/r5/tests-h8.txt) |
| H8.S2.M5 | UX-M-22 «Retenido» sin explicación | el retenido abre explicación | `flutter test test/billetera` | HECHO (vuelta 5) — `explicacion_del_retenido_test` `+3` rc=0; golden `pantalla_de_saldo` regenerado y mirado (evidencia/r5/tests-h8.txt) |
| H8.S2.M6 | UX-M-24 texto de custodia tapado por el pie a 360 | margen inferior = alto del pie | captura 360 | A MEDIAS — diagnosticado: el pie NO tapa (`pantalla_sesion.dart:117-158` Column+Expanded; `barra_de_accion.dart` sin superposición); la nota está bajo el pliegue y se alcanza con scroll; sin cambio de código |
| H8.S2.M7 | UX-M-17 apertura de marca repetida al cambiar de ancho | una vez por arranque | `flutter test` del arranque | HECHO (vuelta 5) — `como_en_un_telefono_estado_test` `+1` en VM y `--platform chrome` `+1: All tests passed!` rc=0 (evidencia/r5/tests-h8.txt, como-en-un-telefono-chrome.txt) |
| H8.S2.M8 | UX-M-16 foco de teclado débil | anillo 2 px en acento | test del paquete | HECHO (vuelta 5) — `anillo_de_foco_test` `+2` rc=0; contraste 4,03–8,73:1 (evidencia/r4) (evidencia/r5/tests-h8.txt) |
| H8.S2.M9 | UX-M-14 texto 200 %: pie fijo y truncados | pie dentro del scroll con escala > 1,3 | test de texto 200 % | A MEDIAS — `selector_segmentado_texto_grande_test` `+2` rc=0 (evidencia/r5/tests-h8.txt); sigue sin hacer: pie dentro del scroll con texto > 1,3×, fila de grupos, chip de turno y barra de pestañas |
| H8.S2.M10 | UX-M-18 tablet/escritorio | ancho de lectura acotado | capturas 768/1280 | A MEDIAS — sin cambio: contradice una decisión de diseño escrita (`como_en_un_telefono.dart`: en web la app se muestra DENTRO de un teléfono a propósito); registrado para Pablo; tablet nativa sin verificar |
| H8.S2.M11 | UX-M-26 URL en web | la URL refleja `push` | test de rutas | A MEDIAS — `acceso_a_rutas_test` `+10` rc=0 (evidencia/r5/tests-h8.txt): el enlace directo sobrevive a la restauración; la URL tras `push` no se cambia (go_router lo desaconseja), así que el CA «la URL refleja push» no se cumple |
| H8.S3.M1 | P-19 texto del orden y de «mi calificación» + doble en 3 niveles | sin «vas al final» ni «fecha de ingreso» para quien no tiene historial | `flutter test test/pasanaku/orden_de_cobro_p19_test.dart` | HECHO (vuelta 5) — `orden_de_cobro_p19_test` `+3` y `detalle_del_grupo_test` `+14` rc=0; capturas `orden-de-cobro`/`mi-calificacion-sin-historial`/`grupo-datos` regeneradas y miradas (evidencia/r5/tests-h8.txt) |
| H8.S3.M2 | P-22 cuota reversada → PENDIENTE/EN MORA, doble en 3 niveles | EN_MORA/VENCIDO dicen «venció» y admiten pago | `flutter test test/pasanaku/cuota_reversada_p22_test.dart` | HECHO (vuelta 5) — `cuota_reversada_p22_test` `+3` rc=0 (evidencia/r5/tests-h8.txt) |
| H8.S4.M1 | `flutter analyze` + `flutter test` de `apps/movil`; goldens no regenerados sin Docker | rc=0 | salidas pegadas | A MEDIAS — vuelta 5: `flutter analyze` No issues; gates CI de la app verdes (`test:front` +1068, `test:a11y` +6); `flutter test` COMPLETO sigue rc=1 por 101 fallos de goldens/capturas ANTERIORES a la vuelta 4 (ver H9.S3.M1) |

## H9 — Vuelta 5 (relevo b, nube, 2026-12-02): correr el DoD de la vuelta 4
**Encargo:** tarea programada EJEC-3 relevo b. Alcance IN: `apps/movil/**`, `packages/diseno_flutter/**` (solo si un fallo de la vuelta 4 lo exige), esta carpeta. OUT: `servicios/**`, `apps/backoffice/**`, `sql/**`.
**CA:** Dado Flutter 3.44.8 (la versión fijada en `apps/movil/.fvmrc` y `.github/workflows/ci.yml`), cuando se corren `flutter pub get`, `flutter analyze` y `flutter test` en `apps/movil`, entonces analyze queda sin issues y la suite en verde, sin debilitar tests.
**DoD:** salidas literales en `evidencia/r5/`.
**Estado:** A MEDIAS — analyze y gates CI de la app y de `diseno_flutter` en verde; la suite completa sigue con 101 fallos de goldens/capturas anteriores a la vuelta 4 (H9.S3.M1)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H9.S1.M1 | Instalar Flutter 3.44.8 en `$HOME/flutter` (tag de `.fvmrc`/CI) | `flutter --version` = 3.44.8 y Dart cumple `^3.12.2` | `flutter --version` | HECHO — `Flutter 3.44.8 … Tools • Dart 3.12.2` (evidencia/r5/flutter-version.txt); tag igual a la CI |
| H9.S1.M2 | `flutter pub get` en `apps/movil` | rc=0 | `flutter pub get` | HECHO — `Got dependencies!` rc=0 (evidencia/r5/pub-get.txt) |
| H9.S1.M5 | Generados que la CI arma antes de analizar (f0d): `tokens.dart` (`packages/tokens/scripts/a-dart.mjs` → `diseno_flutter/lib/tokens`), clientes Dart (`./gradlew generateOpenApiClients` + `generar-clientes.sh`) | `flutter analyze` deja de reportar `uri_does_not_exist`/clases de cliente | `flutter analyze` | HECHO — `./gradlew generateOpenApiClients --no-parallel --no-build-cache` rc=0; `generar-clientes.sh` rc=0 (wrote 38/110 outputs); tokens por `a-dart.mjs` (549 líneas). Causa del primer rojo (3240 issues): generados ausentes, no la vuelta 4. Efecto colateral: el generador agrega 1 línea a `clientes/dart/aportes/lib/aportaya_cliente_aportes.dart` (fuera de lote, NO se commitea) |
| H9.S1.M3 | `flutter analyze` en `apps/movil` | «No issues found!» | `flutter analyze` | HECHO — `No issues found! (ran in 7.7s)` rc=0; además `dart analyze --fatal-infos` (gate CI) `No issues found!` rc=0 (evidencia/r5/analyze.txt, dart-analyze-fatal-infos.txt) |
| H9.S1.M6 | Gate de formato de la CI (`dart format --set-exit-if-changed lib test`) roto por 5 archivos de la vuelta 4 → formatearlos (solo formato) | rc=0, 0 changed | `dart format --output=none --set-exit-if-changed lib test` | HECHO — antes rc=1 (5 changed: `explicacion_del_retenido.dart`, `textos_del_aporte.dart`, `textos_del_orden_de_cobro.dart`, `orden_de_cobro_p19_test.dart`, `acceso_a_rutas_test.dart`); después `Formatted 710 files (0 changed)` rc=0 (evidencia/r5/dart-format*.txt) |
| H9.S1.M4 | `flutter test` en `apps/movil` | «All tests passed!» | `flutter test` | A MEDIAS — gates de la CI verdes: `test:front` `+1068: All tests passed!`, `test:a11y` `+6`, goldens de la vuelta 4 `+87` (evidencia/r5/test-front.txt, test-a11y.txt, goldens-v4-recorrida.txt). `flutter test` completo: 1ª corrida `+2661 ~1 -123`; tras H9.S2 quedan los 101 que ya fallaban en `d7795280` (H9.S3.M1), así que la suite entera NO da «All tests passed» |
| H9.S2.M1 | `pantalla_perfil_foto_test` «correcto: elige una foto…»: `Expected <MemoryImage> Actual <null>`. Causa (TEST_BUG provocado por UX-M-25): la foto pasó de `backgroundImage` a `foregroundImage`; el test leía `backgroundImage` y sus dos `isNull` pasaban en vacío. Fix: las 3 aserciones leen `foregroundImage` (mismo requisito) | +4 verde | `flutter test test/widget/pantalla_perfil_foto_test.dart` | HECHO — `00:03 +4: All tests passed!` rc=0 (evidencia/r5/test-perfil-foto.txt) |
| H9.S2.M2 | Goldens/capturas: separar lo que rompió la vuelta 4 de lo que ya venía roto (misma lista de archivos sobre `d7795280`, el commit previo a la vuelta 4) | lista base vs vuelta 4 | `flutter test <archivos>` en ambos | HECHO — misma lista sobre `d7795280`: 101 fallos ya existían, 21 nuevos de la vuelta 4, 0 solo en la base; los 21 caen en 4 archivos (ejec3_capturas, h10_alta_cuenta, h8_alta_oscura, pantalla_de_saldo) (evidencia/r5/linea-base-goldens.txt) |
| H9.S2.M3 | Regenerar los 21 goldens/capturas que cambió la vuelta 4 (Flutter 3.44.8 = CI, Linux; ~150 goldens existentes pasan píxel a píxel acá → mismo render que la CI) y MIRARLOS | pasan sin `--update-goldens` | `flutter test` de los 4 archivos | HECHO — `--update-goldens` rc=0, reescribió exactamente 21 PNG; re-corrida sin update `+87: All tests passed!` rc=0 (evidencia/r5/update-goldens-v4.txt, goldens-v4-recorrida.txt). Miradas: saldo claro, orden de cobro 360 claro, mi calificación sin historial 360 oscuro, grupo 360 claro, alta 412 claro y 360 oscuro: sin desborde ni recorte; textos de P-19, UX-M-22 y UX-M-23 a la vista |
| H9.S2.M4 | Gate `dart format` de `packages/diseno_flutter` roto por 2 archivos de la vuelta 4 (`acciones_rapidas.dart`, `como_en_un_telefono_estado_test.dart`) → formatear | rc=0 | `dart format --output=none --set-exit-if-changed lib test` | HECHO — antes `2 changed` rc=1; después `0 changed` rc=0; `test/unidad test/widget` `+174`, `a11y` `+16`, `goldens` `+20`, `dart analyze --fatal-infos` No issues (evidencia/r5/diseno-flutter*.txt) |
| H9.S3.M1 | 101 fallos de goldens/capturas ANTERIORES a la vuelta 4 (ya fallan en `d7795280`): 30 goldens inexistentes de `grupos/traspaso`; `inventario_test` (5 rutas de pasanaku sin captura); aserción real de layout en `h8_grupos_mi_estado_oscuro_test` («Invitar a alguien a mi grupo» en y=776 > 740, fuera de la vista); y diferencias de píxeles en h10/h8 grupos-mi-estado, tour, texto 200 %, h17, continuar-alta, barra de pestañas | suite completa verde | `flutter test` | DESCARTADO (vuelta 6, EJEC-3 relevo c) — reemplazada por H10: la premisa «anteriores a la vuelta 4» era falsa contra la base actual (32 eran de esta rama y se corrigieron en H10.S2.M1–M3); los 69 restantes quedan evaluados en H10.S2.M4 |

## H10 — Vuelta 6 (relevo c, nube, 2026-12-02): clasificar y cerrar los 101 fallos de `flutter test`
**Encargo:** tarea programada EJEC-3 relevo c. Alcance IN: `apps/movil/**`, `packages/diseno_flutter/**` (solo si la causa está ahí), esta carpeta. OUT: `servicios/**`, `apps/backoffice/**`, `sql/**`; no se regeneran goldens sin cambio visual intencional y justificado.
**CA:** Dado Flutter 3.44.8, cuando se corre `flutter test` completo en `apps/movil` de esta rama y de `origin/claude/nice-mayer-29szbv` (worktree), entonces cada fallo queda clasificado (regla 80.4) como «ya en la base» o «de esta rama», agrupado por causa; los de esta rama quedan corregidos; los de la base, corregidos si son acotados y de `apps/movil`, o listados con causa y conteo.
**DoD:** `flutter analyze`, `flutter test` completo, `test:front`, `test:a11y`, `test:goldens`, `dart format` y `dart analyze --fatal-infos` con salida en `evidencia/r6/`.
**Estado:** A MEDIAS — los 32 fallos de esta rama corregidos; quedan los 69 de la base (`test/capturas`, fuera de la CI), listados para su dueño

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H10.S1.M1 | Flutter 3.44.8 + generados (tokens, clientes) en esta rama y en el worktree de la base | `flutter --version` = 3.44.8 | `flutter --version` | HECHO — `Flutter 3.44.8 … Dart 3.12.2` (evidencia/r6/flutter-version.txt); gen tokens/gradle/clientes rc=0 en los dos worktrees |
| H10.S1.M2 | `flutter test` completo en la base `origin/claude/nice-mayer-29szbv` (bde5d0fe7) | lista de fallos de la base | `flutter test --reporter json` | HECHO — rc=1, 69 fallos, todos en `test/capturas` (evidencia/r6/fallos-base-bde5d0fe7.tsv) |
| H10.S1.M3 | `flutter test` completo en esta rama (816ed3bca) | lista de fallos de la rama | `flutter test --reporter json` | HECHO — rc=1, 101 fallos (evidencia/r6/fallos-rama-816ed3bca.tsv) |
| H10.S1.M4 | Clasificar: base vs rama, agrupado por causa | tabla causa × conteo | `comm` de las dos listas | HECHO — 69 ya en la base (los mismos), **32 de esta rama** (todos en `test/goldens`, el job `App — goldens` de la CI), 0 solo en la base. Corrige a la vuelta 5, que los daba a todos por anteriores comparando contra `d7795280` (evidencia/r6/clasificacion-101.md) |
| H10.S2.M1 | C3 PRODUCT_BUG: el ejemplo del campo (`DecoracionDeCampo`, UX-M-06) vuelve a 1 línea con elipsis, como hacía `hintText` | `ingreso-360-200-desplazado` pasa SIN regenerar | `flutter test test/goldens/h10_texto_200_test.dart` | HECHO — `DecoracionDeCampo.de(lineasDeEjemplo:)` y `Campo` le pasa `oculto ? 1 : lineas` (tope + elipsis como `hintText`); golden SIN regenerar `+3: All tests passed!` rc=0; `diseno_flutter` +174/+16/+20, `test/identidad test/widget` +431 (evidencia/r6/h10-s2-m1-ejemplo-una-linea.txt) |
| H10.S2.M2 | C1 TEST_BUG: los goldens de «mi estado» sobreescriben `obligacionesAbiertasProvider` por fixture (cargando→pendiente, error→error, deuda→1 cuota, al día→vacío); regenerar sus 24 PNG porque el botón «Aportar» y el «Invitar» secundario son intencionales (UX-M-01, R3-14), mirarlos | 24 tests verdes sin `--update-goldens`; aserción de layout de h8 intacta | `flutter test test/goldens/h10_grupos_mi_estado_visual_test.dart test/goldens/h8_grupos_mi_estado_oscuro_test.dart` | HECHO — doble declarado `test/goldens/cuotas_de_golden.dart` (sintético, regla 65: cargando/error/ninguna/enMora); la aserción de layout de h8 se mantiene y ahora trae «Invitar» con `showOnScreen` (foco/lector) porque `Scrollable.ensureVisible` no mueve el `NestedScrollView` (experimento: 784→784 con ensureVisible, 676 con showOnScreen y con arrastre); 25 PNG regenerados y mirados; sin update `+24: All tests passed!`; `pantalla_mi_estado_montos_test` +4 (evidencia/r6/h10-s2-m2-mi-estado.txt, h8-invitar-ensurevisible-experimento.txt) |
| H10.S2.M3 | C2 cambio intencional: regenerar los 6 PNG de la lámina 3 del tour (texto «Tu turno sale de tu calificación», e19d67a38) y mirarlos | 7 tests verdes sin update | `flutter test test/goldens/h10_tour_visual_test.dart test/goldens/h8_tour_oscuro_test.dart` | HECHO — `--update-goldens` reescribió exactamente 6 PNG; mirados (sin recorte); sin update `+25: All tests passed!` (evidencia/r6/h10-s2-m3-tour.txt) |
| H10.S2.M4 | Los 69 de la base (`test/capturas`, no corren en la CI): evaluar si son acotados y de `apps/movil` | decisión por grupo con causa y conteo | `flutter test test/capturas` | HECHO (decisión: no se regeneran) — 30 `rediseno/capturas_test` (PNG inexistentes de `grupos/traspaso`), 24+6 H17 y 4 `continuar_alta` (evidencia histórica de diseños que la base ya reemplazó: billetera, login, MFA, selector de fecha, alta), 4 `movimiento/barra` (cuadros «para mirar» que igual usan `matchesGoldenFile`), 1 `inventario` (3 rutas sin captura en ninguna suite). Todas fallan igual en bde5d0fe7; regenerarlas reescribe evidencia de OTROS trabajos sin cambio de esta rama → listadas en el REPORTE para su dueño (evidencia/r6/clasificacion-101.md) |
| H10.S2.M5 | `inventario_test`: la parte de esta rama — `/pasanaku/grupos/:grupoId/cobrar` (ruta nueva de H2) y `/pasanaku/grupos/:grupoId` ya tienen captura en `ejec3_capturas_test` → exclusión con motivo | el faltante queda en las 3 rutas que ya faltaban en la base | `flutter test test/capturas/rediseno/inventario_test.dart` | HECHO — faltan solo `reglamento`, `integrante/:cupoId`, `unirse-a-un-grupo`; sigue rojo por esas 3 (base) (evidencia/r6/h10-s2-m5-inventario.txt) |
| H10.S3.M1 | Corrida final: analyze, suite completa y gates CI de la app | analyze, gates y suite completa en verde | comandos del DoD | A MEDIAS — verde: `flutter analyze` No issues, `dart analyze --fatal-infos` No issues, `dart format` 0 changed, `verificar_frontend.py movil` rc=0, `test:front` +1068, `test:a11y` +6, `test:goldens` +274. Rojo: `flutter test` completo rc=1 con **69** fallos, idénticos a los de la base bde5d0fe7 (0 de esta rama) (evidencia/r6/final-*.txt) |

## H11 — Vuelta 7 (relevo d, nube, 2026-12-02): R3-27 (Media) de REV-3 vuelta 2
**Encargo:** tarea programada EJEC-3 relevo d. Informe `claude/mvp-rev3-movil` `docs/trabajo/2026-12-02-rev3-movil/INFORME.md` (FAIL: 1 Media R3-27 + 4 Bajas R3-28..31). Alcance IN: `apps/movil/**` salvo los archivos que EJEC-11 retiró (cu60_sortear_turnos, cu62_solicitar_permuta, pantalla_sorteo_vista, pantalla_crear_grupo, seccion_del_grupo), y esta carpeta. OUT: `packages/**`, `servicios/**`, contratos.
**CA:** Dado «mi estado» con `aportes` caído al abrir, cuando la persona toca «Volver a intentar» o desliza para recargar y `aportes` ya responde, entonces la cuota se vuelve a pedir y aparece «Aportar …»; mientras se pide, el acceso al aporte se ve cargando; con error reintentable ofrece su propio «Volver a intentar».
**DoD:** test de widget que reproduce la sonda de REV-3 en verde, `flutter analyze`, gates de la CI de la app (`dart format`, `dart analyze --fatal-infos`, `verificar_frontend.py movil`, `test:front`, `test:a11y`, `test:goldens`), salidas en `evidencia/r7/`.
**Estado:** HECHO (peldaño `TESTED`: contra doble declarado; sin `aportes` real ni corrida de la suite completa `flutter test`, que en la base ya da 69 rojos en `test/capturas`)

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H11.S1.M1 | Test rojo: la sonda de REV-3 como test de widget con aserciones (cuotas pedidas otra vez tras botón y tras deslizar; «Aportar» visible) | falla en a2edfe87b por la causa de R3-27 | `flutter test test/pasanaku/r3_27_reintento_cuotas_test.dart` | HECHO — en a2edfe87b: `+1 -6: Some tests failed.` EXIT=1; los dos de la sonda dan `Expected: <2> Actual: <1>` lecturas de cuota (evidencia/r7/h11-s1-m1-rojo.txt). Pasa solo el 404 (ya era correcto) |
| H11.S1.M2 | Arreglo: `PantallaMiEstado` invalida `obligacionesAbiertasProvider` en los dos reintentos; `AccesoAlAporte` muestra cargando (apagado «Buscando tu cuota») y, con error reintentable, su propio «Volver a intentar» | test de M1 verde sin tocar sus aserciones | mismo comando + `test/pasanaku` | HECHO — también `PantallaDelGrupo` (mismo `AccesoAlAporte`) vuelve a pedir la cuota al deslizar; test `+7: All tests passed!`, `test/pasanaku` `+210: All tests passed!`, `flutter analyze` No issues (evidencia/r7/h11-s1-m2-verde.txt) |
| H11.S2.M1 | Gates de la CI de la app y goldens; si cambia un golden, regenerarlo en Linux con 3.44.8 y explicar | todos rc=0 | comandos del DoD del hito | HECHO — primera corrida: `test:goldens` 12 rojos (evidencia/r7/gates-1.txt): 6 «cargando» por el botón nuevo y 6 «error» porque aparecían DOS «Volver a intentar» y la aserción existente pide uno. Lo segundo era defecto de UX del arreglo: con el estado caído, el «Volver a intentar» de la pantalla ya pide la cuota, así que `AccesoAlAporte(conReintentoPropio: !estado.hasError)` no repite el suyo (aserción intacta). Regenerados en Linux con 3.44.8 solo los 6 PNG «cargando» (ahora «Pagar mi cuota» apagado + «Buscando tu cuota»), mirados antes y después (evidencia/r7/goldens/). Final: analyze, format 0 changed, typecheck, `verificar_frontend` rc=0, `test:front` +1075, `test:a11y` +6, `test:goldens` +274, `diseno_flutter` goldens +20, todos EXIT=0 (evidencia/r7/gates-final.txt) |
| H11.S2.M2 | Bajas R3-28..31: evaluar si caben en el lote | decisión por hallazgo | lectura del informe + `git diff --stat` | HECHO (decisión: ninguna cabe en el lote) — R3-28: contrato `grupos.yaml` y orden de merge EJEC-11→EJEC-3, decisión de la orquestadora; R3-29: hueco del contrato de `garantia`; R3-30: `packages/diseno_flutter` (fuera del lote `apps/movil`); R3-31: ejemplos de `packages/simulado` y `clientes/dart` (fuera del lote; reproducido acá: el build deja 7 modificados y 8 sin seguir, NO commiteados) |
