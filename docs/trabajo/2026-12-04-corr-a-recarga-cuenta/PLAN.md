# Plan — CORR-A: recarga con «Simular pago» (H1) y cuenta de cobro en el perfil (H2)

- Fecha: 2026-12-04 · Repos afectados: PasanakuBackend (monorepo) · Rama: `claude/corr-a-recarga-cuenta` desde `origin/dev` (c18e6901f)
- Predecesor: plan maestro `docs/trabajo/2026-12-04-correcciones-pre-build/PLAN.md` (rama `origin/claude/correcciones-pre-build`), hitos H1 y H2, decisiones D1–D4.
- Resultado observable: en TEST, una persona con sesión pide una recarga, ve el QR de prueba, toca «Simular pago» y el saldo se acredita una sola vez; y en su perfil registra su cuenta de cobro, la ve validada (simulado solo en TEST) y enmascarada `•••• NNNN`, y «Cobrar mi turno» la usa sin pedirla de nuevo.
- Kill-test: (H1) volver a entrar a «Recargar» después de una recarga y que aparezca la orden vieja en vez del formulario, o que la acreditación falle en la base por R-UIF-04; (H2) que la lectura de la cuenta devuelva el número completo, o que la verificación simulada exista con el perfil `production`.

## Alcance
- IN:
  - H1: causa de que «Simular pago» no acredite en TEST; corrección en la app y/o en los datos de TEST; prueba de doble toque.
  - H2: lectura de «mi cuenta de cobro» (enmascarada), verificación SIMULADA solo en TEST (patrón `GuardiaDeRecargaDePrueba`), pantalla «Mi cuenta de cobro» con alta, validación, vista enmascarada y cambio con enfriamiento, entrada desde el perfil, y «Cobrar mi turno» usándola.
- OUT: verificador real de titularidad (F3.L2.M03, DECISION_REQUIRED previo); pasarela real; cambios de reglas de dinero; el resto de H3–H8 del plan maestro; `apps/movil/lib/pantallas/identidad/**` (CORR-B) salvo la línea de entrada al perfil declarada en H2.S2.M3; traspaso y tienda (CORR-C); shell de escritorio (CORR-D).
- Ambigüedades registradas:
  - **A-CA1 — «Al darle subir QR».** No hay un botón «Subir QR» en la recarga; el único «Subir la imagen del QR» es de unirse a un grupo. Supuesto: es el flujo Recargar (medio QR) → QR de prueba → «Simular pago». Confirmar con Pablo.
  - **A-CA2 — enfriamiento.** Ya está definido en el repo: `aportaya.cuentas.enfriamiento: PT24H` (`servicios/entregas/src/main/resources/application.yml:71`), el mismo que aplica CU-18 al verificar. No se inventa otro valor.
  - **A-CA3 — «una cuenta por persona».** El servicio admite hasta 3 (`aportaya.cuentas.maximo-por-usuario: 3`) y una sola principal (R-BIL-17). Supuesto: «la cuenta de cobro» es la principal; cambiarla es registrar otra, validarla y designarla principal, y la nueva espera el enfriamiento. No se borra la anterior (append-only de hecho: la cuenta queda registrada).
  - **A-CA4 — quién verifica en TEST.** En producción la verifica un operador (P-25, step-up `VERIFICAR_CUENTA_DESTINO`). En TEST la verificación la simula el servidor con un doble que solo existe en `local`/`test` y que nunca escribe una fila de `verificacion_cuenta_destino` (esa tabla es la decisión de un operador real). Confirmar con Pablo.

## Descubrimiento (hechos con ruta)
- `POST /recargas-de-prueba/{ordenId}/pago` está ruteado en el gateway (`plataforma/gateway/src/main/resources/rutas.yml:139`); en TEST responde 401 sin token (`evidencia/h1-repro-publico.txt`).
- El doble `RecargasProveedorLocal` (`@Profile({"local","test"})` + `aportaya.recarga.qr.modo=prueba`, `application-local.yml:13`) y la guardia `GuardiaDeRecargaDePrueba` (`@Profile("production")`).
- La acreditación inserta `movimiento_billetera`; el disparador diferido `tg_movimiento_umbrales_uif` llama a `fn_fx_a_usd`, que lanza `R-UIF-04: no hay tipo de cambio` si `tipo_cambio` no tiene BOB→USD (`sql/40_reglas/restricciones.sql:1386-1402`, `1459-1527`). Los tests del servicio siembran el tipo de cambio a mano (`FixturaDeBilletera.tipoDeCambioDeHoy`), y la única semilla está en `seeders/dev/01-entorno-tecnico.json`, que TEST no aplica (`despliegue/TEST.md:72-76`).
- La app guarda la orden en `recargarSaldoProvider`, que NO es `autoDispose` (`apps/movil/lib/dominio/cu10_recargar_saldo.dart:61`): al volver a «Recargar» aparece la orden anterior con «Simular pago» otra vez.
- CU-18 ya existe: alta con número cifrado y enmascarado (`CU18RegistrarCuentaDestino`), lectura de la cuenta principal enmascarada (`LecturaDelBeneficiarioRepositorio.miCuenta`), disponibilidad con enfriamiento, designación de principal; en la app `SeccionDeCuenta`, `FormularioDeCuenta`, `CuentaEnmascarada`.

## H1 — Recarga con «Simular pago» funciona
**CA:** Dado un participante con sesión en TEST, cuando pide una recarga, ve el QR de prueba y toca «Simular pago», entonces el saldo se acredita una sola vez y la pantalla lo muestra; y si vuelve a «Recargar», empieza una recarga nueva.
**DoD:** tests dirigidos en verde (widget + integración de `nucleo-financiero` si hay Docker) y la semilla de TEST con su guion idempotente; evidencia en `evidencia/`.
**Estado:** HECHO (en réplica de TEST; en TEST real falta aplicar el guion)

### H1.S1 — Causa raíz
**CA:** la causa está demostrada con un test en rojo antes de corregir. **DoD:** salidas en `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducción pública contra TEST (rutas y gateway) | la ruta existe (401, no 404) | `bash sondear.sh …` → `evidencia/h1-repro-publico.txt` | HECHO |
| H1.S1.M2 | Test de widget en rojo: volver a «Recargar» muestra la orden vieja | el test falla en `origin/dev` | `flutter test test/widget/pantalla_recargar_test.dart` rojo → `evidencia/h1-rojo-widget.txt` | HECHO |
| H1.S1.M3 | Test de integración en rojo: sin tipo de cambio la acreditación del pago de prueba falla (R-UIF-04) | el test reproduce el error de la base | DESVÍO (Docker caído, sin Testcontainers): `psql -f evidencia/h1-repro-uif.sql` contra PostgreSQL 16 real armado como TEST, más su control → `evidencia/h1-rojo-uif.txt` | HECHO |

### H1.S2 — Corrección
**CA:** el test de cada causa pasa. **DoD:** salidas en `evidencia/`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | La orden de recarga se libera al salir de la pantalla | volver a entrar muestra el formulario | `flutter test test/widget/pantalla_recargar_test.dart test/unidad/idempotencia_por_intento_test.dart` verde → `evidencia/h1-verde-widget.txt` | HECHO |
| H1.S2.M2 | Semilla SINTÉTICA de tipo de cambio para TEST + guion idempotente con guardas (patrón `proveedor_qr_test.sh`) | el guion es válido y la segunda corrida no cambia nada | `python3 scripts/generar_semillas.py --verificar` + `bash -n` + corrida doble contra PostgreSQL desechable → `evidencia/h1-semilla-tc.txt` | HECHO |
| H1.S2.M3 | Verde con el tipo de cambio sembrado | el COMMIT de las acreditaciones pasa | DESVÍO (sin Docker): `psql -f evidencia/h1-verde-uif.sql` → `evidencia/h1-verde-uif.txt` COMMIT; el Gradle `CU10QrDinamicoTest` queda pendiente de Docker | HECHO |
| H1.S2.M4 | Doble toque de «Simular pago»: una sola petición y una sola acreditación | un solo POST en la app; una sola transacción en el servidor | widget doble toque (verde) + `CU10QrDinamicoTest` 6/6 con Testcontainers → `evidencia/r-a-01-integracion.txt` | HECHO |

## H2 — Cuenta de cobro validada, enmascarada y fijada en el perfil
**CA:** Dado un participante, cuando escribe su cuenta (banco + número), entonces se valida (simulada en TEST), se guarda y desde el perfil se muestra siempre enmascarada; cambiarla espera el enfriamiento; «Cobrar mi turno» la usa sin pedirla de nuevo.
**DoD:** tests de contrato, web, integración y widget; ningún número completo en lecturas, logs ni URLs (regla 90.2).
**Estado:** HECHO (en TEST real falta desplegar)

### H2.S1 — Backend `entregas`
**CA:** la lectura y la verificación simulada existen con su contrato; en `production` la simulada no existe. **DoD:** tests dirigidos de `entregas`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Descubrimiento del contrato de cuenta destino | rutas y líneas documentadas | `evidencia/h2-descubrimiento.md` | HECHO |
| H2.S1.M2 | Contrato OpenAPI `entregas` 2.13.0 (aditivo): `GET /cuentas-bancarias/mia` y `POST /cuentas-bancarias/{cuentaId}/verificacion-de-prueba` | el contrato valida y solo agrega | `./gradlew :servicios:entregas:compileJava` + diff sin cambios incompatibles (solo agrega) | HECHO |
| H2.S1.M3 | Lectura «mi cuenta de cobro» enmascarada, con rastro de acceso | nunca devuelve el número completo | `CuentaDeCobroWebTest` + `CU18VerificacionDePruebaTest` (integración, verde) → `evidencia/r-a-01-integracion.txt` | HECHO |
| H2.S1.M4 | Verificador de PRUEBA (`local`/`test` + `aportaya.cuentas.verificacion.modo=prueba`) y guardia en `production` | en TEST valida y fija el enfriamiento; en producción no existe y el arranque falla con la propiedad | `GuardiaDeVerificacionDePruebaTest` 6/6 + `CU18VerificacionDePruebaTest` 8/8 → `evidencia/r-a-01-integracion.txt` | HECHO |
| H2.S1.M5 | Matriz negativa: sin token, otra persona, cuenta inexistente, número rechazado por el doble | 401 / 422 / 404 / RECHAZADA | `./gradlew :servicios:entregas:webTest` → `evidencia/h2-entregas-tests.txt` | HECHO |

### H2.S2 — App
**CA:** el perfil muestra la cuenta enmascarada y permite alta, validación y cambio con enfriamiento; el cobro no la pide de nuevo. **DoD:** tests de widget + golden (Linux). **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Puerto del cobro: `miCuenta()` y `verificarDePrueba()` en API y doble | el adaptador usa el cliente generado | `flutter test test/pasanaku/cobro_adaptador_test.dart` (5 nuevos: correcto, límite ×2, inválido) → `evidencia/h2-movil-piramide.txt` | HECHO |
| H2.S2.M2 | Pantalla «Mi cuenta de cobro»: alta, validación simulada, vista `•••• NNNN`, cambio con enfriamiento | el número se ve enmascarado y el cambio muestra la espera | `flutter test test/pasanaku/mi_cuenta_de_cobro_test.dart` (7 tests) → `evidencia/h2-movil-piramide.txt` | HECHO |
| H2.S2.M3 | Entrada en el perfil y ruta (cambio mínimo declarado en `pantalla_perfil.dart`, de CORR-B) | la fila abre la pantalla | `mi_cuenta_de_cobro_test.dart` «la fila del perfil abre…» + `pantalla_perfil_cerrar_sesion_test.dart` + `test/navegacion` verdes | HECHO |
| H2.S2.M4 | «Cobrar mi turno» usa la cuenta del perfil | con cuenta, no muestra el formulario | `flutter test test/pasanaku/cobrar_mi_turno_test.dart` («con cuenta registrada no vuelve a pedirla») | HECHO |
| H2.S2.M5 | Golden de la pantalla nueva (Linux, docker) | golden generado en Linux | goldens en `pasanaku-flutter-linux:3.44.8` (amd64) sobre copia del worktree; 2.ª corrida sin `--update-goldens` verde → `evidencia/r-a-02-04-goldens-linux.txt` | HECHO |

## H3 — Cierre
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Pirámide de cierre: `yarn lint`, `dart analyze --fatal-infos`, tests dirigidos, `testBarrido`, `verificar_criterios` | todo en verde | `evidencia/h3-piramide.txt` (yarn lint, dart analyze, flutter test dirigidos, gradle test/webTest/testBarrido de entregas, verificadores de la bóveda) | HECHO |
| H3.S1.M2 | PR a `dev` (sin mergear) | PR abierto | `gh pr view` | HECHO |

## H4 — Correcciones de la revisión REV-A (FAIL al #591, `REVISION.md` en `origin/claude/rev-a-recarga-cuenta`)
**CA:** cada hallazgo Alta, Media y Baja corregido o declarado con su evidencia. **DoD:** las salidas de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.M1 (R-A-01) | Integración de entregas y nucleo con Docker | los dos `integrationTest` en verde | `./gradlew … integrationTest --tests '*CU18VerificacionDePrueba*' / '*CU10QrDinamico*'` → `evidencia/r-a-01-integracion.txt` | HECHO |
| H4.M2 (R-A-02) | Goldens del perfil regenerados en Linux y mirados | 2.ª corrida verde | `evidencia/r-a-02-04-goldens-linux.txt` | HECHO |
| H4.M3 (R-A-03) | La clave se cierra aunque se salga con el pedido en vuelo | test en rojo antes y verde después | `flutter test test/unidad/recarga_salir_en_vuelo_test.dart` → `evidencia/r-a-03-en-vuelo.txt` | HECHO |
| H4.M4 (R-A-04) | «Mi cuenta de cobro»: goldens 3 anchos × 2 temas + `meetsGuideline` en 6 estados × 2 temas | verde en Linux; capturas miradas | `evidencia/mi-cuenta-visual/*.png` + `evidencia/r-a-02-04-goldens-linux.txt` | HECHO |
| H4.M5 (R-A-05) | El reporte no da PASS a lo no corrido | reporte corregido | REPORTE (borrador en el scratchpad de la orquestadora) | HECHO |
| H4.M6 (R-A-06) | Estado real de TEST registrado; título del PR al peldaño real | `convierte_hoy=no` en evidencia; título cambiado | `evidencia/r-a-06-estado-en-test.txt` + `gh pr view 591` | HECHO |
| H4.M7 (R-A-07) | Guardas del guion con bash 3.2 y UTF-8 muestran el motivo | exit 5 con mensaje | `/bin/bash` 3.2 → `evidencia/r-a-07-08-guardas.txt` | HECHO |
| H4.M8 (R-A-08) | La semilla no aborta si ya hay cotización de la fecha | «cambios: 0», exit 0 | `evidencia/r-a-07-08-guardas.txt` | HECHO |
| H4.M9 (R-A-09) | EN_REVISION sin «Validar mi cuenta» | test de widget | `mi_cuenta_de_cobro_test.dart` → `evidencia/r-a-piramide-movil.txt` | HECHO |
| H4.M10 (R-A-10) | Dos validaciones simultáneas no dan 500 | test de concurrencia verde | `CU18VerificacionDePruebaTest.concurrencia` → `evidencia/r-a-01-integracion.txt` | HECHO |
| H4.M11 (R-A-11) | Barril Dart de entregas regenerado | exporta los 3 modelos nuevos | `git show HEAD:clientes/dart/entregas/lib/aportaya_cliente_entregas.dart` | HECHO |
| H4.M12 (R-A-13, pasada 2) | Postman de entregas regenerado | `git diff --exit-code -- postman/` limpio | `python3 scripts/generar_postman.py && git diff --exit-code -- postman/` | HECHO |
| H4.M13 (R-A-14, pasada 2) | Goldens de «Mi cuenta de cobro» en la carpeta versionada | verdes sin `--update-goldens` en checkout limpio | `evidencia/r-a-14-goldens-checkout-limpio.txt` (+20, 0 fallas) | HECHO |

R-A-12 (en producción la única barrera es el nombre del perfil) es riesgo residual del patrón existente; queda declarado, sin cambio.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El daemon de Docker de la Mac responde 500 (2026-12-03 20:20) | sin Testcontainers no hay integración contra base real ni goldens de Linux | reintentar; si sigue, PostgreSQL 16 local desechable para el SQL y declarar lo no corrido |
| Sin credenciales de TEST ni SSH | no se puede verificar contra TEST real ni aplicar la semilla | guion idempotente con `--estado` para que Pablo lo corra; declararlo |
| La verificación simulada se cuela en producción | desembolso a cuenta no verificada | `@Profile({"local","test"})` + propiedad + guardia `@Profile("production")` + test |
| Choque con CORR-B en `pantalla_perfil.dart` | conflicto de merge | una fila y un import, declarados |
