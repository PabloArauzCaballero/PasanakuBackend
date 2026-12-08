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
| H1.S1.M3 | (F1.L1.M11) Cobro sin canal/monto/referencia/recargo/proveedor del cuerpo | cuerpo con `monto` → 400 por campo no declarado | prueba web por campo prohibido | la app migró a `pagarCuotaConSaldo` en #460; falta contraer el contrato y borrar `cobrarAporte`. Evidencia `evidencia/M11 | A MEDIAS |
| H1.S1.M4 | (F1.L1.M01) Esquema `Importe` en los contratos de entrada | `monto` negativo → 400 en reembolso | prueba web `PagosController` | `aportes`, `nucleo-financiero` y las tres llamadas de la app integradas en #458/#480; promovido a `test` por #498 | HECHO |
| H1.S1.M5 | (F1.L1.M07) BOLA en `aportes` | recurso ajeno → 404; morosos/primera-cuota/recaudo solo con identidad de servicio | matriz negativa web | estado/reembolso (#458) e identidad de servicio (#483) integrados en `dev` y promovidos por #498; queda retirar `ENTREGA_EJECUTAR` del recaudo después de validar consumidores en TEST (`evidencia/M07b-*`) | A MEDIAS |
| H1.S1.M6 | (F1.L1.M06) La firma del webhook cubre el timestamp | reenvío con timestamp nuevo → 401 | prueba unitaria tres niveles + web CU100 | PR #430 (`evidencia/M06-*`) | HECHO |
| H1.S1.M7 | (F1.L1.M05) Secreto del webhook obligatorio, sin literal en `src/main` | arranque sin variable falla | prueba de arranque + grep | PR #450 (`evidencia/M05-*`); ArranqueTest con Docker NO COMPROBADO | HECHO |
| H1.S1.M8 | (F1.L1.M13) Sello del cierre diario con saldos, moneda y sello anterior | alterar saldo cambia el sello | prueba unitaria | PR #436 (`evidencia/M13-*`) | HECHO |
| H1.S1.M9 | (F1.L1.M10) Bloqueo judicial con permisos propios y segregación | sin permiso → 403; mismo registrador no levanta | pruebas web | #458 (registrado_por, cuatro ojos, liberacion) + PR de permisos y ruta HTTP (`evidencia/M10-*`, `evidencia/M10b-*`) | HECHO |
| H1.S1.M10 | (F1.L1.M10c) `GET /billetera/bloqueos` para el backoffice (pedido del coordinador) | sin REGISTRAR ni LEVANTAR → 403; página por cursor estable; quien registró → `puedeLevantar=false` | `BloqueoListadoWebTest` + `CU17ListadoTest` | en #488; #493 añadió la bandeja de backoffice. Ambos están en `dev` y promovidos a `test` por #498 (`evidencia/BLOQUEOS-*`) | HECHO |
| H1.S1.M11 | (F1.L1.M09) Idempotencia real del reembolso | dos envíos con la misma clave → un reembolso, mismo id | prueba de integración (psql + Java) | PR #447 (solicitud) + PR #456 (aprobación y alta de proveedor) (`evidencia/M09-*`, `evidencia/M09b-*`) | HECHO |
| H1.S1.M12 | (F1.L1.M12) Moneda en reembolso y tablas de importe | reembolso de pago USD queda en USD | psql + prueba | PR #449 (reembolso, disputa) + PR #454 (conciliacion, excepcion, extracto) (`evidencia/M12-*`, `evidencia/M12b-*`); columnas nullable (fase expandir, regla 97.3.5) | HECHO |
| H1.S1.M13 | (F1.L1.M08) Hechos de dinero de `aportes` inmutables | `UPDATE aportes.pago` como `svc_aportes` → permission denied | psql con `SET ROLE` | PR #455: pago y reembolso sellados con historial de estados (R-BIL-30); falta webhook_pasarela (exige particionarla por su retención de 24 meses) | A MEDIAS |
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
| H2.S1.M3 | (F2.L1.M02) Retirar cuentas 9.x y tipos de cobertura empresarial del esquema/semillas | base nueva sin 9.x | psql de verificación | DECISION_REQUIRED (2026-12-08, impl-tanda2): las cuentas 9.1.02/9.1.03/9.1.04 y 9.2.xx son hoy el mapeo SINTÉTICO de RESERVA_RESPALDO, POZO_GRUPO y DESEMBOLSO que usan caminos vigentes (`scripts/generar_compose.py:185-192`, `CuentasLogicas.java`, `BaseDeEventosDeAsientos`); borrarlas rompe el pozo y el desembolso. Pregunta para Pablo/contabilidad: ¿con qué cuentas reales del plan (fuente con procedencia, regla 97.5.4) se reemplazan las 9.x, o solo se retira `CAJA_EMPRESA` (9.1.01/9.2.01) y las demás quedan hasta ese plan? Sin esa respuesta no se inventa el mapeo | BLOQUEADO |
| H2.S1.M4 | (F2.L1.M03) Catálogo de canales de cobro solo QR y billetera | `INSERT` con `FONDO_GARANTIA` falla | psql | `CanalPago` del modelo (`docs/entidades/03_aportes_pagos_qr.puml`) queda en QR_INTEROPERABLE y BILLETERA_MOVIL; DDL regenerado (solo `ck_pago_canal` y `ck_intento_pago_canal`); PG16 con `aplicar.sql` + semillas dev: INSERT con FONDO_GARANTIA, EFECTIVO_AL_ORGANIZADOR y TARJETA → `violates check constraint "ck_pago_canal"` (`evidencia/H2.S1.M4-canales-solo-qr-y-billetera.txt`). Deuda: el enum de `canal` en `aportes.yaml:1013` (operación `cobrarAporte`, a borrar en H1.S1.M3) sigue ancho | HECHO |
| H2.S1.M5 | (F2.L1.M04) Cuotas nacen solas al abrirse el periodo | evento duplicado → una cuota por cupo | prueba dirigida | cierre 2026-12-08: consumidor ConsumidorDePeriodoAbiertoKafka + CU21AbrirCuotaDelPeriodo; integración PG16 real CU21P16AperturaRepetidaTest 6 + CU21CuotaDelPeriodoTest 5 = 11/0 (aviso duplicado → no crea otra cuota) (evidencia/H2.S1.M5-cuotas-al-abrir-periodo.txt). Deuda anotada: el endpoint POST /aportes/periodos/{id}/obligaciones sigue en aportes.yaml:577 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Cambios de contrato rompen clientes Dart/TS (`apps/`, fuera de alcance) | CI de clientes rojo | regenerar clientes solo si el CI lo exige; declarar en el PR |
| Archivos compartidos (`sql/` generado, compose, `plataforma`) | fuera de alcance | parte del servicio + A MEDIAS con el cambio exacto |
| Sin Docker | Testcontainers no corre | `NO COMPROBADO — requiere Docker` con el comando |
