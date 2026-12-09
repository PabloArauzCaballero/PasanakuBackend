# Plan — Tanda 2, lote L2 (garantía y entregas)

- Actualizado: 2026-11-23 · Repo: `PasanakuBackend` · `dev`: `3debc917`; promovido a `test` por #498 (`5dca19d6`) · Predecesor: plan de correcciones
  (`docs/trabajo/2026-11-21-plan-correcciones/PLAN.md`, H1 = F1, H2 = F2) y su anexo
  `anexos/ANEXO-L2-garantia-entregas.md`. Decisiones: `docs/trabajo/2026-11-20-auditoria-consolidado/DECISIONES.md`.
- Resultado observable: en `entregas` no queda camino para subastar un cupo ni comprar/vender el derecho a cobrar un
  turno (D-L2-1, tanda 7); el número de cuenta bancaria se cifra solo en el servidor; y las correcciones F1/F2 del
  anexo L2 que caben en `servicios/garantia` y `servicios/entregas` quedan en PR hacia `dev`.
- Kill-test: (1) `POST /api/v1/entregas/subastas` con un token válido devuelve algo distinto de 410; (2) un
  `POST /cuentas-bancarias` con `numeroCifrado` en el cuerpo se acepta; (3) `grep -rn 'class SubastaDelCupo' servicios`
  encuentra algo; (4) el piso de ramas de `entregas` (0.71) se baja para que el CI pase.


> Normalizado al formato de la regla 20 el 2026-12-02 (EJEC-16, ver
> [../2026-12-02-ejec16-planes-malformados/REPORTE.md](../2026-12-02-ejec16-planes-malformados/REPORTE.md)).
> Solo cambió la forma: IDs renumerados a `H<n>.S<n>.M<n>` (el ID original queda entre paréntesis
> al inicio de la microtarea), encabezados de subtarea agregados y la celda de estado partida en
> «Nota de normalización» + estado. Ningún estado cambió: los 12 HECHO coinciden con «Completado» del REPORTE.md (AVANCE 12 / 22). La fila H1.S2.M8 agrupa siete IDs del anexo como en el original; no se partió para no alterar el conteo del REPORTE (ver deuda en el reporte de EJEC-16).

## Alcance

- IN: `servicios/garantia/**`, `servicios/entregas/**`; `docs/entidades/*.puml`, `contratos/**`, `pactos/**` solo
  de garantía y entregas; esta carpeta; filas de la sección de garantía/entregas de `docs/Restricciones.md`.
- OUT: `plataforma/**`, `apps/**`, `packages/**`, `clientes/**`, `sql/` a mano, `.github/**`, `build.gradle*` raíz,
  contratos y modelos de otros servicios. Lo que haga falta ahí se describe en el `REPORTE.md` y en el PR.
- Ambigüedades registradas:
  - AMB-1. Retiro de operaciones consumidas por otros (regla 98.1.3): la app móvil (L6) y `nucleo-financiero` (L1)
    todavía llaman a operaciones de subasta y mercado. Supuesto: **expandir/contraer**. En este lote las
    operaciones quedan en el contrato marcadas `deprecated` y responden `410` con código estable; el contrato
    no se achica hasta que los consumidores las suelten. Confirmar con Pablo en el PR.
  - AMB-2. Cesiones ya liquidadas en TEST (datos sintéticos, P-14): el fondeo sigue pagándole al cesionario de
    una cesión LIQUIDADA anterior al retiro, para no pagar dos veces el mismo turno. Confirmar con Pablo.

## H1 — Lote L2 (F1 y F2 en garantía y entregas)

**CA:** Dado `dev` con los PR del lote mergeados, cuando se busca la subasta, el mercado de turnos, el
`numeroCifrado` del cliente y las demás vías del anexo L2, entonces no existen o están cerradas con su prueba.
**DoD:** cada PR con CI verde y la salida pegada en `evidencia/`.
**Estado:** A MEDIAS (PRs #419, #421, #422, #424, #429, #459, #462, #463, #471, #472, #474, #477 y #490 mergeados en `dev`; promoción a `test` por #498)

### H1.S1 — Retiro de la cesión de turno (D-L2-1)

**CA:** Dado cualquier usuario, cuando intenta subastar, pujar, publicar o comprar un turno, entonces recibe 410
con código estable y no se escribe nada. **DoD:** `webTest` + `test` de entregas en verde; CI del PR en verde con
los pisos de cobertura sin cambios. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando) | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | (L2.S1.M1) Retirar subasta (CU-64 por subasta) y mercado de ofertas (CU-130): casos de uso, repositorios, adaptadores, trabajo programado, configuración y pruebas; las operaciones quedan `deprecated` y responden 410 | Las 10 operaciones responden 410 `AP-ENT-RETIRADA`; `grep -rln 'SubastaDelCupo\ | GestionDeOfertas' servicios/entregas/src` vacío | `./gradlew :servicios:entregas:test :servicios:entregas:webTest` + grep | (evidencia/L2.S1.M1-retiro-cesion.txt; `integrationTest` lo corre el CI) | HECHO |
| H1.S1.M2 | (L2.S1.M2) Contracción del contrato y del modelo (borrar las operaciones del OpenAPI y las tablas `subasta_cupo`, `puja_subasta`, `oferta_turno`, `cesion_derecho`) | Las operaciones y tablas no existen | Regeneración DDL + deriva | DECISION_REQUIRED (acción destructiva sobre datos compartidos, regla 97.3.6): ¿Pablo autoriza DROP de subasta_cupo, puja_subasta, oferta_turno y cesion_derecho en TEST/prod, con backup restaurado y conteo previo? Triage 2026-12-08: subasta_cupo, puja_subasta y oferta_turno no aparecen en servicios/*/src/main; cesion_derecho SIGUE leída (solo lectura) por entregas/infraestructura/CesionRepositorio.java:22 vía RegistroDelFondeo, así que antes del DROP hay que retirar esa lectura (cambio de código con su test, no hecho). Se contraería con el mecanismo CONTRAER_* de scripts/modelo.py (aborta si hay filas) · actualización 2026-12-08 (D12 decidida: subastas retiradas, primero contrato y después base con respaldo): qué anda: las 10 operaciones y sus esquemas salieron del OpenAPI de entregas 3.0.0, derivados regenerados, test 69/0 y webTest 110/0 (#790, impl3-decisiones-producto/evidencia/H3-retiro-contrato.txt); qué no anda: las tablas subasta_cupo, puja_subasta, oferta_turno y cesion_derecho siguen en el esquema; qué falta: conteo de filas vivas en TEST con respaldo restaurado, resolver cesiones vivas, retirar CesionRepositorio (lee cesion_derecho y manda sobre el beneficiario: retirarlo sin ese conteo podría pagar dos veces), y después CONTRAER_* de scripts/modelo.py con deriva en verde; dónde quedó: rama de #790 ya en dev, compila. Ya no hay decisión pendiente: lo que resta es acción destructiva sobre datos compartidos (regla 97.3.6) que exige acceso a TEST · actualizacion 2026-12-09 (D27): QUE ANDA: las cuatro tablas salieron del modelo, el contract aborta con filas y las borra vacias, base nueva y base vieja convergen (M3-M7). QUE NO ANDA: TEST sigue con las tablas hasta que una persona corra el procedimiento del REPORTE (acceso a TEST + respaldo). QUE FALTA: ese procedimiento (conteo previo = 0 ANTES de desplegar M3). DONDE QUEDO: rama claude/dec2-subastas-20261209, compila | A MEDIAS |
| H1.S1.M3 | (D27 paso 1, expandir) Retirar la lectura de `cesion_derecho` en entregas: `CesionRepositorio` fuera, `RegistroDelFondeo` crea la entrega siempre a nombre del beneficiario del turno | `grep -rn CesionRepositorio servicios/entregas/src` vacío; con cero cesiones el resultado de la entrega no cambia (misma entrega, mismo destino) | `./gradlew :servicios:entregas:test :servicios:entregas:integrationTest --tests '*CU133*' --tests '*CU22*' --tests '*CU28*'` | Precondición de despliegue: conteo de `cesion_derecho` = 0 en TEST ANTES de desplegar este código (con filas vivas el destino cambiaría). Se retira el test `cesionDelDerecho` de CU28 porque prueba el comportamiento retirado (D27) HECHO (evidencia/D27-M3-lectura-cesion-retirada.txt: test 69/0, integrationTest 175/0) |
| H1.S1.M4 | (D27 paso 2, contraer) Las cuatro tablas fuera del modelo (`.puml`, Restricciones, función `fn_ent_usuario_beneficiario` sin la rama de cesión) y bandera `CONTRAER_L2S1M2` en `scripts/modelo.py` que emite un contract que aborta si hay filas y hace DROP sin CASCADE | Una base nueva no las crea; una base con filas aborta sin borrar; sin filas las borra | psql sobre Postgres 5433: base con las tablas y 0 filas → DROP; con 1 fila sintética → aborta · evidencia/D27-M6-aplicar.txt (con 1 fila sintetica ABORTA y las 4 tablas siguen; sin filas las borra; base nueva no las crea) y D27-M4-suites-entregas.txt (test 69/0, webTest 110/0, integrationTest 225/0). Tests retirados con las tablas: CU22PozoYMercadoRechazosTest.rechazaRDES04/05 (sus restricciones se fueron con ellas) | HECHO |
| H1.S1.M5 | (D27 paso 3) Regenerar DDL, GRANTs, catálogo de datos, metadata, jOOQ y clientes sin diff residual | Los generadores no dejan diff; `testBarrido` y `verificar_criterios.py` en verde | los comandos de CI a mano (ver REPORTE) · evidencia/D27-M5-gates.txt: generar_ddl, catalogo_de_datos --escribir, inyectar_metadata, generateOpenApiClients, postman, verificadores y spotlessCheck en exit 0; testBarrido BUILD SUCCESSFUL. jOOQ no se versiona: se genera desde la base 5433 ya contraida y entregas compila | HECHO |
| H1.S1.M6 | (D27 paso 4) `aplicar.sql` desde cero en Postgres real + deriva + conteos; y sobre una base «vieja» (con las tablas) | 0 errores; tablas ausentes; sin deriva | `psql -f aplicar.sql` + consultas de verificación · evidencia/D27-M6-aplicar.txt y D27-M6-verificacion.txt: 0 errores en base vieja migrada y en base desde cero, mismas 485 tablas, sin tabla del modelo ausente, verificaciones.sql sin filas, semillas 2.a corrida 154=154 | HECHO |
| H1.S1.M7 | (D27 paso 5) Procedimiento para TEST en el REPORTE (pg_dump, restauración probada en base descartable, conteo previo = 0, aplicación). NO se ejecuta contra TEST | El procedimiento está escrito y su restauración se probó acá en una base descartable | pg_dump + restore + conteos locales · evidencia/D27-M7-ensayo-respaldo.txt (pg_dump + pg_restore en base descartable local, mismas tablas y conteos); el procedimiento para TEST esta en el REPORTE | HECHO |

### H1.S2 — Seguridad (F1.L2)

| ID | Microtarea | CA (binario) | DoD (comando) | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S2.M1 | (F1.L2.M07) `numeroCifrado` fuera del contrato de entrada; cifrado solo en servidor con clave propia | Un cuerpo con `numeroCifrado` → 400; ida y vuelta del cifrado coincide | `webTest` del rechazo + unitaria de ida y vuelta + arranque sin llave | (#421 + #463; evidencia/F1.L2.M07-llave-cifrado.txt) | HECHO |
| H1.S2.M2 | (F1.L2.M05) Retirar `POST /desembolsos/{id}/respuesta` (acreditación humana) | 410 y sin `desembolso_acreditado` | `webTest` | (evidencia/F1.L2.M05-desembolso-sin-humano.txt) | HECHO |
| H1.S2.M3 | (F1.L2.M09) Retirar `POST /entregas` legacy y `EFECTIVO_ORGANIZADOR` | 410; el método no existe en contrato ni modelo ni en bases existentes | `webTest` + psql | (#424 + #463; evidencia/punto2-check-estrechado.txt) | HECHO |
| H1.S2.M4 | (F1.L2.M02) Retirar la cobertura manual del fondo con datos del cuerpo | 410, sin escritura | `webTest` garantía | (endpoint 410 y código retirado #472; `SOLICITADA` fuera del CHECK #477, evidencia/F1.L2.M02-check-estrechado.txt; falta `aprobadaPor`/`EntradaCobertura` del contrato y la tabla `politica_cobertura`, que es DECISION_REQUIRED: destructiva sobre datos compartidos, la eleva el coordinador) · triage 2026-12-08 (impl4): no abordada; falta aprobadaPor y EntradaCobertura del contrato y la tabla politica_cobertura (destructiva sobre datos compartidos, sin acceso a TEST) · actualizacion 2026-12-09 (D27): QUE ANDA: la ruta POST /incumplimientos/{id}/cobertura, EntradaCobertura (aprobadaPor), SalidaCobertura y el metodo del controlador salieron; garantia 2.0.0; test 69/0 y webTest 65/0 (evidencia/D27-H1.S2.M4-cobertura-fuera-del-contrato.txt); QUE NO ANDA: la tabla politica_cobertura sigue y FondoRepositorio la lee (sin decision de Pablo que autorice su DROP: D27 no la nombra); QUE FALTA: esa decision | A MEDIAS |
| H1.S2.M5 | (F1.L2.M03) Devolución del fondo sin `grupoCerrado`/`deudasVivas` del cuerpo | La API no decide con esos campos | `webTest` | endpoint 410 AP-CU29-06 sin efecto (GarantiaControllerWebTest, parte de garantia webTest 66/0 el 2026-12-08, evidencia/cierre-20261208-respaldo-suites.txt y F1.L2.M02-M03-F2.L2.M04-garantia.txt). El disparo por el sistema es F3.L2.M06 (otra microtarea); el esquema EntradaDevolucionFondo sigue en el yaml como cuerpo del 410 | HECHO |
| H1.S2.M6 | (F1.L2.M10) `saldoRetenido` fuera de la entrada del desembolso | Campo fuera del contrato | `webTest` | (diseño en REPORTE; falta la operación de L1) · triage 2026-12-08 (impl4): no abordada; depende de la operación de L1 que entrega el saldo retenido, que no existe (regla 65: se simularía su contrato en tres niveles, no se hizo en esta sesión) | · actualizacion 2026-12-09 (dec3): el servidor ya decidia la retencion desde el fondeo (R2, EJEC10, `CU28SeparacionYRetencionTest`); `saldoRetenido` sale del contrato de entregas (4.0.0, contraccion incompatible declarada, regla 98.1.3; ningun consumidor lo enviaba: busqueda en apps/, packages/, clientes/, servicios/). `DesembolsosControllerWebTest` 11/0: sin el campo llega (201); con `saldoRetenido` true o false → 400 y el caso de uso no se invoca; evidencia/F1.L2.M10-saldo-retenido-fuera-del-contrato.txt en docs/trabajo/2026-12-09-dec3-tanda2. No cubierto: el puerto `RetencionDelPozo` hacia nucleo-financiero (la operacion de L1 sigue sin existir; es otra fila) y los clientes externos fuera del monorepo | HECHO |
| H1.S2.M7 | (F1.L2.M04) Importes de entrada sin signo; disolución y reemplazo con cifras de sus dueños | Un negativo → 400; los totales salen de sus dueños | `webTest` | (sin signo HECHO; cifras de sus dueños pendiente) · triage 2026-12-08 (impl4): no abordada; las cifras de disolución y reemplazo deben venir de sus dueños (aportes, nucleo-financiero) y eso es un contrato nuevo entre servicios | A MEDIAS |
| H1.S2.M8 | (F1.L2.M01, M06, M08, M11–M14) Ver anexo; dependen de plataforma (token de servicio, cliente único) o del rediseño | — | — | triage 2026-12-08 (impl4): no abordada; el anexo la hace depender de plataforma (token de servicio, cliente único), fuera del alcance del carril | TODO |

### H1.S3 — Retiro (F2.L2)

| ID | Microtarea | CA (binario) | DoD (comando) | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S3.M1 | (P3.M1) CU-22: la entrega nace solo del fondeo; retiro de `CU22LiquidarEntrega.liquidar/ejecutar`, `LiquidacionDeEntrega` y la ficha CU-22 reescrita | `grep -rn "liquidar(\ | LiquidacionDeEntrega" servicios/entregas/src` vacío; los 3 escenarios de CU-22 con su prueba | `test` + `webTest` + verificadores locales; `integrationTest` en el CI del PR | (#471 mergeado con CI verde, incluidos «Los cinco corredores»; evidencia/punto3-cu22-sin-liquidacion.txt) | HECHO |
| H1.S3.M2 | (F3.L2.M14) Parámetros del modelo A obligatorios y sin valor por defecto (parte de garantía) | Con el modelo A encendido, falta un parámetro → no arranca y el error lo nombra; apagado, arranca como hoy | `ParametrosDelModeloATest` + semillas en base nueva | (parte de garantía) cierre 2026-12-08: ParametrosDelModeloATest 6/0; semillas mínimas en base nueva ×2: 0 errores, conteos iguales, sin política inferida (evidencia/cierre-20261208-modeloA-garantia.txt). Fuera de esta fila: integración de entregas (F3.L2.M05/M07) y valores financieros del modelo A → DECISION_REQUIRED (97.5.4: aprobar valores con procedencia) | HECHO |
| H1.S3.M3 | (F2.L2.M09) Mercado de ofertas | Se resuelve con L2.S1.M1 | — | (con L2.S1.M1) | HECHO |
| H1.S3.M4 | (F2.L2.M01) Respaldo empresarial en entregas | `grep -rn Respaldo servicios/entregas/src` vacío | suites | (local verde, evidencia/F2.L2.M01-sin-respaldo-entregas.txt) · cierre 2026-12-08: grep vacío y entregas test 69/0 + webTest 111/0 (evidencia/cierre-20261208-respaldo-grep.txt, cierre-20261208-respaldo-suites.txt); integración NO COMPROBADO local (sin Docker), la valida el CI del PR | HECHO |
| H1.S3.M5 | (F2.L2.M02) Respaldo empresarial en garantía | Rutas `/garantia/respaldo/*` 410 | suites | (evidencia/F2.L2.M02-sin-respaldo-garantia.txt) · cierre 2026-12-08: grep vacío, garantia test 64/0 + webTest 66/0 con RespaldoRetiradoWebTest (6×410 y 6×401) (evidencia/cierre-20261208-respaldo-*.txt); integración NO COMPROBADO local; precondición en TEST: evidencia/F2.L2.M02-vigentes-respaldo.sql | HECHO |
| H1.S3.M6 | (F2.L2.M04) Aval entre participantes | 410 y sin código | suites | DECISION_REQUIRED (destructiva, 97.3.6): ¿Pablo autoriza DROP de aval_participante y ejecucion_aval? Código retirado y CU-26 RETIRADO (410); consulta de uso previa lista en evidencia/F2.L2.M04-uso-tablas-aval.sql (hay que correrla en TEST). Columnas ligadas a contraer con sus dueños: identidad.referencia_personal.acepta_ser_avalista y grupos.configuracion_grupo.requiere_avalista · cierre 2026-12-08 (D13, decisiones-pablo): aval retirado, ejecutar responde 410 AP-CU26-08 sin preguntar a cumplimiento; implementado en #790 (docs/trabajo/2026-12-08-impl3-decisiones-producto/evidencia/H2.M1-aval-410.txt) y re-corrido: IncumplimientosControllerWebTest 11/0 (docs/trabajo/2026-12-08-impl4-tanda2/evidencia/H1.M1-aval-410.txt). El DROP de aval_participante/ejecucion_aval y las columnas ligadas es paso 2 con sus dueños, fuera del CA de esta fila | HECHO |

### H1.S4 — Entrega automática al cobrarse el turno (F3.L2.M01)

**CA:** Dado un periodo cuyo recaudo `aportes` avisa como listo y un turno conocido para ese periodo, cuando llega el
aviso (una o varias veces, antes o después de los turnos), entonces `entregas` fondea ese turno una sola vez sin que
nadie lo pida a mano. **DoD:** pruebas unitarias en los tres niveles contra dobles (regla 65) + integración con base
real en el CI del PR + DDL regenerado sin deriva. **Estado:** A MEDIAS (las cinco microtareas HECHO contra dobles; falta la integración con los productores reales, que no existen). Diseño:
[evidencia/F3.L2.M01-diseno-entrega-automatica.md](evidencia/F3.L2.M01-diseno-entrega-automatica.md). Los productores
(`aportes.periodo_recaudado`, `grupos.turnos_asignados`) no existen: se trabaja contra dobles de sus pactos.

| ID | Microtarea | CA (binario) | DoD (comando) | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S4.M1 | (F3.L2.M01.a) Tabla `entregas.turno_del_grupo` en el modelo y DDL regenerado | La tabla existe con `periodo_id` único y sin FK a otro esquema | `generar_ddl.py` + aplicar en psql 5433 + deriva | (evidencia/F3.L2.M01.a-turno-del-grupo.txt; `verificar_boveda` TODO OK; el README y los planes pasan a 351 tablas porque `verificar_boveda` lo exige) | HECHO |
| H1.S4.M2 | (F3.L2.M01.b) Copia de turnos: aplica `grupos.turnos_asignados` una vez por evento y solo con versión mayor | Duplicado y versión vieja no escriben | `test` (unitaria) + `integrationTest` (local contra Postgres real; el CI lo repite con Testcontainers) | (`AplicarTurnosAsignadosTest` 2/2 y `CU133EntregaAutomaticaTest.versionesDeTurnos`; evidencia/F3.L2.M01-integracion-local.txt y F3.L2.M01.bc-sql-saga-y-copia.txt) | HECHO |
| H1.S4.M3 | (F3.L2.M01.c) Fondeo automático al consumir `aportes.periodo_recaudado` (clave `fondeo-auto-<periodoId>`; saga en `entregas.estado_saga`; sin turno conocido o aportes caído → el barrido reintenta) | Correcto, duplicado, fuera de orden y aportes caído dan un solo fondeo | `test` (unitaria, tres niveles) + `integrationTest` (local contra Postgres real; el CI lo repite) | (`EntregaAutomaticaTest` 11/11, `CU133EntregaAutomaticaTest` 6/6; evidencia/F3.L2.M01-integracion-local.txt) | HECHO |
| H1.S4.M4 | (F3.L2.M01.d) Bordes Kafka de los dos eventos, apagados por omisión hasta la decisión del método de desembolso | Un mensaje sin cabecera o campo se rechaza; la lectura del pacto coincide | `test` de los consumidores con los ejemplos de los pactos | (`PactosDeLaEntregaAutomaticaTest` 5/5; evidencia/F3.L2.M01-suites.txt) | HECHO |
| H1.S4.M5 | (F3.L2.M01.e) (no previsto, apareció en la integración) `incidencia_entrega.reportada_por` admite NULL: la incidencia que abre el sistema no tiene persona | Un fondeo automático con faltante abre su incidencia sin violar la FK | `CU133EntregaAutomaticaTest.graciaVencidaYDespuesCompleto` contra Postgres real + DDL regenerado | (falló con `fk_incidencia_entrega_reportada_por` antes del cambio y pasa después; evidencia/F3.L2.M01-integracion-local.txt y F3.L2.M01-boveda-y-esquema.txt) | HECHO |
| H1.S4.M6 | (F3.L2.M01.f) (pedido del coordinador sobre M01.e) La incidencia guarda su `origen` (`PERSONA`\ | `SISTEMA`) y R-DES-06 exige autor salvo origen SISTEMA | Persona sin autor, sistema con autor y fila vieja sin autor se rechazan; sistema sin autor y persona con autor se aceptan | psql de los seis casos + `CU22PozoYMercadoRechazosTest.rechazaRDES06` + integración | (evidencia/F3.L2.M01.f-rdes06-origen.txt; F3.L2.M01-integracion-local.txt) | HECHO |

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Pruebas con Testcontainers no corren acá (sin Docker) | La cobertura del CI usa `integrationTest` | Se mide en el CI del PR; localmente se corren `test` y `webTest` |
| Retenciones de pujas o compras en curso en TEST | Saldo sintético retenido sin liberar | Consulta previa al despliegue en el PR; liberación por la operación de nucleo |
| Consumidores fuera de alcance (app, nucleo) | Romper su build si se achica el contrato | Expandir/contraer (AMB-1) |
