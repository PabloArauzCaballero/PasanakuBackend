# Plan — EJEC-13 · `identidad` emite la evidencia step-up v2 (atada al acto)

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend (`servicios/identidad/**`, su OpenAPI, Postman generado) ·
  Rama: `claude/mvp-ejec13-stepup-v2` · Predecesor: EJEC-10 (`origin/claude/mvp-ejec10-entregas-stepup` @ ced6d9ea),
  contrato `docs/auditoria-produccion/contratos/step-up-jwt.md §v2` (en esa rama), B-56 del INVENTARIO.
- Resultado observable: un operador abre `POST /sesiones/desafios` con `audiencia`, `acto`, `recurso`, `monto` y
  `moneda`, verifica su factor y recibe una evidencia que **los verificadores de EJEC-10 aceptan** para ese acto,
  recurso y monto, y **rechazan** para otro usuario, otro recurso, otro monto, otra audiencia, vencida o reusada.
  Un pedido v1 (solo `proposito`) sigue emitiendo exactamente lo mismo que antes.
- Kill-test: emitir v2 para la entrega A por 1500.00 BOB y validarla con la copia del verificador de entregas
  contra la entrega B o contra 1500.01: si acepta, no está hecho.

## Alcance
- IN: `CU04StepUp` (abrir/verificar con atadura), `EmisorDeAcceso.emitirEvidencia` (claims v2),
  `SesionesController` (mapeo), `identidad.yaml` (campos opcionales nuevos, versión 1.0.0 → 1.1.0),
  `EvidenciaDeStepUpJwt` de identidad (rechazar evidencia atada a un acto ajeno: cierra el reuso cruzado del lado
  de identidad), tests unitarios + web + contrato contra copia de los verificadores de EJEC-10, Postman regenerado
  (artefacto generado del OpenAPI, exigido por CI).
- OUT: entregas, nucleo-financiero (sus verificadores se COPIAN como referencia en test, no se editan), sql/ (sin
  cambio de esquema), grupos, notificaciones, tarifas, garantía, cumplimiento, organizador, el doc del contrato
  en la rama de EJEC-10 (se documenta la implementación en `servicios/identidad/docs`/esta carpeta).
- Ambigüedades registradas:
  - A1. "Registro anti-replay": el contrato pone el consumo del `jti` en cada CONSUMIDOR (en su transacción).
    Supuesto: identidad garantiza `jti` nuevo por evidencia y desafío de un solo uso (ya existente, en memoria) y
    su propio consumidor (CU-08/CU-134) ya consume en `identidad.evidencia_step_up_consumida`. No se agrega tabla
    de evidencias emitidas (exigiría tocar `sql/`, fuera de alcance). Confirmar con la orquestadora.
  - A2. Monto: se exige cadena `^\d{1,12}\.\d{2}$` (DECIMAL(14,2), sin signo) y se firma tal cual. Neto cero se
    admite (EJEC-10 lo trata como borde válido de la entrega). Confirmar con dueño de entregas.
  - A3. Acto ↔ audiencia: AUTORIZAR_ENTREGA/EMITIR_DESEMBOLSO solo con `aportaya-entregas`;
    APROBAR_RETIRO/RECHAZAR_RETIRO solo con `aportaya-nucleo-financiero` (tabla del §v2). v2 exige `proposito=ADMIN`.
  - A4. Vigencia: se mantiene `aportaya.mfa.vigencia-evidencia` (≤ PT5M); se agrega guarda de arranque que no
    acepta un valor > PT5M ni ≤ 0 (contrato: `exp − iat ≤ PT5M`).

## H1 — identidad emite step-up v2 compatible con v1
**CA:** Dado un operador con factor enrolado, cuando abre un desafío v2 y lo verifica, entonces recibe una
evidencia con `aud` del servicio pedido, `proposito=ADMIN`, `acto`, `recurso`, `monto`, `moneda`, `jti` nuevo y
`exp−iat ≤ 5 min`, que el verificador de EJEC-10 acepta solo para ese acto/recurso/monto; un pedido v1 emite igual
que antes.
**DoD:** tests dirigidos verdes (salida pegada) · regresión de identidad con `--rerun-tasks` · `ci_pasos.sh` con
"FALLOS: ninguno" · REPORTE.md.
**Estado:** HECHO

### H1.S1 — Dominio y emisión
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `EmisorDeAcceso.emitirEvidencia` con atadura opcional (claims `acto`,`recurso`,`monto`,`moneda`, `aud` pedida) | v1 sin cambios; v2 lleva los 4 claims | `StepUpV2Test` verde | HECHO |
| H1.S1.M2 | `CU04StepUp.abrir` valida la atadura (todo-o-nada, ADMIN, acto↔audiencia, UUID, monto, moneda) y la guarda en el desafío | pedido parcial / acto ajeno / monto mal formado → 422 AP-CU04-12 | `StepUpV2Test` verde | HECHO |
| H1.S1.M3 | Guarda de arranque de la vigencia (0 < v ≤ PT5M) | PT6M no construye | `StepUpV2Test` verde | HECHO |
| H1.S1.M4 | `EvidenciaDeStepUpJwt` de identidad rechaza evidencia con `acto` (atada a otro servicio) | evidencia v2 de núcleo no sirve en CU-08/134 | `EvidenciaDeStepUpJwtTest` verde | HECHO |

### H1.S2 — Contrato HTTP
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | OpenAPI: `EntradaDesafioDeStepUp` + campos opcionales, código AP-CU04-12, versión 1.1.0 | build genera el modelo | `gradlew :servicios:identidad:compileJava` exit 0 | HECHO |
| H1.S2.M2 | Controller mapea los campos; web test v2 201 + 400 (monto mal formado / campo extra) | | `SesionesStepUpWebTest` verde | HECHO |

### H1.S3 — Prueba de contrato contra el consumidor de EJEC-10
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Copia de referencia de los verificadores de entregas y núcleo (ced6d9ea) en test, decodificando con el JWKS real de identidad; matriz: correcto, límite (neto 0, 1500.0 vs 1500.00), otro usuario, otro recurso, otro monto, otra moneda, otro acto, otra audiencia, vencida, reusada (jti consumido por el doble del almacén del consumidor + desafío reusado), sin factor, evidencia v1 | | `StepUpV2ContratoConsumidoresTest` verde | HECHO |

### H1.S4 — Cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Regresión de identidad | todo verde | `./gradlew :servicios:identidad:test --rerun-tasks` | HECHO |
| H1.S4.M2 | CI de bóveda/contratos (Postman regenerado) | FALLOS: ninguno | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | HECHO |
| H1.S4.M3 | REPORTE.md + push + aviso a orquestadora | | `git push` | HECHO |

## H2 — R10-15 (REV-10, MEDIA; sumado por la orquestadora 2026-12-02): los actos de gobierno de identidad exigen su propio acto
**CA:** Dado un operador, cuando presenta en un acto de gobierno de identidad (roles, baja, usuarios internos, cuentas de
servicio, recuperación, medidas, revelar dato) una evidencia v2 emitida para un retiro o una entrega, o una de
identidad para OTRO acto u OTRO recurso, entonces se rechaza; una evidencia v2 con `aud=aportaya-identidad`, su acto y
su recurso se acepta una sola vez. La v1 (`aud=nucleo`, sin acto) se acepta solo hasta el fin de la convivencia
(`aportaya.step-up.gobierno.v1-hasta`) y después se rechaza. *(H4: el «tope duro» en código se quitó por R10-16; la fecha es solo configuración.)*
**DoD:** tests dirigidos + test negativo de reuso cruzado con emisión real · regresión de identidad `--rerun-tasks` ·
`ci_pasos.sh` FALLOS: ninguno.
**Estado:** HECHO
- Ambigüedad A6: convivencia v1 en identidad hasta 2026-12-15 (mismo tope que EJEC-10) porque el portal todavía manda
  v1; sin ella los actos de gobierno quedan inutilizables hoy. Confirmar con la orquestadora/Pablo.
- Ambigüedad A7: los actos de creación (CREAR_ROL, REGISTRAR_CUENTA_DE_SERVICIO, CREAR_USUARIO_INTERNO) no tienen
  recurso previo: se atan solo al acto y su evidencia NO lleva `recurso`.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `ActoDeGobierno` + `AtaduraDeEvidencia` admite `aud=aportaya-identidad` (acto de gobierno, recurso según el acto, sin monto) | emite v2 de identidad; rechaza monto o recurso indebido | `StepUpV2Test` verde | HECHO |
| H2.S1.M2 | Puerto `EvidenciaDeStepUp.consumir(actor, evidencia, acto, recurso)` y validador: v2 atada a aud/acto/recurso; v1 solo antes de `v1-hasta` (con tope) | matriz de `EvidenciaDeStepUpJwtTest` | `EvidenciaDeStepUpJwtTest` verde | HECHO |
| H2.S1.M3 | Las 19 llamadas pasan su acto y su recurso | compila; dobles actualizados | `compileTestJava` exit 0 | HECHO |
| H2.S1.M4 | Test negativo de reuso cruzado con emisión real: v2 de retiro/entrega y v2 de otro acto/recurso de identidad rechazadas en el validador real | | `StepUpV2ReusoCruzadoTest` verde | HECHO |
| H2.S1.M5 | Regresión de identidad + ci_pasos + reporte + push + aviso | todo verde | `gradlew … --rerun-tasks`, `ci_pasos.sh` | HECHO |

## H3 — Hallazgos de REV-13 sobre este trabajo (`docs/trabajo/2026-12-02-rev13-stepup-v2/INFORME.md`)
**CA:** Dado un PARTICIPANTE, cuando pide un desafío `ADMIN`, entonces se rechaza 403 y no se firma evidencia de
operador; el humo de identidad trae un caso válido coherente; una `AtaduraDeEvidencia` incoherente no se puede
construir; un tercero que conoce un `desafioId` no lo consume.
**DoD:** tests dirigidos · regresión de identidad `--rerun-tasks` · `ci_pasos.sh` FALLOS: ninguno.
**Estado:** HECHO
- B2 (coerción número→cadena de Jackson) y B4 (rastro de emisión, requiere `sql/`) quedan fuera: declarados.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | M1 · `ADMIN` (con o sin atadura) solo para sesión de operador; otro rol → 403 | participante ADMIN → 403, RETIRO sigue 201 | `StepUpV2Test` + `SesionesStepUpV2WebTest` verdes | HECHO |
| H3.S1.M2 | M2 · `example` v1 en `EntradaDesafioDeStepUp` y Postman regenerado | el caso válido del humo es `{"proposito":"RETIRO"}` | `generar_postman.py` + grep del humo | HECHO |
| H3.S1.M3 | B1 · validación en el constructor compacto del record | construir incoherente lanza | `StepUpV2Test` verde | HECHO |
| H3.S1.M4 | B3 · el desafío solo se consume si quien lo presenta es su dueño | B no quema el desafío de A | `StepUpV2Test` verde | HECHO |
| H3.S1.M5 | Regresión + CI + reporte + push + aviso | todo verde | `gradlew … --rerun-tasks`, `ci_pasos.sh` | HECHO |

## H4 — Pedido de la orquestadora antes de la 2.ª pasada de REV-13 (2026-12-02)
**CA:** (1) la fecha de fin de la v1 en el gobierno de identidad es solo configuración validada al arrancar (sin tope
en código; patrón de EJEC-10 R10-16) y está documentada en un runbook; (2) un `monto` numérico JSON se rechaza con 400;
(3) cada emisión de evidencia `ADMIN` deja rastro auditable sin token, sin monto y sin PII, por el mecanismo existente
(outbox `identidad.usuario_interno_*` → `auditoria.bitacora_evento`), verificado contra base real con el rol del
servicio; (4) `CU01VerificacionCorreoTest` deja de ser intermitente con la causa demostrada; (5) M1 con test negativo
por cada acto.
**DoD:** dirigidos · regresión de identidad `--rerun-tasks` · `ci_pasos.sh` FALLOS: ninguno.
**Estado:** HECHO
- Desvío registrado: B4 no necesita tocar `sql/` (equivalente existente: `identidad.evento_dominio` + consumidor de
  auditoría que ya escucha `aportaya.identidad.usuario_interno_*`).

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Quitar `TOPE_DE_CONVIVENCIA`; `v1-hasta` obligatoria, ISO con zona, log INFO de la fecha efectiva; runbook `docs/operacion/step-up-gobierno-identidad.md` | `2027-01-31T00:00:00Z` arranca; vacía o sin zona no | `EvidenciaDeStepUpJwtTest` verde | HECHO |
| H4.S1.M2 | B2 · `monto` solo como cadena (deserializador estricto vía mixin) | `{"monto": 6000.00}` → 400 | `SesionesStepUpV2WebTest` verde | HECHO |
| H4.S1.M3 | B4 · `CU04StepUp.verificar` emite `identidad.usuario_interno_step_up_emitido` (ids, acto, audiencia, recurso; sin token/monto) en la misma transacción | fila en `identidad.evento_dominio` con el rol `svc_identidad`, sin `evidencia`/`monto` | `CU04StepUpBitacoraTest` (base real) verde | HECHO |
| H4.S1.M4 | CU01 intermitente: causa demostrada + datos deterministas | reproducción con el sufijo colisionante y test verde | `CU01VerificacionCorreoTest` verde ×1 + evidencia de la causa | HECHO |
| H4.S1.M5 | M1 · test negativo 403 por cada acto (23) para un PARTICIPANTE | 23 × 403 | `SesionesStepUpV2WebTest` verde | HECHO |
| H4.S1.M6 | Regresión + CI + reporte + push + aviso | todo verde | `gradlew … --rerun-tasks`, `ci_pasos.sh` | HECHO |

## H5 — R10-22 (REV-10, Media): acto `ANULAR_DESEMBOLSO` de entregas 2.6.0 (EJEC-10 @ 93fccb49)
**CA:** Dado un operador, cuando pide la evidencia de `ANULAR_DESEMBOLSO` con `aud=aportaya-entregas`, recurso = la
entrega y monto = el de la orden (contrato `step-up-jwt.md:74` en la rama de EJEC-10), entonces identidad la emite y la
copia del verificador de entregas la acepta solo para ese acto; con otra audiencia → 422 AP-CU04-12; un participante →
403. La lista de actos de dinero de identidad es exactamente la de los consumidores (entregas 3, núcleo 2).
**DoD:** dirigidos · regresión identidad `--rerun-tasks` · `ci_pasos.sh` FALLOS: ninguno.
**Estado:** HECHO
- Discrepancia registrada: el aviso decía «recurso = ordenId»; el contrato y el código de EJEC-10
  (`CU28AnularOrden.java:95-102`) usan la ENTREGA como recurso y el monto de la orden. Se sigue el contrato.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `ANULAR_DESEMBOLSO` → `aportaya-entregas` en `AtaduraDeEvidencia` y en el enum del OpenAPI | emite v2 con ese acto | `StepUpV2Test` verde | HECHO |
| H5.S1.M2 | Prueba de contrato: la copia de entregas (procedencia 93fccb49, sin cambios desde ced6d9ea) acepta ANULAR_DESEMBOLSO y lo rechaza como otro acto; la lista de actos de dinero coincide con la de los consumidores | | `StepUpV2ContratoConsumidoresTest` verde | HECHO |
| H5.S1.M3 | M1: el 403 por cada acto pasa de 23 a 24 | | `SesionesStepUpV2WebTest` verde | HECHO |
| H5.S1.M4 | Regresión + CI + reporte + push + aviso | | `gradlew … --rerun-tasks`, `ci_pasos.sh` | HECHO |

## H6 — Bajos abiertos de la 2.ª pasada de REV-13 (retomado 2026-12-02 por pedido del usuario)
**CA:** Dado identidad sin `IDENTIDAD_STEP_UP_V1_HASTA`, cuando arranca, entonces NO levanta (regla 90.3.4); con la
variable, levanta con esa fecha. Dado un `identidad.usuario_interno_step_up_emitido`, cuando auditoría lo registra,
entonces `comun.bitacora_evento.accion` es una acción del catálogo cerrado `TipoAccion` que dice autenticación, no
`ACTUALIZACION`.
**DoD:** dirigidos verdes · regresión de identidad y de auditoría `--rerun-tasks` · `ci_pasos.sh` FALLOS: ninguno.
**Estado:** HECHO
- Alcance: `servicios/identidad`, `servicios/auditoria` (la rama ya lo toca; B5 vive en su consumidor),
  `scripts/generar_compose.py` + compose generado (sin esto la variable nunca llega al contenedor: el regex
  `[A-Z_]+` no lee nombres con dígitos — `V1`), runbook y `despliegue/TEST.md`. **OUT:** `servicios/entregas`
  (EJEC-10), B6 (contrato de EJEC-10), `sql/` (B5 usa un valor que el catálogo ya tiene).
- Tercer bajo de REV-13: es B6, de EJEC-10 → no aplica a este lote.
- Ambigüedad B5: el catálogo `TipoAccion` (`docs/entidades/09_auditoria_reportes.puml:47-65`, `ck_bitacora_evento_accion`)
  no tiene una acción «step-up». Supuesto: la emisión es una re-autenticación con segundo factor → `INICIO_SESION`
  (acción de autenticación del catálogo). Confirmar con el dueño de auditoría / Pablo; si quieren una acción propia es
  un cambio del modelo (`generar_ddl.py`), no de este lote.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | B7 · `application.yml` sin valor por omisión; las 4 pruebas de arranque declaran la variable; prueba nueva: sin la variable el contexto NO levanta | sin variable → falla nombrando `IDENTIDAD_STEP_UP_V1_HASTA` | `gradlew :servicios:identidad:test --tests "*V1Hasta*"` y `integrationTest --tests "Arranque*"` verdes | HECHO |
| H6.S1.M2 | B7 · despliegue: `generar_compose.py` lee nombres con dígitos; valor local de desarrollo y `${IDENTIDAD_STEP_UP_V1_HASTA}` en el desplegado; compose regenerado; Javadoc, runbook y TEST.md dicen «falta = no arranca» | compose de identidad declara la variable | `python3 scripts/generar_compose.py --coolify && grep V1_HASTA docker-compose.coolify.yml` | HECHO |
| H6.S2.M1 | B5 · `accionDe("identidad.usuario_interno_step_up_emitido")` → `INICIO_SESION`; las demás clasificaciones no cambian | prueba dirigida | `gradlew :servicios:auditoria:test --tests "*ConsumidorDeCambiosDeAcceso*"` verde | HECHO |
| H6.S2.M2 | Tercer bajo de REV-13 (2.ª pasada: B5, B6, B7; 1.ª pasada B1–B4 ya cerrados en H3/H4) | existe un bajo abierto, distinto de B6, en el alcance de identidad | `grep -n "^#### B" docs/trabajo/2026-12-02-rev13-stepup-v2/INFORME.md` | DESCARTADO (2026-12-02, sesión de nube EJEC-13): el único bajo que queda es B6, contrato de EJEC-10 en `servicios/entregas`, fuera de este lote por pedido explícito. Supuesto registrado en el REPORTE |
| H6.S1.M3 | Re-ejecución EN LA NUBE de los dirigidos de B7 y B5 (la evidencia de H6.S1.M1/H6.S2.M1 era de la Mac) | los dirigidos pasan en el contenedor de nube | `gradlew :servicios:identidad:integrationTest --tests "*Arranque*" ... :servicios:auditoria:test --tests "*ConsumidorDeCambiosDeAcceso*" --rerun-tasks` | HECHO — exit 0, `evidencia/h6-dirigidos-nube.txt` |
| H6.S3.M1 | Regresión identidad + auditoría + `ci_pasos.sh` | 0 fallos | `gradlew :servicios:identidad:check :servicios:identidad:integrationTest :servicios:auditoria:check --rerun-tasks --continue` · `ci_pasos.sh` | HECHO (nube 2026-12-02): identidad 187·234·329·3, auditoría 66·82·81·2, 0 fallos, cobertura y spotless OK; `ci_pasos.sh` FALLOS: ninguno · `evidencia/h6-regresion-nube.txt`, `evidencia/h6-ci-pasos.txt`. Desvío: auditoría se corrió con webTest/integrationTest/contractTest/sagaTest como en CI (ver REPORTE) |

## H7 — R10-26 (REV-10 6.ª pasada, Media) + R10-31 (Baja): identidad emite la evidencia de P-25 (relevo c, nube 2026-12-02)
**CA:** Dado un operador, cuando pide la evidencia `ADMIN, aud=aportaya-entregas, acto=VERIFICAR_CUENTA_DESTINO,
recurso=<cuenta destino>` SIN monto ni moneda, entonces identidad la emite (claims `acto` y `recurso`, sin `monto` ni
`moneda`) y la copia del verificador de entregas @ f72f4580 la acepta para P-25. El mismo acto CON monto → 422
AP-CU04-12; cualquier otro acto de entregas (AUTORIZAR_ENTREGA, EMITIR_DESEMBOLSO, ANULAR_DESEMBOLSO) o de núcleo SIN
monto → 422; acto desconocido o recurso vacío → 422 (dominio) / 400 (HTTP, enum del contrato).
**DoD:** dirigidos `--tests "*StepUp*" --tests "*ActosDe*"` verdes · regresión `:servicios:identidad:check
:servicios:identidad:integrationTest --rerun-tasks` · `ci_pasos.sh` FALLOS: ninguno.
**Estado:** A MEDIAS (H7.S2.M1: `ci_pasos.sh` 14/15 por el catálogo generado fuera del lote; ver fila)
- Diseño: excepción **cerrada y declarada** — `AtaduraDeEvidencia.ACTOS_SIN_DINERO` (lista blanca acto→audiencia, hoy un
  solo par). La invariante de dinero del constructor (recurso+monto exacto+moneda) no cambia para `AUDIENCIA_DEL_ACTO`.
- Alcance: `servicios/identidad` (dominio, OpenAPI, pruebas) y este directorio. **OUT:** `servicios/entregas`,
  `apps/*` (el portal `paso-de-seguridad-v2.ts` también necesita el acto: queda para EJEC-15), otros servicios.
- Contrato consumido: `EvidenciaDeStepUpJwt.atada` y `ExigenciaDeStepUp.Acto.VERIFICAR_CUENTA_DESTINO` en
  `origin/claude/mvp-ejec10-entregas-stepup` @ `f72f4580` (solo lectura; P-25 aún no está en nice-mayer).
- R10-31: ANULAR_DESEMBOLSO se documenta con recurso = la ORDEN (B6, entregas 2.8.0); identidad firma el UUID tal cual,
  así que es cambio de documentación + nombres en las pruebas, no de comportamiento.
- Desvíos registrados: (1) la 1.ª regresión falló por el barrido de tamaño (<300 líneas); los casos R10-26 se movieron a
  `StepUpV2SinDineroTest` y `contrato/StepUpV2ContratoVerificarCuentaTest` sin tocar aserciones. (2) recurso `""` por HTTP
  da 422 AP-CU04-12 (Jackson lo lee como ausente), no 400; se prueba como 422. (3) El catálogo de operaciones generado
  vive en `apps/backoffice` y `servicios/auditoria` (fuera del lote): no se commiteó.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | `ACTOS_SIN_DINERO` en `AtaduraDeEvidencia` (constructor y `de`) | emite VERIFICAR_CUENTA_DESTINO sin monto; con monto u otro acto sin monto → AP-CU04-12 | `gradlew :servicios:identidad:test --tests "*StepUpV2Test*"` verde | HECHO — 15/15, `evidencia/h7-m1-dirigidos.txt` |
| H7.S1.M2 | Prueba de contrato productor: copia del verificador de entregas actualizada a f72f4580 (rama sin monto); lista de actos de identidad (dinero ∪ sin dinero) = la de los consumidores | la copia acepta la evidencia de P-25 y la rechaza con otro recurso/acto | `--tests "*ContratoConsumidores*" --tests "*ActosDe*"` verde | HECHO — Contrato 15/15, ActosDe 2/2, `evidencia/h7-m2-contrato.txt` |
| H7.S1.M3 | OpenAPI 1.1.0 → 1.2.0 (aditivo): enum `acto` + VERIFICAR_CUENTA_DESTINO, descripción de la excepción; R10-31 (recurso = la orden); 403 por acto 24 → 25 | el web test 403/201 cubre el acto nuevo | `--tests "*SesionesStepUpV2*"` verde | HECHO — V2 9/9, v1 6/6, `evidencia/h7-m3-openapi-web.txt` (1.ª corrida en rojo por TEST_BUG, clasificada ahí) |
| H7.S2.M1 | Regresión de identidad + `ci_pasos.sh` + REPORTE + push | 0 fallos | `gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks` · `ci_pasos.sh` | A MEDIAS — regresión de identidad verde (195·237·329·3, 0 fallos; `evidencia/h7-regresion-identidad.txt`). `ci_pasos.sh` 14/15: falla «Catalogo de operaciones sin divergencia» porque el catálogo generado (`apps/backoffice/.../operaciones.json`, `servicios/auditoria/.../catalogo-operaciones.json`) refleja el OpenAPI 1.2.0; regenerarlo toca archivos fuera del lote y el commit fue denegado. Falta: correr `python3 scripts/generar_catalogo_operaciones.py` y commitear esos 2 archivos quien tenga ese alcance (integración/orquestadora); diff en `evidencia/h7-catalogo-regenerado.diff.txt` |
| H7.S2.M2 | Relevo d (nube 2026-12-02, autorizado por Pablo SOLO para el catálogo generado): regenerar el catálogo de operaciones con `scripts/generar_catalogo_operaciones.py` (el mismo que corre ci_pasos/CI) y, si aplica, los ejemplos de identidad de `packages/simulado` con su script | el diff del catálogo solo refleja `abrirDesafioDeStepUp` de identidad 1.2.0; `ci_pasos.sh` 15/15 | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` → FALLOS: ninguno · regresión de identidad `--rerun-tasks` · (si se tocó simulado) `vitest run pruebas/ejemplos-contra-esquema.spec.ts` | EN CURSO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| B7: TEST hoy NO recibe la variable (el compose no la declara) y corre con el valor por omisión | al desplegar este cambio sin cargar `IDENTIDAD_STEP_UP_V1_HASTA` en Coolify, identidad no arranca | declarado en REPORTE y TEST.md; Pablo la carga antes de promover (P-18) |
| Desafíos en memoria (ya existente) | con >1 réplica un desafío abierto en A no se verifica en B | riesgo residual heredado, registrado |
| Postman regenerado toca `postman/` | archivo generado compartido | solo por el generador, nunca a mano |
| El verificador de EJEC-10 cambia en revisión | la prueba de contrato quedaría contra copia vieja | copia con SHA de procedencia |
