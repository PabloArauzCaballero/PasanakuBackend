# Plan — Tanda 2, lote L3L5 (grupos, organizador y servicios de apoyo)

- Actualizado: 2026-11-23 · Repo: `PabloArauzCaballero/PasanakuBackend` · `dev`: `3debc917`; promovido a `test` por #498 (`5dca19d6`).
- Predecesor: plan de correcciones `docs/trabajo/2026-11-21-plan-correcciones/` (PLAN.md, anexos L3 y L5)
- Resultado observable: (1) la suite unitaria de `grupos` deja de fallar de forma intermitente por el arranque
  de Mockito; (2) en los servicios del lote, nadie actúa sobre un recurso que no es suyo ni con identidad
  tomada del cuerpo; (3) desaparecen el organizador profesional y las aprobaciones eliminables.
- Kill-test: reproducir el timeout de `AdmisionDelGrupoSustitucionTest` con la CPU repartida; pedir con el token
  del creador el retiro de otro integrante y que se cree la fila.


> Normalizado al formato de la regla 20 el 2026-12-02 (EJEC-16, ver
> [../2026-12-02-ejec16-planes-malformados/REPORTE.md](../2026-12-02-ejec16-planes-malformados/REPORTE.md)).
> Solo cambió la forma: IDs renumerados a `H<n>.S<n>.M<n>` (el ID original queda entre paréntesis
> al inicio de la microtarea), encabezados de subtarea agregados y la celda de estado partida en
> «Nota de normalización» + estado. Las tablas de H1.S2 y H2 no tenían CA ni DoD: se agregaron esas columnas con «— (no declarado en el plan original)», sin inventar contenido. Ningún estado cambió: los 11 HECHO coinciden con «Completado» del REPORTE.md (AVANCE 11 / 29).

## Alcance
- IN: `servicios/{grupos,organizador,auditoria,notificaciones,publicidad,tarifas,transparencia,inversiones,erp}/**`,
  sus `docs/entidades/*.puml`, `contratos/**` y `pactos/**`; filas de esos servicios en `docs/Restricciones.md`;
  `scripts/verificar_seguridad.py`; esta carpeta.
- OUT: `plataforma/**`, `buildSrc/**`, `build.gradle*` raíz, `.github/**`, `apps/**`, `sql/` a mano, servicios
  de otros lotes. Lo que lo necesite queda `A MEDIAS` con el cambio exacto descrito.
- Ambigüedades: las del anexo L3 ya decididas en DECISIONES tanda 7/9 mandan sobre el supuesto del anexo.

## H1 — Estabilidad de la suite y seguridad (F1) del lote

### H1.S0 — Test intermitente `grupos · AdmisionDelGrupoSustitucionTest`
**CA:** Dado el runner con la CPU repartida, cuando corre el corredor unitario de `grupos`, entonces
`armar()` no excede los 5 s por el arranque de Mockito, sin subir ningún límite.
**DoD:** reproducción del fallo antes y corrida en verde después, bajo la misma carga, con salida pegada.

| ID | Microtarea | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S0.M1 | (T2.M0) Mockito como `-javaagent` y su arranque único pagado al abrir la sesión de JUnit (`LauncherSessionListener`) en `grupos` | Con 1 núcleo + 3 procesos ocupados, la clase pasa 3/3 (antes: `armar() timed out after 5 seconds`) | `taskset -c 0 ./gradlew --no-daemon :servicios:grupos:test --tests '*AdmisionDelGrupoSustitucionTest' --rerun` ×3 + `:servicios:grupos:test webTest` | — | HECHO |
| H1.S0.M2 | (T2.M0b) Mismo arreglo para el resto de servicios (en `buildSrc` + `comun-pruebas`) | Ninguna JVM de prueba se auto-adjunta | grep `self-attaching` vacío en `build/test-results` | (coordinación, #444 en `dev`; incluye #423) | HECHO |
| H1.S0.M3 | (T2.M1) Causa raíz del intermitente `inversiones · AliadoSimuladoFlujosContratoTest` (pedido de la coordinación) | Bajo carga, 0 fallos (antes 29/60) sin reintentos ni timeouts | Diagnóstico A/B bajo carga + `contractTest` ×3 con carga | (#453 en `dev`) | HECHO |

### H1.S1 — F1 del anexo L3 (servicio `grupos`)
| ID | Microtarea | CA | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H1.S1.M1 | (F1.L3.M04) Retiro de un grupo solo para quien llama (SEG-001) | El creador pidiendo el retiro de otro → 403/404, sin fila | `./gradlew :servicios:grupos:webTest --tests '*GruposRetiroWebTest'` (matriz negativa) | app HECHO; cierre 2026-12-08: GruposRetiroWebTest 6/0 (creador pidiendo el retiro de otro → 403 sin fila; otro usuario 403; rol 403; sin token 401) (evidencia/cierre-20261208-turnos-y-retiro.txt). Residual no cubierto: RLS en la base sobre la solicitud de retiro (bloque genérico compartido) | HECHO |
| H1.S1.M2 | (F1.L3.M06) Estados vivos del grupo únicos (DEFECTO-002) | Participante de grupo `EN_CURSO` cuenta ≥ 1 | `EstadosContraElModeloTest` + consulta vieja/nueva por `psql` | — | HECHO |
| H1.S1.M3 | (F1.L3.M07) Resolver acuerdo con precondición en el `UPDATE` (DEFECTO-003) | Dos votos decisivos → un solo `acuerdo_resuelto` | Carrera con dos conexiones `psql` + `ResolucionDeAcuerdoTest` | — | HECHO |
| H1.S1.M4 | (F1.L3.M05) Traspaso de cupo con KYC real (SEG-004) | KYC no aprobado → 422; identidad caída → 503 | `TraspasoKycDelEntranteWebTest` (tres niveles + reintento) | (caída → 422 fail-closed, no 503) · triage 2026-12-08 (impl4): sin cambio. El adaptador degrada a NINGUNO con identidad caída a propósito (HechosCaidaTest) y el traspaso falla cerrado con 422; el CA de la fila pide 503. Cambiarlo toca el puerto compartido con alta de grupo y postulación: decisión de producto sobre qué ve la persona (¿422 de KYC o 503?), a confirmar con Pablo · cierre 2026-12-09 (D26, Pablo: 503 reintentable, sigue fallando cerrado): el puerto suma `nivelDeKycSiResponde` (vacío solo si identidad no contesta: red, circuito abierto, 5xx, cuerpo ilegible; 404 = NINGUNO) y `nivelDeKyc` queda intacto para alta de grupo y postulación (HechosCaidaTest 7/0, HechosPorHttpTest 10/0). `traspasarCupo` responde 503 AP-CU64-07 con `Retry-After` y no ejecuta el traspaso; KYC no aprobado sigue siendo 422 AP-CU64-03. TraspasoKycDelEntranteWebTest 6/0 (correcto, límite, inválido + reintento tras la caída) y CU64IdentidadNoDisponibleWebTest 1/0; grupos test 150/0 y webTest 194/0 (docs/trabajo/2026-12-09-dec2-contratos/evidencia/H1.S1.M3-M4.txt y H1-regresion-grupos.txt). Contrato grupos 2.3.0 y CU-64 actualizados | HECHO |
| H1.S1.M5 | (F1.L3.M03) Destino de transferencia por identificador único (DINERO-002) | Homónimos → 422 | Toca `nucleo-financiero` e `identidad`: solo la parte de `grupos` | triage 2026-12-08 (impl4): no abordada; la fila misma declara que toca nucleo-financiero e identidad, fuera de grupos | TODO |
| H1.S1.M6 | (F1.L3.M08) Importes con moneda y `CHECK >= 0` en `grupos` (DINERO-003) | `INSERT` negativo falla en la base | `generar_ddl.py` + psql | 2026-12-08 (impl4): el CHECK de importe no negativo ya está en el esquema aplicado para las 8 columnas de importe de grupos (grupo.monto_aporte, periodo.monto_objetivo/monto_recaudado, turno.monto_estimado_cobro, propuesta_grupo.monto_aporte, postulacion_emparejamiento.monto_deseado/rango_monto_min/rango_monto_max): -1.00 rechazado en las 8 (docs/trabajo/2026-12-08-impl4-tanda2/evidencia/H2.M3-grupos-check.out; sin cambio de esquema, nada que regenerar). La parte del anexo de moneda por importe, retiro de periodo.monto_recaudado y contrato con monto y moneda pasa a la fila nueva H1.S1.M8 | HECHO |
| H1.S1.M7 | (F1.L3.M09) Secreto de invitación fuera del path | — | Toca `apps/movil`: fuera de alcance | triage 2026-12-08 (impl4): fuera de alcance por la propia fila (apps/movil) | TODO |
| H1.S1.M8 | (F1.L3.M08, parte restante; agregada 2026-12-08) `moneda CHAR(3)` junto a cada importe de `grupos` (hoy solo `grupo.moneda`), retiro de `periodo.monto_recaudado` (segunda fuente, regla 91.1.5) y contrato `grupos.yaml` con `{monto, moneda}` versionado | un INSERT de importe sin moneda se rechaza en la base; ningún endpoint de `grupos` expone un recaudado que no venga del mayor | `generar_ddl.py` + deriva + psql + contratos regenerados | cambio de contrato con convivencia (regla 98.1.3) y datos vivos en TEST: no se hizo en esta sesión; ver triage en el reporte de impl4 | TODO |

### H1.S2 — F1 del anexo L5 en los servicios del lote y F1.S2.M3 (BOLA)
| ID | Microtarea | Servicio | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|---|
| H1.S2.M1 | (F1.S2.M3) Autorización por propiedad del recurso en cada endpoint del lote + matriz en `verificar_seguridad.py` | todos | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; es una matriz de autorización por propiedad sobre todos los endpoints del lote y su verificación en verificar_seguridad.py (hoy verificar_seguridad.py: 0 bloquean, 14 avisos) | TODO |
| H1.S2.M2 | (F1.L5.M26) Avisos internos filtrados por destinatario | notificaciones | — (no declarado en el plan original) | — (no declarado en el plan original) | (app); RLS: A MEDIAS | HECHO |
| H1.S2.M3 | (F1.L5.M27) Retirar la consulta de supresión con el contacto en la URL | notificaciones | — (no declarado en el plan original) | — (no declarado en el plan original) | — | HECHO |
| H1.S2.M4 | (F1.L5.M23) Webhook de mensajería derivado de la carga firmada, con ventana | notificaciones | — (no declarado en el plan original) | — (no declarado en el plan original) | (contra doble del proveedor) | HECHO |
| H1.S2.M5 | (F1.L5.M21) Certificado de reputación con datos del servidor | transparencia | — (no declarado en el plan original) | — (no declarado en el plan original) | (contra doble de identidad) | HECHO |
| H1.S2.M6 | (F1.L5.M22) Sello de la cadena con permiso propio | transparencia | — (no declarado en el plan original) | — (no declarado en el plan original) | 2026-12-08 (impl4): qué anda: sellarBloque exige el permiso propio CADENA_SELLAR (nuevo en infra/seeders, concedido a ADMIN_PLATAFORMA y SYSTEMS_ADMIN por supuesto a confirmar); con solo AUDITORIA_LEER responde 403 sin tocar CU-72; semilla aplicada dos veces sin duplicar (permiso 1, rol_permiso 180 y 180) y suites de transparencia en verde (2026-12-08-impl4-tanda2/evidencia/H2.M6-*.txt); qué no anda: el bloque aún se sella con hechos que manda quien llama y lo dispara una persona; qué falta: calcular los hechos desde el mayor (API de saldos de nucleo-financiero, F4.L5.M52, que no existe), disparo por trabajo programado, prueba de contrato y prueba con nucleo-financiero caído (no sella); dónde quedó: transparencia + semilla de permisos, compila | A MEDIAS |
| H1.S2.M7 | (F1.L5.M20) Sorteo con entropías reveladas | grupos/transparencia | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; hoy la entropía del sorteo es solo la del snapshot (DesempateSorteado, «hoy, solo la del snapshot») y no existe el flujo donde los participantes aportan y revelan la suya: no es solo cambiar el algoritmo de SorteoVerificable, es un protocolo compromiso-revelación nuevo, con su versión en sorteo_turnos.algoritmo | TODO |
| H1.S2.M8 | (F1.L5.M28) Tarifario: actor de la sesión y tipo de cambio derivado | tarifas | — (no declarado en el plan original) | — (no declarado en el plan original) | actor HECHO; DECISION_REQUIRED para el tipo de cambio: ¿qué fuente oficial con procedencia (p. ej. BCB) y quién del negocio/cumplimiento confirma el valor? (regla 97.5.4: prohibido inferir parámetros financieros; hoy el tipo no tiene fuente) · actualización 2026-12-08 (D14 decidida: tipo de cambio oficial del BCB con fecha y fuente): qué anda: puerto FuenteDeTipoDeCambio, validación (fuente, fecha, antigüedad, par, tasa positiva) y línea TIPO_DE_CAMBIO en CU-30, doble en tres niveles 11/0 (#790, impl3-decisiones-producto/evidencia/H4-conversion-test.txt); qué no anda: catalogo.tipo_cambio no tiene cotizaciones BCB con procedencia (solo una fila MANUAL sintética) y CU30TipoDeCambioTest con base real no existe; qué falta: que Negocio/Cumplimiento cargue la cotización BCB con fuente y fecha (97.5.4: no se inventa) y escribir el test de integración; dónde quedó: en dev por #790 · cierre 2026-12-09 (D29, Pablo: descarga diaria automática del BCB con URL, fecha y hora; vencida → conversión rechazada): formato real verificado contra https://www.bcb.gob.bo/ (evidencia/H3.S1.M1.txt y evidencia/bcb/). Tarea `CotizacionOficialDiaria` (08:00 y 12:00 La Paz, ShedLock, métricas y `ALERTA D29` en el log) → `CargarTipoDeCambioOficial` → `catalogo.tipo_cambio` (nueva columna `fuente_url`, CK R-TAR-21, INSERT/UPDATE de `svc_tarifas` por ADR-029; si falla no inventa y alerta; segunda corrida no duplica). Doble con HTML grabado en tres niveles (Lector 27/0, descarga HTTP 5/0, orquestación 7/0) y CU30TipoDeCambioTest 3/0 + TipoDeCambioRepositorioTest 6/0 con base real (tarifas test 73/0, webTest 66/0, integrationTest 167/0): evidencia/H3.S1.M2-M3.txt | HECHO |
| H1.S2.M9 | (F1.L5.M13/M14/M15) Comisión: devolución con cuatro ojos del token, sin descuentos, sin marcado manual | (relocalizar) | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; devolución de comisión con idempotencia, candado, cuatro ojos del token, moneda y contra-asiento es un cambio de dinero (regla 91.6) con evidencia propia | TODO |
| H1.S2.M10 | (F1.L5.M29) Publicidad: propiedad de la cuenta, impresión única y tope | publicidad | — (no declarado en el plan original) | — (no declarado en el plan original) | 2026-12-08 (impl4): qué anda: el tope de la campaña se aplica en la escritura (UPDATE con consumido + monto <= presupuesto_total) y un cargo que lo supera responde AP-CU113-03 (422, no 500) sin registrar el clic, CU113Test 9/0 con Postgres real (2026-12-08-impl4-tanda2/evidencia/H2.M7-publicidad-tope.txt); AnuncianteRepositorio.sumarConsumo quedó con la misma precondición pero nadie la llama (el tope mensual de la cuenta no está cableado); qué no anda: propiedad de la cuenta en cada operación (anunciante B sobre la campaña de A → 403), UNIQUE por impresión y clic, prueba de concurrencia sobre el tope; qué falta: esas tres piezas, cada una con su matriz negativa; dónde quedó: servicios/publicidad, compila, test+webTest+testBarrido en verde | · actualizacion 2026-12-09 (dec3): QUE ANDA (nuevo): prueba de concurrencia sobre el tope, 2 clics de 3,00 contra 5,00 a la vez → uno cobrado, otro rechazado, consumido <= total (`CU113Test` 10/0, evidencia/H1.S2.M10-tope-bajo-carrera.txt). QUE NO ANDA / DECISION_REQUIRED de negocio: (a) propiedad de la cuenta (anunciante B sobre la campana de A → 403): el modelo no tiene vinculo usuario↔anunciante (las operaciones de campana son de backoffice con `PUBLICIDAD_CAMPANA_GESTIONAR`), no hay a quien comparar; definir quien actua por un anunciante lo decide Pablo; (b) UNIQUE por clic/impresion: un indice unico sobre `clic_anuncio(impresion_id)` es un cambio de esquema con datos vivos en TEST (puede haber duplicados) y fija una regla de negocio (un clic facturable por impresion) que nadie decidio. Dondequedo: servicios/publicidad, compila, tests en verde | A MEDIAS |
| H1.S2.M11 | (F1.L5.M09) `Idempotency-Key` en mutaciones de los servicios de apoyo | lote | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; Idempotency-Key en las mutaciones de los servicios de apoyo es un lote por servicio | TODO |

## H2 — Retiro (F2) en los servicios del lote

### H2.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H2.S1.M1 | (F2.M6) Eliminar el organizador profesional (F2.L3.M11–M14) | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; retiro del organizador profesional, cruza grupos, organizador, identidad y apps | TODO |
| H2.S1.M2 | (F2.M8) Eliminar las aprobaciones eliminables en el lote (F2.L3.M10, M15) | — (no declarado en el plan original) | — (no declarado en el plan original) | triage 2026-12-08 (impl4): no abordada; retiro de aprobaciones eliminables del lote | TODO |

Cada fila se detalla con CA y DoD propios al abrirla (regla 50), antes de escribir código.

## H3 — Registro central de parámetros financieros en `tarifas` (F3.S8.M2/M6; #448 ya integrado)
**CA:** Dado un parámetro financiero sin versión aprobada, cuando una operación lo necesita, entonces falla con un error
que nombra lo que falta; una versión la propone una persona y la aprueba otra (los dos del token), y un grupo en curso
nunca ve una versión posterior a su inicio.
**DoD:** los de cada microtarea; propuesta en [PROPUESTA-F3.S8-parametros.md](./PROPUESTA-F3.S8-parametros.md)
(rama `correcciones/tanda2-l3l5-f3-parametros`).
**Estado:** EN CURSO — modelo (#486), API (#492) y contrato de L2 (#485) integrados en `dev` y promovidos por #498; M6 sigue sin PR; sigue M4.

### H3.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H3.S1.M1 | (F3.S8.M2a) Modelo en `11_tarifas_comisiones.puml` + filas de `tarifas` en `Restricciones.md`, alineado al contrato de L2 | Cada `CHECK` (cuatro ojos, `>= 0`, unicidad) rechaza su violación en la base | `generar_ddl.py` + aplicar + deriva + `psql` (PR chico) | (#486) | HECHO |
| H3.S1.M2 | (F3.S8.M2b) Proponer, aprobar (cuatro ojos del token) y consultar vigentes; falla explícita si falta | Aprobar uno mismo → rechazo; sin versión → 422 con el código | unitarias + web con matriz negativa | (#492; el 422 por grupo sin versión pasa a M6, que trae la consulta por grupo) | HECHO |
| H3.S1.M3 | (F3.S8.M6) Congelamiento al iniciar el grupo y consulta por grupo | El mismo `grupo_iniciado` dos veces congela una vez; una versión nueva no cambia el grupo | prueba de duplicado + `psql` | (psql y unitarias PASS; `CU132CongelamientoTest` espera CI) · actualización 2026-12-08 (impl4): CU132Test 10/0 con Postgres real (congelamientoUnico: una segunda versión del mismo parámetro y nivel se rechaza y el grupo conserva la que congeló; evidencia/H3.S1.M3-cu132-congelamiento.txt en impl4). La prueba CU132CongelamientoTest que citaba la fila no existe y en servicios/tarifas/src/main no hay consumidor de grupo_iniciado ni consulta por grupo: falta el consumidor idempotente, la consulta por grupo y su prueba de duplicado | · actualizacion 2026-12-09 (dec3): consumidor idempotente de `grupos.grupo_iniciado` (`ConsumidorDeGrupoIniciadoKafka` + `CongelarParametrosDelGrupo`, marca `evento_consumido` y filas en la misma transaccion, solo si el grupo no tenia nada congelado) y consulta por grupo (`deGrupo`, caso de uso); `CU132CongelamientoTest` 5/0 y `CU132Test` 10/0 con Postgres real, consumidor 3/0 (correcto, limite, invalido), `evidencia` en `docs/trabajo/2026-12-09-dec3-tanda2/evidencia/H3.S1.M3-congelamiento-grupo-iniciado.txt`. No cubierto: broker Kafka real (lo ejercita el recorrido de integracion) y exposicion HTTP de la consulta (hoy es caso de uso; el endpoint seria un contrato nuevo). Supuesto: se congela la version APROBADA con `vigente_desde` <= inicio, por parametro y nivel | HECHO |
| H3.S1.M4 | (F3.S8.M4) Pantalla del backoffice para consultar, proponer y aprobar por CU-132 con `TARIFARIO_ADMINISTRAR`; el servidor mantiene la separación de dos personas | Cuatro estados, validación y error del servidor asociados a campos, versiones vigentes/propuestas y el historial completo (GET `/tarifas/parametros/{codigo}/versiones`, devuelve todas las versiones sin identidades) | prueba visual 3 viewports × 2 temas + E2E; el historial usa el contrato de `VersionDeParametro` | triage 2026-12-08 (impl4): no abordada; pantalla del backoffice con prueba visual en tres viewports y dos temas (regla 95.7), que exige navegador y servidor de desarrollo | TODO |

## H4 — `grupos.turnos_asignados` para la entrega automática (F3.L2.M01, pedido de L2 y del coordinador)
**CA:** Dado un sorteo revelado, cuando se crean los turnos, entonces sale por outbox un evento con turno, periodo,
cupo, titular y versión; y cuando cambia el titular de un cupo, se republica el turno con versión mayor.
**DoD:** prueba de productor contra el pacto de #490 + integración del outbox.
**Estado:** EN CURSO

### H4.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD | Nota de normalización | Estado |
|---|---|---|---|---|---|
| H4.S1.M1 | (F3.L2.M01a) Publicar al revelar, versión 1 | Revelar → 1 evento con 6 turnos que coinciden con `turno` y `cupo`; semilla inválida → 0 | `TurnoAsignadoTest` + `TurnosAsignadosRepositorioTest` (CI) | cierre 2026-12-08: TurnoAsignadoTest 5/0 + TurnosAsignadosRepositorioTest 3/0 (PG16 real: correcto, límite, inválido) (evidencia/cierre-20261208-turnos-y-retiro.txt); el publicador vive en CU137AsignarOrdenPorCalificacion/PublicacionDeTurnos por outbox | HECHO |
| H4.S1.M2 | (F3.L2.M01b) Republicar con versión mayor al cambiar el titular (traspaso, subasta, reemplazo) | Traspaso → evento del turno con versión 2 | integración por camino | cierre 2026-12-08: el titular nuevo republica con versión mayor (CU64TraspasarCupo, outbox). CU64HeredaElTurnoTest 5 + CU64TraspasoConcurrenteTest 9 + CUCesionRepublicaElTurnoTest 4 (versiones 2 y 3 sin hueco; mismo evento no republica) = 24/0 con CU137 (evidencia/cierre-20261208-turnos-y-retiro.txt) | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Pruebas con Testcontainers no corren sin Docker | `CU*Test`, `*RepositorioTest` quedan `NO COMPROBADO` | Invariantes por `psql` contra la base local en 5433; comando listo para la máquina de Pablo |
| 429 de Maven Central | Builds fallan al resolver | Reintento; la caché avanza en cada intento |
