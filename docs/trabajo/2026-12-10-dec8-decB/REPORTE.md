> **AVANCE: 4 / 5 — 80,0 %.** (H1.S1.M5, H1.S2.M12, H4.S3.M3 y H3.S1.M1 HECHO; H5.S1.M3 A MEDIAS: solo falta lo que hace el orquestador sobre TEST. Las 5 filas son las de la lista de esta sesión, cada una en su PLAN.md; este trabajo no tiene PLAN propio.)

# Reporte — dec8 decB: organizador 410, anunciante con dueño, saldo máximo de billetera, `CONTRAER_H5S1M3`

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (apunta a las 5 filas ajenas; sin microtareas propias) · Rama: `claude/dec8-decB-20261210` (desde `origin/pablo/tren3-20261210`; `origin/dev` y `tren3` ya incluidos: «Already up to date»)
- Peldaño de evidencia alcanzado, por área: **TESTED** en las cuatro filas HECHO (pruebas de integración contra PostgreSQL 16 real con Testcontainers + `webTest` + `test`); **no VERIFIED**: nada se ejercitó en un despliegue corriendo ni con el gateway real, ni se rompió un servicio dependiente a propósito (regla 98.8). H5.S1.M3: **WRITTEN + aplicado en una base LOCAL desechable** (no es TEST).
- Cadena de decisiones de Pablo del 2026-12-10 aplicada tal cual: A (organizador 410, CU-93 se conserva, `publicidad` sin consumo), B (anunciante con dueño), C (saldo máximo: rechazo antes de cobrar), D (solo el código del `CONTRAER_*`), E (confirmaciones D6 y F2.L4.M01).

## Completado
| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M5 (plan `2026-12-09-dec4-correcciones`) | Las 17 operaciones de CU-90/91/92 responden **410** con `AP-CU90-08` / `AP-CU91-07` / `AP-CU92-06` (contrato `organizador` 2.1.0), sin llamar a ningún caso de uso, con el permiso que tenían (401 sin sesión, 403 sin permiso). CU-93 sigue andando. `publicidad` 1.6.0 ya no consume `consultarEstadoDeOrganizador`: se borraron `Organizadores`, `OrganizadoresPorHttp`, su doble y su prueba; `URL_ORGANIZADOR` salió del compose de `publicidad`. | `./gradlew :servicios:organizador:test :webTest :integrationTest :servicios:publicidad:test :webTest :integrationTest` | PASS: organizador 15/0 · 63/0 · 53/0; publicidad 103/0 · 141/0 · 228/0 → `evidencia/h1s1m5-*.txt`, `evidencia/final-regresion.txt` |
| H1.S2.M12 (plan `2026-11-21-tanda2-l3l5`) | Cada `anunciante` se vincula a un usuario con rol ANUNCIANTE (`anunciante.usuario_dueno_id`, por el modelo y `generar_ddl.py`; columna opcional = expandir). Ese usuario opera SOLO lo suyo en crearCampana, subirPiezaCreativa, programarAnuncio, registrarClic, registrarConversion y consumoDelPeriodo; anunciante B sobre lo de A → **403**; `entregarAnuncio` (elige entre TODAS las campañas) queda solo para backoffice; los permisos de backoffice no cambian. R-PUB-05 se comprueba contra ese mismo dueño (trigger y caso de uso, ya sin tocar `organizador`). | `./gradlew :servicios:publicidad:integrationTest` (`AutorizacionNegativaTest`) y `:webTest` (`PropiedadDelAnuncianteWebTest`) | PASS: 228/0 y 141/0. 7 recursos × {dueño, B, sin dueño, inexistente, backoffice} y con el rol REAL `svc_publicidad` → `evidencia/h1s2m12-integrationTest-publicidad.txt` |
| H4.S3.M3 (plan `2026-10-24-recarga-simulada-hexagonal`) | Noveno escenario `EXCEDE_SALDO_MAXIMO` (decisión C): la recarga que dejaría el saldo por encima del máximo se rechaza **antes de cobrar** con 422 `AP-CU10-02`: sin orden, sin pedirle nada al banco, sin acreditación parcial. Cuenta disponible + retenido + órdenes pendientes vigentes. El máximo es el parámetro OBLIGATORIO `SALDO_MAXIMO_BILLETERA_BOB/_USD`, sin valor por defecto (sin él `nucleo-financiero` no arranca). Pruebas con máximo SINTÉTICO 600.00 BOB. | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU10Simulacion*'` | PASS (CU10* 115/0 → `evidencia/h4s3m3-escenarios.txt`) |
| H3.S1.M1 (plan `2026-12-09-dec4-recarga-tanda2`) | Fila de triage cerrada por la decisión C (ver arriba). | `plan_status.py` + lo anterior | PASS |

## A medias
### H5.S1.M3 — `CONTRAER_*` de las tablas del organizador profesional (plan `2026-12-10-dec6-corr-h12`)
- **Qué anda:** `CONTRAER_H5S1M3 = True` en `scripts/modelo.py` + `escribir_contract_h5s1m3()` en `scripts/generar_ddl.py` → `sql/15_infra/contract_h5s1m3_organizador_profesional.sql`, ya incluido en `aplicar.sql`. Probado en PostgreSQL 16 LOCAL desechable (puerto 5433, **no TEST**): base existente + `aplicar.sql` ×2 (la 1.ª borra y deja en el log las filas de cada tabla; la 2.ª no hace nada), base nueva ×2, **deriva modelo↔base en verde** (0 tablas ausentes, 0 columnas ausentes, 0 nulabilidades divergentes), semillas mínimas/dev idempotentes → `evidencia/h5s1m3-aplicacion-y-deriva.txt`.
- **Lista exacta de lo que se BORRA** (seis tablas, en este orden, `DROP TABLE` sin CASCADE): `organizador.decision_habilitacion`, `organizador.solicitud_organizador`, `organizador.diligencia_reforzada_comprobada`, `organizador.requisito_habilitacion`, `organizador.capacitacion_organizador`, `organizador.contrato_organizador`. Además: el trigger `grupos.tg_grupo_contrato_organizador` (R-ORG-02) y las funciones `grupos.fn_org_validar_contrato_grupo()` y `fn_org_contrato_inmutable()`. Reglas retiradas de `docs/Restricciones.md`: R-ORG-01, 02, 03 y 08.
- **Lo que se QUEDA a propósito** (algo que Pablo no retiró aún lo usa): `organizador` (FK de `sancion_organizador`, `grupos.grupo.organizador_id` y `consultarEstadoDeOrganizador`), `evaluacion_desempeno` y `metrica_organizador` (`sancion_organizador.evaluacion_id`), `sancion_organizador`, `apelacion_sancion_org` (CU-93, regla 91.4.3), `regla_automatizacion`, `tarea_automatizada`, `ejecucion_tarea` (CU-95/96). Retirarlas exige decidir qué pasa con `EntradaSancion.evaluacionId` y con `grupo.organizador_id`.
- **Qué no anda / qué falta exactamente:** (1) respaldo verificado (restauración de prueba), conteo previo y aplicación en TEST: **los hace el orquestador desde la Mac** (97.3.6; no se tocó TEST); (2) regenerar la bóveda (`docs/Modelos/Entidades/07 …`) de las 6 tablas y retirar CU-90/91/92 de los documentos va con `h12 H1.S1.M2`: `generar_boveda.py` arrastraba 190 archivos de ruido ajeno y no se corrió en este trabajo.
- **Dónde quedó:** rama `claude/dec8-decB-20261210`, compila y sus pruebas pasan. REVERSA: restaurar las seis tablas desde el `pg_dump` previo y poner `CONTRAER_H5S1M3 = False`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Valores de `SALDO_MAXIMO_BILLETERA_BOB` y `_USD` | PENDIENTE de **Pablo** (97.5.4) | Pablo da los dos importes y se cargan en Coolify **antes de desplegar `nucleo-financiero`**: sin ellos no arranca (a propósito). El compose de desarrollo lleva valores SINTÉTICOS declarados (1 000 000.00 BOB / 150 000.00 USD). |
| Aplicación de `CONTRAER_H5S1M3` en TEST | PENDIENTE del orquestador | respaldo + restauración de prueba + conteo + `psql -f aplicar.sql` |
| `consultarEstadoDeOrganizador` quedó sin consumidor | PENDIENTE de decisión | Retirarlo del contrato `organizador` (no estaba en la decisión A) |

## Evidencia
Índice de `evidencia/` (salidas literales, sin datos de personas):
- `h1s1m5-test-webtest.txt`, `h1s1m5-integrationTest-organizador.txt`, `h1s1m5-nada-consume.txt` — fila 1.
- `h1s2m12-integrationTest-publicidad.txt` — fila 2.
- `h4s3m3-escenarios.txt`, `h3s1m1-nucleo-completo.txt` — filas 3 y 4 (el segundo es la corrida completa de `nucleo-financiero` antes de partir los archivos del barrido).
- `h5s1m3-aplicacion-y-deriva.txt`, `h5s1m3-organizador.txt`, `h5s1m3-publicidad-grupos.txt` — fila 5.
- `gates-parciales.txt`, `gates-finales-parciales.txt`, `testBarrido.txt`, `final-regresion.txt` (organizador 15/63/53, publicidad 103/141/228, nucleo-financiero 151/156/694, todo en 0 fallos, `testBarrido` incluido) — gates y regresión.
```text
$ python3 scripts/verificar_criterios.py            → Sin divergencias entre la boveda y el codigo.
$ python3 scripts/verificar_matriz_negativa.py      → TOTAL con=287 huecos=13 (organizador 2 ≤ tope 2)
$ python3 scripts/verificar_boveda.py               → TODO OK (376 tablas · 223 restricciones)
$ python3 scripts/generar_gateway.py --verificar    → sin diff
$ ./gradlew testBarrido                             → BUILD SUCCESSFUL
```

## No cubierto
- No se ejercitó nada contra TEST, el gateway real ni un `docker compose` levantado: las pruebas son de integración con PostgreSQL de Testcontainers, no un despliegue.
- `nucleo-financiero`: el saldo máximo se evalúa **al solicitar**; si entre la solicitud y el pago llegan otros créditos a la billetera (transferencias recibidas), la acreditación puede pasar el máximo. No hay discrepancia ni rama de acreditación para ese caso (la decisión C es rechazar antes de cobrar).
- El límite de recarga **del periodo** (otro tope) sigue dejando la orden PENDIENTE sin discrepancia (U3, sin decidir).
- Prueba de caída del dependido y traza con `correlationId` (98.8.4/98.8.5): no aplican a este cambio (se retiró una dependencia), no se ejercitaron.
- `entregarAnuncio` solo-backoffice: nadie lo llama hoy desde las apps (se buscó en `apps`/`clientes`/`packages`); si algún servicio de entrega de anuncios lo necesita con identidad de servicio, hay que darle un permiso.
- Money 91.6: la operación nueva **rechaza** antes de crear orden, así que no genera asientos ni contra-asientos; idempotencia: un reintento de la MISMA solicitud ya aceptada devuelve la misma orden y no vuelve a evaluar el tope (probado); redondeo: no aplica (comparación exacta de decimales).

## Desvíos del plan
- El noveno escenario vive en `CU10SimulacionSaldoMaximoTest` (hermana) y no dentro de `CU10SimulacionEscenariosTest`, que ya estaba en 289 de 300 líneas del barrido (`testBarrido` exige < 300). El DoD pasa a `--tests '*CU10Simulacion*'`.
- Las rutas CU-113/CU-114 salieron de `PublicidadController` a `RutasDeLaEntregaYLaLiquidacion` (patrón de `RutasDeComprasAAliados`) por el mismo límite.
- La columna se llama `usuario_dueno_id` y no `usuario_id`: `fn_seg_aplicar_rls()` pone «denegar por omisión» a toda tabla que tenga `usuario_id`, lo que habría ocultado los anunciantes a backoffice y a `publicidad` (lo detectó `CU140PerfilDelSocioTest`).
- `COLUMNAS_AGREGADAS` (`generar_ddl.py`): sin registrar la columna, una base ya existente no la creaba y `aplicar.sql` fallaba en el `COMMENT ON COLUMN` (lo detectó la prueba de base existente).
- Se borró `CU110CaidaDeOrganizadorTest` (probaba el comportamiento que Pablo mandó retirar: «con `organizador` caído, `publicidad` falla cerrado»).
- El 410 reemplaza al 404 que dec5 había dejado para las 17 operaciones (decisión A).

## Riesgos residuales
- **Despliegue:** `nucleo-financiero` no arranca sin `SALDO_MAXIMO_BILLETERA_BOB/_USD` (a propósito). Cargarlas en Coolify (TEST y producción) antes de promover.
- **Existentes sin dueño:** los anunciantes que ya hay quedan sin `usuario_dueno_id` y solo los opera backoffice; no se hizo backfill desde `organizador` (esos usuarios no tienen el rol ANUNCIANTE y sería inferir).
- **Trigger R-PUB-05:** ahora compara contra `usuario_dueno_id`; en anunciantes sin dueño no hay a quién impedir moderar su propia pieza.
- **Flaky ajeno (TEST_BUG):** `CU17ListadoTest.dejaRastroPorTitularListado` afirma `doesNotContain("777")` sobre una fila con UUID aleatorios que a veces contienen «777» (falló 1 vez en la primera corrida completa de 694; 5/5 al repetirlo y 694/0 en la corrida final). No se tocó.
- **Pre-existente:** `62_volumen/sembrar_volumen.sql` falla en `ck_cuenta_benef_verificada_ref` con y sin estos cambios (reproducido contra el `sql/` de `pablo/tren3-20261210`).
- `docs/Modelos/**` quedó desactualizado respecto de las 6 tablas (ver «A medias»).

## Decisiones y ambigüedades
- **Confirmado por Pablo 2026-12-10** (E): retiros sin doble aprobación humana y con step-up en todos (D5, F2.L4.M01) y herencia de permisos de los 7 roles Atlas (D6): se reemplazó «supuesto a confirmar con Pablo» por «confirmado por Pablo 2026-12-10» en `sql/60_semillas/10-roles-y-permisos.sql` (y su fuente `infra/seeders/minimos/10-roles-y-permisos.json`), `apps/backoffice/src/app/nucleo/matriz-de-roles.spec.ts` y los PLAN/REPORTE de dec6.
- **Supuestos a confirmar con Pablo (los tomé yo):** (a) «saldo» = disponible + retenido + lo que prometen las órdenes pendientes vigentes; (b) el valor es por moneda y se exigen los dos (BOB y USD); (c) `usuarioId` del alta de anunciante es opcional (compatibilidad); sin él el anunciante no tiene dueño; (d) un recurso inexistente se contesta igual que uno ajeno (403, sin enumerar ids); (e) `entregarAnuncio` solo backoffice; (f) las 6 tablas a borrar son las que hoy no usa nada; `organizador`, `evaluacion_desempeno` y `metrica_organizador` se quedan por CU-93 y `grupos`.
- Seguridad (regla 90.6): amenaza = un anunciante opera o factura campañas de otro (BOLA/IDOR); control = `PropiedadDeAnunciante` + `@PermisoAlternativo` (`PublicidadController`, `RutasDeLaEntregaYLaLiquidacion`), con lectura de sistema para no depender de la RLS de `impresion_anuncio`/`clic_anuncio`; test = `AutorizacionNegativaTest` + `PropiedadDelAnuncianteWebTest`; resultado = PASS arriba; riesgo residual = existentes sin dueño y que la guarda lee y luego escribe en dos transacciones (el dueño de un anunciante no se reasigna en ninguna operación).
