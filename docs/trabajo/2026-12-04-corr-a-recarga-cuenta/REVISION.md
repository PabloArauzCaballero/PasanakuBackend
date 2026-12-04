# Revisión REV-A — PR #591 (CORR-A: recarga con «Simular pago» y cuenta de cobro en el perfil)

> **VEREDICTO: FAIL — 0 Bloqueantes · 2 Altas · 4 Medias · 6 Bajas.**

- Fecha: 2026-12-03 (sesión de la revisora; el trabajo revisado está fechado 2026-12-04) · Revisora: REV-A (no escribió el código).
- Objeto: PR #591, rama `claude/corr-a-recarga-cuenta` (10f4cf034) contra `origin/dev`. Rama de la revisión: `claude/rev-a-recarga-cuenta`.
- Pedido: `docs/trabajo/2026-12-04-correcciones-pre-build/{PLAN,INVENTARIO,PREGUNTAS}.md` en `origin/claude/correcciones-pre-build` (BR-01..03, D3).
- Peldaño que la revisora pudo reproducir: H1 datos `TESTED` en réplica local, no en TEST. H1 app: código leído y reproducción escrita, sin correr (R-A-03). H2 backend `TESTED`: corrí de nuevo los tests web y los de la guardia. H2 persistencia Java `WRITTEN`: la integración no corrió. H2 app: no pude correr la verificación visual ni la de accesibilidad por la cola del candado de Flutter. **Nada llegó a `VERIFIED` en TEST.**

## Qué corrí yo (no está copiado del informe de la ejecutora)

| Qué | Comando | Resultado | Evidencia |
|---|---|---|---|
| Docker con tope de 20 s | `docker info` en segundo plano, kill a los 20 s | **BLOCKED** (no responde). No lo reinicié. | `evidencia-rev/docker-20s.txt` |
| Guion de tipo de cambio contra una base armada como TEST | PostgreSQL 16 local en :55491 con `sql/aplicar.sql` + `sql/60_semillas/sembrar.sql`; `tipo_cambio_test.sh` en todos sus modos | Idempotente (la 2.ª corrida da «cambios: 0»), `fn_fx_a_usd(150 BOB) = 21.55 @0.143678`. La guarda 2 aborta, pero **porque bash revienta** (R-A-07). Choca con otra fila de la misma fecha (R-A-08). | `evidencia-rev/h1-guion-tipo-cambio.txt` |
| Tests dirigidos de entregas | `BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:55491/pasanaku ./gradlew :servicios:entregas:test --tests '*GuardiaDeVerificacionDePrueba*' :servicios:entregas:webTest --tests '*CuentaDeCobroWebTest*' --tests '*SeguridadWebTest*'` | BUILD SUCCESSFUL: Guardia 6/6, `/mia` 3/3, verificación de prueba 6/6, sábana de seguridad 6/6 | `evidencia-rev/h2-entregas-dirigidos.txt` |
| Catálogo de operaciones | `python3 scripts/generar_catalogo_operaciones.py` | Sale con 0 y no cambia los tres JSON comprometidos | — |
| Semillas | `python3 scripts/generar_semillas.py --verificar` | 7804 filas validadas; no cambia nada en `sql/` ni en los guiones | — |
| Clientes Dart | `./gradlew generateOpenApiClients --no-parallel` + `yarn workspace … build` | Genera `mi_cuenta_de_cobro*` y `salida_verificacion_de_prueba`. El barril versionado queda distinto (R-A-11). | `evidencia-rev/barril-entregas-regenerado.diff` |
| Salir de «Recargar» con la orden en vuelo | `flutter test test/unidad/rev_a_salir_en_vuelo_test.dart` (test temporal, no lo commiteo en el código) | **BLOCKED por recurso**: en cola de `/tmp/pasanaku-flutter.lock` detrás de 3 sesiones y de un `flutter test` ajeno que lleva más de 30 min. Ver R-A-03. | `evidencia-rev/rev_a_salir_en_vuelo_test.dart.txt` |
| Accesibilidad y tema oscuro de «Mi cuenta de cobro» | `flutter test test/pasanaku/rev_a_mi_cuenta_a11y_test.dart` (2 temas × 4 estados × 3 anchos, `meetsGuideline` de contraste, área y etiqueta) | **BLOCKED por recurso** (la misma cola). Ver R-A-04. | `evidencia-rev/rev_a_mi_cuenta_a11y_test.dart.txt` |
| `CU18VerificacionDePruebaTest`, `CU10QrDinamicoTest` | `integrationTest` de entregas y de nucleo-financiero | **BLOCKED** (Docker). No los lancé, para no colgar Gradle contra un daemon que no responde. | `evidencia-rev/docker-20s.txt` |

## Hallazgos

### R-A-01 · Alta · No se corrieron la idempotencia del pago en el servidor ni la persistencia de H2
- **Qué:** el CA de H1.S2.M4 («una sola acreditación») y la regla 91.6.2 exigen ejecutar la prueba de duplicado. `CU10QrDinamicoTest.simularElPagoAcreditaUnaSolaVez…` no corrió. Tampoco `CU18VerificacionDePruebaTest`, que tiene 6 casos: enfriamiento guardado, idempotencia, cambio con espera, cuenta ajena, lectura con rastro y sin doble. El widget test del doble toque solo prueba que la app manda **un** pedido.
- **Reproducción:** `docker info` no responde en 20 s (`evidencia-rev/docker-20s.txt`). Sin Testcontainers no hay integración. La evidencia SQL sustituta (`evidencia/h2-sql-entregas.txt`) corre las sentencias a mano, no el código Java.
- **Dónde:** `servicios/entregas/src/test/java/bo/aportaya/entregas/CU18VerificacionDePruebaTest.java:67-209`; `CU10QrDinamicoTest` en nucleo-financiero (ya existía).
- **Corrección:** correr los dos `integrationTest` con Docker sano y pegar la salida. Sin eso no se mergea.

### R-A-02 · Alta · Los goldens del perfil están desactualizados: CI en rojo según la propia ejecutora
- **Qué:** `FilaMiCuentaDeCobro` agrega una sección al perfil (`apps/movil/lib/pantallas/identidad/pantalla_perfil.dart:113-115`). El REPORTE declara que `h10_perfil_visual`, `h8_perfil_oscuro` y `h8_break_ui` quedan desactualizados y que la pantalla nueva no tiene golden. Un test en rojo bloquea el cierre (regla 00 §4.5).
- **Reproducción:** no la pude reproducir. Los goldens se generan solo en `pasanaku-flutter-linux:3.44.8`, Docker está colgado y está prohibido regenerarlos en la Mac. Tomo la declaración de la ejecutora en `REPORTE.md` §A medias H2.S2.M5.
- **Corrección:** regenerar los tres goldens en la imagen Linux, **mirarlos**, agregar el golden claro y oscuro de `PantallaMiCuentaDeCobro`, y commitear.

### R-A-03 · Media · Salir de «Recargar» con el pedido en vuelo vuelve a dejar la orden vieja
- **Qué:** con `autoDispose` (`apps/movil/lib/dominio/cu10_recargar_saldo.dart:62-65`), si la persona sale mientras `solicitarRecarga` está en vuelo, el notifier se libera. Cuando vuelve la respuesta, `ref.read(idempotenciaProvider.notifier).cerrar(...)` (`:45`) usa un `Ref` ya desmontado. Riverpod 3.4.3 (la versión de `pubspec.lock`) lanza `UnmountedRefException` en ese caso (`riverpod-3.4.3/lib/src/core/ref.dart:232-241`; `core/provider/notifier_provider.dart:90-92` para `state =`). El `catch` (`:47-53`) vuelve a usar `ref.read` y relanza.
- **Consecuencia:** **la clave nunca se cierra**. La próxima recarga del mismo importe y medio reusa la clave (`apps/movil/lib/proveedores/idempotencia.dart:22-29`). Por idempotencia, el servidor devuelve **la orden anterior** y reaparece el QR viejo con «Simular pago», que es justo el síntoma que H1 dice corregir. Además queda una excepción asíncrona sin capturar.
- **Reproducción:** escribí el test `evidencia-rev/rev_a_salir_en_vuelo_test.dart.txt`. Usa un servidor con compuerta: envía, cierra el listener, completa la respuesta y vuelve a enviar el mismo importe, y espera dos claves distintas. **No lo pude correr** por la cola del candado de Flutter. El razonamiento se apoya en el código fuente de Riverpod citado, no solo en la lectura del código de la app. Por la regla 30 queda como hallazgo `DISCOVERED`, no reproducido.
- **Corrección:** chequear `ref.mounted` después del `await` y cerrar la clave por fuera del ciclo de vida del notifier (por ejemplo, tomar el notifier de `Idempotencia` antes del `await`), o usar `ref.keepAlive()` mientras haya un pedido en vuelo. Sumar este test a la suite.

### R-A-04 · Media · «Mi cuenta de cobro» no tiene prueba visual, ni tema oscuro, ni accesibilidad verificada
- **Qué:** la pantalla nueva no tiene capturas en 3 anchos × 2 temas (reglas 95.5.4, 95.7.1, 80.6 y 80.7). `test/pasanaku/mi_cuenta_de_cobro_test.dart` solo prueba el tema claro a 390 px y no tiene `meetsGuideline`. El REPORTE lo declara en «No cubierto».
- **Reproducción:** `grep -n "meetsGuideline\|oscuro\|dark" apps/movil/test/pasanaku/mi_cuenta_de_cobro_test.dart` no encuentra nada. Mi test (`evidencia-rev/rev_a_mi_cuenta_a11y_test.dart.txt`) quedó BLOCKED en la cola del candado.
- **Corrección:** golden claro y oscuro en Linux, más `meetsGuideline` (contraste, 48 dp, etiqueta) en carga, vacío, error, pendiente y en espera.

### R-A-05 · Media · El reporte da PASS a cosas que no corrieron (regla 30, regla 40 §5.4)
- **Qué:** en `REPORTE.md` §Evidencia, el párrafo «Seguridad (90.6)» dice «cambio+desembolso → enfriamiento PT24H guardado PASS (Java sin correr)». Una prueba que no se ejecutó no es PASS. Lo mismo vale para «Dinero (91.6)»: la idempotencia del servidor no se demostró.
- **Corrección:** marcar esas líneas como `BLOCKED (Docker)` hasta resolver R-A-01.

### R-A-06 · Media · La causa de H1 se demostró en una réplica, no en TEST
- **Qué:** el rojo y el verde (`evidencia/h1-rojo-uif.txt`, `evidencia/h1-verde-uif.txt`) corren en una base local armada según `despliegue/TEST.md`. Nadie leyó `catalogo.tipo_cambio` de TEST: el `--estado` no se corrió en el VPS. Si TEST ya tuviera la fila, BR-01 seguiría abierto por otra causa. La ejecutora lo declara en el PR («No se pudo leer la base de TEST»), pero el título del PR («Simular pago acredita en TEST») afirma un resultado que nadie observó.
- **Reproducción:** repetí la parte local. La base armada como TEST da `fila_sintetica=0 bob_usd_total=0 convierte_hoy=no`, y con la semilla `fn_fx_a_usd` convierte (`evidencia-rev/h1-guion-tipo-cambio.txt`). Busqué otro cargador de tipo de cambio en `servicios/**/*.java` y no hay ninguno: la semilla no duplica un catálogo existente (97.4.6).
- **Corrección:** que Pablo corra `--estado` en el VPS antes de aplicar, y ajustar el título del PR al peldaño real.

### R-A-07 · Baja · Las guardas del guion revientan en bash 3.2 con UTF-8 (fallan cerradas, pero con mal mensaje)
- **Qué:** pasa en `despliegue/ensayos/tipo_cambio_test.sh:130` y en los mensajes con `«$perfil»`, `«$PG»` y `«$BASE»`. Con `set -u`, bash 3.2 en locale UTF-8 toma el primer byte de `»` como parte del nombre de la variable, da `marca�: unbound variable` y sale con 1 en vez de 5. No escribe nada, pero el operador no ve el motivo. La ejecutora nunca ejercitó las guardas: corrió todo con `OMITIR_GUARDA_DE_PERFIL`. La guarda 1 (perfil) tampoco la pude ejercitar yo (Docker).
- **Reproducción:** `evidencia-rev/h1-guion-tipo-cambio.txt` §Guarda 2. Aislado: `LC_ALL=en_US.UTF-8 bash -c 'set -u; marca=x; echo "«$marca»"'` da unbound variable. Con `LC_ALL=C` funciona. En el VPS, con bash 5, puede no pasar.
- **Corrección:** usar `${marca}` con llaves en todos los mensajes.

### R-A-08 · Baja · La semilla choca si ya existe otra fila BOB→USD con fecha 2026-01-01
- **Qué:** `seeders/dev/20-tipo-cambio-test.json` usa `conflicto: ["id"]`, que genera `ON CONFLICT (id)`. Eso no cubre el índice `uq_tipo_cambio_moneda_destino_fecha_moneda_origen` (`sql/30_indices/03_aportes_pagos_qr.sql:133`). Si hay otra fila con esa fecha, la siembra aborta con exit 4. Puede venir de una carga real futura o de la serie de `dev/01` si se sembró entre 2025-12-02 y 2026-03-02. Falla cerrada y sin daño.
- **Reproducción:** `evidencia-rev/h1-guion-tipo-cambio.txt` §Límite.
- **Corrección:** `ON CONFLICT DO NOTHING` sin destino, o sobre la clave natural.

### R-A-09 · Baja · EN_REVISION se ve como «pendiente» y ofrece «Validar mi cuenta» sin efecto (solo TEST)
- **Qué:** registrar de nuevo un número RECHAZADO lo pasa a `EN_REVISION` (`servicios/entregas/.../aplicacion/CU18RegistrarCuentaDestino.java:99-101`). La app lo mapea a pendiente (`apps/movil/lib/pantallas/pasanaku/cobro/dominio/mi_cobro.dart:21-25`) y muestra «Validar mi cuenta». Pero el servidor solo actúa sobre PENDIENTE (`VerificacionDeCuentaDePrueba.java:71-74`) y devuelve lo mismo. La persona queda en un bucle sin explicación.
- **Reproducción:** ninguna ejecutada; sale de leer el código en las rutas citadas.

### R-A-10 · Baja · Dos validaciones simultáneas de cuentas distintas del mismo titular terminan en 500
- **Qué:** `VerificacionDeCuentaDePrueba.java:93-96` hace `quitarPrincipal` y después `designarPrincipal` sin candado sobre el titular. Dos transacciones concurrentes violan `uq_cuenta_benef_principal`. Es el mismo patrón que ya existía en la designación (`CU18RegistrarCuentaDestino.java:233-234`).
- **Reproducción:** ninguna ejecutada.

### R-A-11 · Baja · El barril versionado del cliente Dart de entregas no exporta los modelos nuevos
- **Qué:** `clientes/dart/entregas/lib/aportaya_cliente_entregas.dart` está versionado y el PR no lo regeneró. Al generar aparecen `mi_cuenta_de_cobro`, `mi_cuenta_de_cobro_cuenta` y `salida_verificacion_de_prueba` (`evidencia-rev/barril-entregas-regenerado.diff`). El CI regenera antes de compilar, así que no se rompe nada, pero el archivo versionado no refleja el contrato. En `nucleo-financiero` y `organizador` pasa lo mismo desde antes; eso no es de este PR.
- **Corrección:** regenerar el barril de entregas.

### R-A-12 · Baja · Riesgo residual: en producción, la única barrera es el nombre del perfil
- **Qué:** el doble existe con `@Profile({"local","test"})` más `modo=prueba`, y el `application-local.yml` de entregas fija `modo: prueba`. TEST corre con `PERFIL_SPRING=local` (`despliegue/TEST.md:89`). Un despliegue real con `local`, como TEST hoy, expondría la autovalidación de cuentas. La guardia solo cubre `production` (`GuardiaDeVerificacionDePrueba.java:16-18`). Es el mismo patrón que el `RecargasProveedorLocal` que ya existía.
- **Verificado por la revisora:** `production` con la propiedad no arranca; `production` sin la propiedad arranca sin doble y la ruta da 404 (`evidencia-rev/h2-entregas-dirigidos.txt`). `production,local` levanta la guardia y el doble a la vez y no arranca; esto último sale de leer el código, no de un test.

## Lo verificado sin hallazgo

- **Enfriamiento de 24 h:** viene de `aportaya.cuentas.enfriamiento: PT24H`, que ya estaba en `origin/dev` (`servicios/entregas/src/main/resources/application.yml:71`) y es el mismo que usa `CU18VerificarPorOperador`. No es un valor inventado (97.5.4).
- **El desembolso a una cuenta en espera se bloquea en el servidor (91.3.3):**
  - En la aplicación: `CondicionesDeEmision.java:104-109`.
  - En la base: `fn_des_cuenta_no_apta` devuelve `EN_ENFRIAMIENTO` (`sql/40_reglas/restricciones.sql:3411-3413`) y corre en el INSERT y en cada paso hacia la plata (`:3456-3468`).
  - El camino de prueba guarda `bloqueada_hasta` (`CuentaDestinoRepositorio.java:139`) y `verificacion_ref` = `PRUEBA:<uuid>`.
  - Esto sale de leer el código; la integración Java no corrió (R-A-01).
- **Autorización a nivel objeto:** cuenta ajena → 422 AP-CU18-01; sin token → 401; sin permiso → 403; sin doble → 404. Repetí los web tests.
  - La precondición va en el UPDATE (`estado_verificacion = 'PENDIENTE'`, `CuentaDestinoRepositorio.java:140-141`). Repetir el pedido devuelve lo guardado con `esNueva=false`.
  - No declara `Idempotency-Key`, igual que `/principal` y `/verificacion`: la idempotencia sale de la precondición.
- **Datos personales (90.2):**
  - Las respuestas solo llevan `numeroEnmascarado` (test `soloEnmascarada`).
  - El log escribe `cuentaId` y la decisión (`VerificacionDeCuentaDePrueba.java:104`).
  - El doble decide con el número enmascarado.
  - Las URL solo llevan UUID.
  - La lectura deja una fila en `registro_acceso_datos` sin el dato.
- **Contrato (98.1.3):**
  - entregas pasa de 2.12.0 a 2.13.0 y solo agrega dos operaciones y dos esquemas; ningún campo existente cambia.
  - El enum de estado coincide con el CHECK de la tabla (`sql/10_tablas/04_entregas_fondo/cuenta_bancaria_beneficiario.sql:25`).
  - El gateway ya enruta `/api/v1/cuentas-bancarias/**` (`plataforma/gateway/src/main/resources/rutas.yml:97`).
  - El catálogo de operaciones regenerado no cambia.
- **Semilla sintética (97.4):**
  - Lleva `sintetico: true`, `apto_produccion: false` y la procedencia (el valor ya presente en `dev/01`).
  - Dice «NO es del BCB» en la semilla, en el guion y en TEST.md.
  - La genera `generar_semillas.py` con el mecanismo que ya existía (`SIEMBRAS_DE_TEST`); no es DML a mano. Demostré la idempotencia.
  - `--retirar` no aplica las guardas, pero solo borra la fila de id estable.
- **«Cobrar mi turno» usa la misma cuenta:** `/mia` y `consultarMiCobro` leen los dos `LecturaDelBeneficiarioRepositorio.miCuenta` (`:46-61`). Hay un widget test contra el doble, que no repetí.

## No cubierto por la revisora
- Integración Java, goldens y la guarda 1 del guion: Docker colgado.
- Mis dos tests de Flutter y los tests de Flutter de la ejecutora: no los pude correr por la cola del candado.
- TEST real y el teléfono.

## Qué tiene que corregir la ejecutora
1. R-A-01: correr `CU18VerificacionDePruebaTest` y `CU10QrDinamicoTest` con Docker sano y pegar la salida.
2. R-A-02 y R-A-04: regenerar los goldens del perfil en Linux, y sumar goldens claro y oscuro y `meetsGuideline` para «Mi cuenta de cobro».
3. R-A-03: que la clave se cierre aunque el proveedor se haya liberado (`ref.mounted` o `keepAlive`), con un test que lo pruebe. Puede partir de `evidencia-rev/rev_a_salir_en_vuelo_test.dart.txt`.
4. R-A-05 y R-A-06: bajar a `BLOCKED` en el REPORTE lo que no corrió, ajustar el título del PR y pedirle a Pablo el `--estado` en el VPS.
5. Bajas: `${var}` en los mensajes del guion; `ON CONFLICT` que cubra la clave natural; mostrar EN_REVISION sin el botón de validar; regenerar el barril de entregas.

## Procesos al cerrar
- Detengo el PostgreSQL desechable de :55491 al terminar.
- Borro del árbol los tests temporales de Flutter; las copias quedan en `evidencia-rev/`.
- Cancelo el `flutter test` que quedó encolado.
- No toqué Docker.
