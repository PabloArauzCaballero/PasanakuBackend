# F2.L4.M01 — Retiro sin doble aprobacion humana (evidencia)

Confirmado por Pablo 2026-12-10 (retiros sin doble aprobación humana y con step-up en todos): ADR-055/P-09 + D5 («step-up en TODOS los retiros»). Un retiro que pasa los controles
automaticos que ya existen (cuenta destino verificada, enfriamiento, limites CU-40, step-up de quien retira, bloqueos)
nace AUTORIZADA. Peldaño: TESTED (backend, backoffice, esquema aplicado en base local 5433); sin prueba visual ni E2E
Playwright (la pantalla se retiro; los e2e tocados no se ejecutaron).

## Decisiones tomadas (a confirmar con Pablo)
1. `GET /billetera/retiros/{ordenId}` (consultarRetiro) NO se pidio quitar: se conserva como lectura auditada solo para
   AUDITORIA_LEER, sin `puedeDecidir`, `requiereDobleAprobacion` ni `aprobadaPor`. Sin consumidor en backoffice hoy.
2. Contrato nucleo-financiero 1.14.0 -> 2.0.0 (changelog en el yaml). Quedan reservados AP-CU11-10/11/14/17.
3. Se retiro el step-up de operador de nucleo (StepUpDeAprobacion, EvidenciaDeOperador*, clave
   aportaya.step-up.operadores.exigido-desde y env NUCLEO_STEP_UP_EXIGIDO_DESDE del compose): solo servia a la aprobacion.
4. Estado EN_REVISION: sin uso en orden_retiro -> sale del enum Java, de los enums del contrato y del CHECK
   (CK_ESTRECHADOS, consulta previa: SELECT count(*) ... WHERE estado='EN_REVISION' = 0 en la base local).
5. Columna requiere_doble_aprobacion y ck_retiro_doble_aprobacion: se quitan del modelo (.puml + Restricciones.md) y se
   contraen con un CONTRACT nuevo (CONTRAER_F2L4M01, scripts/modelo.py + generar_ddl.py ->
   sql/15_infra/contract_f2l4m01_doble_aprobacion.sql): LOCK, ABORTA si queda una orden EN_REVISION, si no DROP sin CASCADE.
   Es un DROP COLUMN (no habia mecanismo de columnas; se declaro uno). Reversa: restaurar desde pg_dump previo.
6. Permiso RETIRO_APROBAR: sale del seeder minimos (permiso + 2 asignaciones: TESORERIA, OPERATIONS_MANAGER). Las bases
   ya sembradas conservan la fila del permiso (sin DELETE: no se trunca ni se corrige a mano); queda huerfana.
7. Tests borrados por funcionalidad retirada: BilleteraAprobacionWebTest, BilleteraBandejaWebTest, CU11AprobacionTest,
   CU11AprobacionIdempotenciaTest, CU11AprobacionStepUpTest, CU11AprobacionConcurrenciaTest, CU11BandejaTest,
   StepUpYaConfirmado (doble), TopeDeConvivenciaTest; metodos: CU11ProveedorSimuladoTest#sinSegundaFirmaNoSale,
   CU11RechazosTest#rechazaRSEG04 (probaba ck_retiro_doble_aprobacion), EstadoDeRetiroTest#desdeEnRevision,
   CU11ConsultarRetiroTest (elSolicitanteNoDecide, auditoriaNoDecide), ArranqueTest#evidenciaDeOperadorReal.
   Reemplazos: CU11Test#retiroGrandeNaceAutorizado (6000.00 -> AUTORIZADA, 0 EN_REVISION, instruye a EN_PROCESO),
   RetiroPorIdWebTest#noHayRutaDeAprobacion (GET /billetera/retiros y POST .../aprobacion -> 4xx),
   BilleteraFondeoWebTest#retiroGrandeSinUmbral, CU11ConsultarRetiroTest#elSolicitanteLaLee,
   operacion.routes.spec (no hay ruta 'retiros*'), index.spec (sin explicacion de aprobacion).

## DoD grep
```text
grep -rIn "RETIRO_APROBAR\|doble-aprobacion\|aprobarRetiro\|requiere_doble_aprobacion" servicios sql apps docs/catalogo-de-flujos --exclude-dir=node_modules --exclude-dir=build --exclude-dir=generado --exclude-dir=.angular
servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml:47:    (`GET /billetera/retiros`), `aprobarRetiro` (`POST /billetera/ret
servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml:54:    intervencion humana. Desaparecen `aportaya.retiro.doble-aprobacio
servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml:55:    `aportaya.step-up.operadores.exigido-desde` de este servicio. Ret
servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml:56:    y de la columna `orden_retiro.requiere_doble_aprobacion`. Consumi
servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml:115:    (R10-07). (4) `consultarRetiro.puedeDecidir` es `false` para qui
sql/40_reglas/restricciones.sql:2174:-- `orden_retiro.requiere_doble_aprobacion` y `ck_retiro_doble_aprobacion` (el CONTRACT esta en
sql/15_infra/contract_f2l4m01_doble_aprobacion.sql:5:-- Sin ordenes en revision: DROP CONSTRAINT ck_retiro_doble_aprobacion y DROP COLUMN requiere_dob
sql/15_infra/contract_f2l4m01_doble_aprobacion.sql:30:  ALTER TABLE nucleo_financiero.orden_retiro DROP COLUMN IF EXISTS requiere_doble_aprobacion;
sql/15_infra/contract_f2l4m01_doble_aprobacion.sql:31:  RAISE NOTICE 'F2.L4.M01 contract: requiere_doble_aprobacion y ck_retiro_doble_aprobacion quita
```
Restos (9 lineas, todos historicos y justificados): changelog 2.0.0 y entradas 1.x del yaml del contrato (nombran lo retirado),
y el comentario + el script del CONTRACT del esquema (necesariamente nombran la columna y el CHECK que quitan).

## Esquema: aplicar.sql dos veces sobre la base 5433 (que ya tenia la columna)
```text
aplicar.sql corrida 1 rc=0   (NOTICE: F2.L4.M01 contract: requiere_doble_aprobacion y ck_retiro_doble_aprobacion quitados de nucleo_financiero.orden_retiro)
aplicar.sql corrida 2 rc=0
col|0            (columna requiere_doble_aprobacion en orden_retiro)
ck_doble|0       (ck_retiro_doble_aprobacion)
ck_estado|CHECK (... ARRAY['AUTORIZADA','BORRADOR','EN_PROCESO','PAGADA','PENDIENTE','RECHAZADA','REVERSADA'] ...)
en_revision|0
```
Generadores sin diff sorpresa tras regenerar: generar_ddl.py (380 tablas, 602 CHECK), extraer_sql.py, generar_semillas.py
(7914 filas validadas contra el modelo), catalogo_de_datos.py --escribir (436 tablas), generar_catalogo_operaciones.py
(491 operaciones), generar_postman.py, generar_gateway.py (kong sin cambios), matriz_de_pruebas.py, generar_compose.py
(+ --coolify), `yarn build` en packages/simulado (2494 ejemplos), `generarClienteAngular` nucleo-financiero.
```text
python3 scripts/validar_flujos.py -> OK · recarga-y-retiro.yaml: 5 pasos, 3 validos, 5 limite, 5 invalidos ... Sin fallas.
python3 scripts/verificar_criterios.py --servicio nucleo-financiero -> Sin divergencias entre la boveda y el codigo.
```
(docs/CasosDeUso/CU-11 Retirar saldo.md se ajusto: criterios y codigos de aprobacion retirados, criterio nuevo del retiro grande.)

## Tests (salida del runner, conteo de build/test-results)
```text
./gradlew :servicios:nucleo-financiero:test :servicios:nucleo-financiero:webTest :servicios:nucleo-financiero:integrationTest --tests '*CU11*' --tests '*Retiro*' --tests '*Billetera*' --tests '*Socio*' --tests '*CU149*' --tests '*CU17Test' --tests '*CU50Test' --tests '*CUFlujo*' --tests '*Reconciliacion*' --tests '*Arranque*' --tests '*CU10Cotizacion*' --tests '*AutorizacionNegativa*' --tests '*SegundoFactor*' --tests '*Cotizador*' --tests '*CU13*'
BUILD SUCCESSFUL in 2m 5s      (test 144/0 fallos · webTest 156/0 · integrationTest filtrado 259/0)
./gradlew :servicios:identidad:integrationTest --tests '*CU135*' --tests '*CU04*'
BUILD SUCCESSFUL in 24s        (identidad: 89 tests, 0 fallos)
packages/simulado: yarn test:front -> 532 passed (532)
apps/backoffice: yarn typecheck -> exit 0 ; yarn test:front -> Test Files 224 passed, Tests 1653 passed ; yarn test:a11y -> 50 files, 106 passed ; yarn lint -> TODO OK
```

## Gates a mano
```text
./gradlew testBarrido (--continue): nucleo-financiero e identidad OK. FALLA servicios:cumplimiento:testBarrido
   "BarridoTest > tamano-archivo: ningun archivo llega a 300 lineas" (cumplimiento: fuera de mi alcance, otro agente).
python3 scripts/verificar_criterios.py -> 6 FALLAS, todas CU-02 cumplimiento (cuatro ojos PEP; otro agente). CU-11 limpio.
python3 scripts/verificar_matriz_negativa.py -> FALLA cumplimiento: 6 huecos > tope 5. Igual con mis cambios guardados
   (git stash) que sin ellos: preexistente, no es de nucleo-financiero (huecos=0).
spotlessApply: ejecutado (sin cambios pendientes).
```

## Archivos
Borrados (backend): 8 main de nucleo-financiero (StepUpDeAprobacion, BandejaDeRetiros, ReciboDeAprobacion, ActoDeOperador,
AprobacionDeRetiroRepositorio, BandejaDeRetirosRepositorio, EvidenciaDeOperador, EvidenciaDeOperadorJwt) + 9 tests (arriba).
Borrados (backoffice): carpeta apps/backoffice/src/app/rutas/operacion/retiros/ (15 archivos), e2e/retiro-aprobacion.e2e.ts,
e2e/aceptacion/f5-retiro.aceptacion.e2e.ts. Borrados (simulado): ejemplos aprobarRetiro.json, listarRetirosEnRevision.json.
Modificados: ver `git status` (CU11RetirarSaldo, ResolucionDeRetiro, SolicitudDeRetiro, CU11InstruirRetiro, ConsultarRetiro,
EstadoDeRetiro, LecturaDeRetiro, OrdenRetiroRepositorio, LecturaDeRetiroRepositorio, CU149RetirarSaldoDelSocio,
BilleteraController, FondeoDeLaBilletera, MapeoDeBilletera, RetiroDeOperaciones, application.yml, nucleo-financiero.yaml,
docs/entidades/10_billetera_custodia.puml, docs/Restricciones.md, scripts/modelo.py, scripts/generar_ddl.py, scripts/generar_compose.py,
scripts/generar_postman.py, semillas dev/minimos/volumen y su sql generado, catalogos generados, postman, docker-compose.coolify.yml,
tests de nucleo-financiero/identidad, y en backoffice: menu, secciones, rutas, tablero, explicaciones, errores y sus specs, e2e).
Nuevo: sql/15_infra/contract_f2l4m01_doble_aprobacion.sql.

## A medias / no cubierto
- La rama de abortar del CONTRACT (queda una orden EN_REVISION) no se ejercito: el CHECK nuevo impide crear una; el dato
  de TEST/produccion hay que contarlo con la consulta previa antes de promover (estrechar el CHECK falla igual si hay una).
- E2E Playwright de backoffice (shell, visual-carril-b, visual-roles, f5-pendientes) editados, NO ejecutados; sin capturas
  (el cambio quita una pantalla; no hay prueba visual de las pantallas afectadas, p. ej. menu Operacion y tablero).
- Cross-servicio: identidad.yaml sigue declarando los actos de step-up APROBAR_RETIRO/RECHAZAR_RETIRO (identidad, fuera de
  alcance). Columna orden_retiro.aprobada_por queda sin escritura ni lectura (se podria contraer en otra fila).
- El paso instruir-pago del flujo sigue «sin cablear» (F3.S5.M2): la orden nace AUTORIZADA pero ningun trabajo la instruye
  en produccion; «avanza sin intervencion humana» queda demostrado hasta AUTORIZADA y contra instruirPago directo (CU11Test).
- No se probaron los tres viewports/temas ni consola/red en navegador.
