# Plan — Tanda 2, lote L1 (`aportes` y `nucleo-financiero`)

- Actualizado: 2026-11-23 · Repo: `PabloArauzCaballero/PasanakuBackend` · `dev` actual: `3debc917`; promovido a `test` por #498 (`5dca19d6`).
- Predecesor: [plan de correcciones](../2026-11-21-plan-correcciones/PLAN.md) · anexo [L1](../2026-11-21-plan-correcciones/anexos/ANEXO-L1-aportes-nucleo-financiero.md) · #411 (mayor en la base) · #412 (actor del token, `CuatroOjos`)
- Resultado observable: en `aportes` y `nucleo-financiero`, ningún cuerpo de petición decide una identidad, un aprobador, un canal o un importe que el servidor puede leer; los logs no llevan importes; los hechos de dinero quedan protegidos por la base.
- Kill-test: un `POST /billetera/reversos` con `autorizadaPor` inventado que reverse una transacción; un `POST /aportes/obligaciones/{id}/pagos` con `monto=1.00` que marque pagada una cuota de 100.00.

> Normalizado al formato de la regla 20 el 2026-12-02 (EJEC-16, ver
> [../2026-12-02-ejec16-planes-malformados/REPORTE.md](../2026-12-02-ejec16-planes-malformados/REPORTE.md)).
> Solo cambió la forma: IDs renumerados a `H<n>.S<n>.M<n>` (el ID original queda entre paréntesis
> al inicio de la microtarea), encabezados de subtarea agregados y la celda de estado partida en
> «Nota de normalización» + estado. Ningún estado cambió: los 12 HECHO coinciden con «Completado» y «Cerrado desde el reporte original» del REPORTE.md (AVANCE 12 / 20).

## Alcance
- IN: `servicios/aportes/**`, `servicios/nucleo-financiero/**`, `contratos/**` y `pactos/**` de esos dos servicios, `docs/entidades/*.puml` de esos dos servicios, sección propia de `docs/Restricciones.md`, esta carpeta.
- OUT: `plataforma/**`, `.github/**`, `build.gradle*` raíz, `docker-compose*.yml` raíz, `apps/**`, `packages/**`, servicios ajenos (`entregas` CU28/CU22 loguean importes: se anota, no se toca).
- Ambigüedades: AMB-L1-3 (bloqueo judicial humano) — supuesto del anexo: sí, con dos personas; confirmar con Cumplimiento.

## Reglas de ejecución de este carril
- Un PR por microtarea o grupo con causa común, rama `correcciones/tanda2-l1-<tema>`, hacia `dev`, con `Largo plazo:`.
- Pruebas Testcontainers: `NO COMPROBADO — requiere Docker`; las invariantes de base se prueban con `psql` en 5433.
- Un build de Gradle a la vez.

## H1 — F1 del lote L1 (seguridad, dinero, trazabilidad)
**CA:** Dado cualquier endpoint de `aportes`/`nucleo-financiero` del anexo F1, cuando se lo llama con datos inventados en el cuerpo, sin propiedad o sin permiso, entonces responde 4xx sin efecto.
**DoD:** pruebas web dirigidas en verde (`./gradlew :servicios:<s>:test`), `spotlessCheck` y `testBarrido` en verde, CI del PR en verde.
**Estado:** EN CURSO

### H1.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD (comando) | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | (L1.M00) CU10/CU12/CU21 sin importes en logs; CU10 bajo 300 líneas formateado (F4.L1.M02 parte, pedido explícito) | Ningún `monto={}` en logs de los dos servicios; `spotlessCheck` y `testBarrido` en verde en `nucleo-financiero` | `grep -rn 'monto={}' servicios/{aportes,nucleo-financiero}/src/main` vacío · `./gradlew :servicios:nucleo-financiero:spotlessCheck :servicios:nucleo-financiero:testBarrido :servicios:aportes:testBarrido` | (`evidencia/M00-logs-sin-importes.txt`; CU10 ya estaba en 281 líneas y formateado en `dev` por f7f83a97) | HECHO |
| H1.S1.M2 | (F1.L1.M03) Reverso en dos pasos: solicitar y autorizar desde dos tokens (`CuatroOjos`) | `autorizadaPor` no existe en el contrato; el mismo usuario no autoriza su solicitud | pruebas web de matriz negativa + `grep autorizadaPor contratos/nucleo-financiero*` vacío | PR #425 (`evidencia/M03-*`) | HECHO |
| H1.S1.M3 | (F1.L1.M11) Cobro sin canal/monto/referencia/recargo/proveedor del cuerpo | cuerpo con `monto` → 400 por campo no declarado | prueba web por campo prohibido | la app migró a `pagarCuotaConSaldo` en #460; falta contraer el contrato y borrar `cobrarAporte`. Evidencia `evidencia/M11 · triage 2026-12-08 (impl4): qué falta sigue igual y no es de código: aportes.yaml:70-74 deja cobrarAporte vivo para la app móvil ya desplegada por decisión de Pablo (2026-11-23) y exige antes que ninguna versión activa lo llame, cosa que no se puede comprobar desde esta sesión; al retirarlo (contrato, controlador, 25 pruebas que lo usan como fixture) hace falta fecha de retiro y telemetría de versiones. Qué anda: pagarCuotaConSaldo y el rechazo de lo que fija el servidor · cierre 2026-12-09 (D28, Pablo: se retira ya, 410 con mensaje de actualizar la app): `cobrarAporte` salió del OpenAPI de aportes (2.0.0, incompatible a propósito) y del controlador; la ruta `POST /aportes/obligaciones/{id}/pagos` responde 410 AP-CU21-11 sin efecto (CobroRetiradoWebTest 4/0: app vieja, límite, sin sesión 401, sin permiso 403). Las pruebas que la usaban como fixture pasaron a `pagarCuotaConSaldo` (aportes test 97/0 y webTest 124/0, auditoría 66/0 y 82/0); clientes, simulado, catálogos y postman regenerados y `grep cobrarAporte apps/movil packages` vacío (docs/trabajo/2026-12-09-dec2-contratos/evidencia/H2.S1.M1-M3.txt). `pagarCuotaConSaldo` intacta | HECHO |
| H1.S1.M4 | (F1.L1.M01) Esquema `Importe` en los contratos de entrada | `monto` negativo → 400 en reembolso | prueba web `PagosController` | `aportes`, `nucleo-financiero` y las tres llamadas de la app integradas en #458/#480; promovido a `test` por #498 | HECHO |
| H1.S1.M5 | (F1.L1.M07) BOLA en `aportes` | recurso ajeno → 404; morosos/primera-cuota/recaudo solo con identidad de servicio | matriz negativa web | estado/reembolso (#458) e identidad de servicio (#483) integrados en `dev` y promovidos por #498; queda retirar `ENTREGA_EJECUTAR` del recaudo después de validar consumidores en TEST (`evidencia/M07b-*`) · triage 2026-12-08 (impl4): no abordada; retirar ENTREGA_EJECUTAR del recaudo exige validar en TEST que los consumidores usan la identidad de servicio, y esta sesión no tiene acceso a TEST · cierre 2026-12-09 (dec3-tanda2-2): paso 3 (contraer) aplicado: consultarRecaudoDelPeriodo ya no acepta ENTREGA_EJECUTAR, solo SERVICIO_ENTREGAS/SERVICIO_GARANTIA. Consumidores verificados: entregas y garantia llaman con CredencialDeServicio (Bearer de servicio, sin credencial no sale la peticion; RecaudoPorHttp). webTest de aportes completo en verde, con ENTREGA_EJECUTAR → 403 en la matriz negativa (IdentidadDeServicioWebTest 17/0, RecaudoWebTest 3/0, CuotasDelPeriodoWebTest 7/0) y tests de los adaptadores de entregas y garantia en verde (docs/trabajo/2026-12-09-dec3-tanda2-2/evidencia/M5-aportes-webtest.txt). Verificado a nivel de contrato y adaptadores; el recorrido en TEST (credenciales de servicio cargadas en TEST) lo hace el orquestador desde la Mac | HECHO |
| H1.S1.M6 | (F1.L1.M06) La firma del webhook cubre el timestamp | reenvío con timestamp nuevo → 401 | prueba unitaria tres niveles + web CU100 | PR #430 (`evidencia/M06-*`) | HECHO |
| H1.S1.M7 | (F1.L1.M05) Secreto del webhook obligatorio, sin literal en `src/main` | arranque sin variable falla | prueba de arranque + grep | PR #450 (`evidencia/M05-*`); ArranqueTest con Docker NO COMPROBADO | HECHO |
| H1.S1.M8 | (F1.L1.M13) Sello del cierre diario con saldos, moneda y sello anterior | alterar saldo cambia el sello | prueba unitaria | PR #436 (`evidencia/M13-*`) | HECHO |
| H1.S1.M9 | (F1.L1.M10) Bloqueo judicial con permisos propios y segregación | sin permiso → 403; mismo registrador no levanta | pruebas web | #458 (registrado_por, cuatro ojos, liberacion) + PR de permisos y ruta HTTP (`evidencia/M10-*`, `evidencia/M10b-*`) | HECHO |
| H1.S1.M10 | (F1.L1.M10c) `GET /billetera/bloqueos` para el backoffice (pedido del coordinador) | sin REGISTRAR ni LEVANTAR → 403; página por cursor estable; quien registró → `puedeLevantar=false` | `BloqueoListadoWebTest` + `CU17ListadoTest` | en #488; #493 añadió la bandeja de backoffice. Ambos están en `dev` y promovidos a `test` por #498 (`evidencia/BLOQUEOS-*`) | HECHO |
| H1.S1.M11 | (F1.L1.M09) Idempotencia real del reembolso | dos envíos con la misma clave → un reembolso, mismo id | prueba de integración (psql + Java) | PR #447 (solicitud) + PR #456 (aprobación y alta de proveedor) (`evidencia/M09-*`, `evidencia/M09b-*`) | HECHO |
| H1.S1.M12 | (F1.L1.M12) Moneda en reembolso y tablas de importe | reembolso de pago USD queda en USD | psql + prueba | PR #449 (reembolso, disputa) + PR #454 (conciliacion, excepcion, extracto) (`evidencia/M12-*`, `evidencia/M12b-*`); columnas nullable (fase expandir, regla 97.3.5) | HECHO |
| H1.S1.M13 | (F1.L1.M08) Hechos de dinero de `aportes` inmutables | `UPDATE aportes.pago` como `svc_aportes` → permission denied | psql con `SET ROLE` | PR #455: pago y reembolso sellados con historial de estados (R-BIL-30); falta webhook_pasarela (exige particionarla por su retención de 24 meses) · triage 2026-12-08 (impl4): no abordada; particionar webhook_pasarela por su retención de 24 meses es un cambio de esquema con datos vivos que va por generar_ddl.py con expandir y contraer y respaldo | A MEDIAS |
| H1.S1.M14 | (F1.L1.M04) `nucleo-financiero` arranca sin dobles de desarrollo (adaptador fail-closed) | `ArranqueProduccionTest` sin `@MockitoBean` del puerto | `./gradlew :servicios:nucleo-financiero:test --tests '*ArranqueProduccion*'` | PR #451 (`evidencia/M04-*`) | HECHO |
| H1.S1.M15 | (F1.S4.M2) Destino de transferencia por identificador único | alias duplicado no desvía la transferencia | prueba dirigida | para L1 — vive en `grupos` (F1.L3.M03, lote L3); decidido por el alcance de la tanda ("si vive en tus servicios") | DESCARTADO |

## H2 — F2 del lote L1
**CA:** ningún camino de respaldo empresarial ni canal manual en `aportes`/`nucleo-financiero`.
**DoD:** grep de control vacío + suites en verde.
**Estado:** TODO

### H2.S1 — Microtareas

| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H2.S1.M1 | (F2.L1.M01) Retirar el consumidor de asientos de cobertura empresarial/respaldo | no hay consumidor de esos tópicos | grep en `servicios/nucleo-financiero/src/main` vacío + suite | PR #452: tópicos y CAJA_EMPRESA fuera. Cierre 2026-12-08: el único tópico escuchado es desembolso_acreditado; grep de literales vacío; nucleo-financiero test 145/0 + webTest 154/0 (evidencia/H2.S1.M1-sin-consumidor-cobertura.txt). RESERVA_RESPALDO/POZO_GRUPO/DESEMBOLSO son cuentas lógicas de caminos vigentes (F3), no consumidores | HECHO |
| H2.S1.M2 | (L1.P01) Pedido de L2 (coordinador, 2026-11-21): retirar `OfertasDelMercado`/`OfertasPorHttp`, el pago a tercero, `PactoConEntregasContratoTest` y el pacto `nucleo-financiero-entregas.json` | `pagarAlTercero` responde 410 `AP-CU13-10` sin efecto; nada en `nucleo-financiero` consulta la oferta de `entregas` | `./gradlew :servicios:nucleo-financiero:test :servicios:nucleo-financiero:webTest` + `grep -rn OfertasPorHttp servicios/nucleo-financiero` vacío | PR #461 (`evidencia/L2PEDIDO-retiro-ofertas.txt`) | HECHO |
| H2.S1.M3 | (F2.L1.M02) Retirar cuentas 9.x y tipos de cobertura empresarial del esquema/semillas | base nueva sin 9.x | psql de verificación | triage 2026-12-08 (impl4): no se hizo, y no por tiempo: las cuentas 9.x salen de infra/seeders/minimos/22-cuentas-de-sistema.json (sql/60_semillas/22-cuentas-de-sistema.sql:17-26), las leen CUENTA_LOGICA_* de scripts/generar_compose.py:185-188 y el propio seeder dice que su mapeo es una decisión de contabilidad abierta (A5, carril C); retirarlas sin la cuenta de reemplazo de F3 rompe el pozo y el desembolso. Es DECISION_REQUIRED de contabilidad: qué códigos definitivos reemplazan a 9.x | TODO |
| H2.S1.M4 | (F2.L1.M03) Catálogo de canales de cobro solo QR y billetera | `INSERT` con `FONDO_GARANTIA` falla | psql | decidido por Pablo el 2026-12-08 (D17, decisiones-pablo/DECISIONES.md): los 7 canales de cobro se mantienen; no se versiona EntradaCobro. Supera esta fila | DESCARTADO |
| H2.S1.M5 | (F2.L1.M04) Cuotas nacen solas al abrirse el periodo | evento duplicado → una cuota por cupo | prueba dirigida | cierre 2026-12-08: consumidor ConsumidorDePeriodoAbiertoKafka + CU21AbrirCuotaDelPeriodo; integración PG16 real CU21P16AperturaRepetidaTest 6 + CU21CuotaDelPeriodoTest 5 = 11/0 (aviso duplicado → no crea otra cuota) (evidencia/H2.S1.M5-cuotas-al-abrir-periodo.txt). Deuda anotada: el endpoint POST /aportes/periodos/{id}/obligaciones sigue en aportes.yaml:577 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cambios de contrato rompen clientes Dart/TS (`apps/`, fuera de alcance) | CI de clientes rojo | regenerar clientes solo si el CI lo exige; declarar en el PR |
| Archivos compartidos (`sql/` generado, compose, `plataforma`) | fuera de alcance | parte del servicio + A MEDIAS con el cambio exacto |
| Sin Docker | Testcontainers no corre | `NO COMPROBADO — requiere Docker` con el comando |
