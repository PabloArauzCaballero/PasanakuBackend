# Reporte — EJEC-13 · `identidad` emite la evidencia step-up v2 (atada al acto)

> **AVANCE: 40 / 41 — 97,6 %** (`plan_status.py`; el 41.º es H6.S2.M2, DESCARTADO, no suma). Relevo d (nube 2026-12-02): **H7 (R10-26 + R10-31) HECHO** — catálogo de operaciones regenerado con `scripts/generar_catalogo_operaciones.py` (autorizado por Pablo; diff = solo `abrirDesafioDeStepUp`, identidad 1.2.0), `ci_pasos.sh` **15/15 «FALLOS: ninguno»**, regresión de identidad verde (195·237·329·3). Ejemplos de `packages/simulado` sin cambios (no se invalidan; spec 396/396).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec13-stepup-v2` (sin PR)
- Contrato implementado: `docs/auditoria-produccion/contratos/step-up-jwt.md §v2`, tal como está en
  `origin/claude/mvp-ejec10-entregas-stepup` @ `ced6d9ea` (la rama de EJEC-10, en revisión; ese doc **no** se editó).
- Peldaño de evidencia alcanzado (actualizado en el relevo d, 2026-12-02, H7 cerrado): **`TESTED`** para `identidad` (regresión completa de identidad en verde + CI de
  bóveda/contratos en verde). **No** es `VERIFIED` del camino del dinero: la prueba de contrato corre contra una
  **copia** de los verificadores de EJEC-10 (doble declarado, regla 65), no contra `entregas`/`nucleo-financiero`
  desplegados.

## H7 — R10-26 / R10-31 (relevo c, sesión de nube 2026-12-02)

Peldaño de H7: **`TESTED`** para identidad (dirigidos + regresión de identidad en verde). No `VERIFIED`: la prueba de
contrato corre contra la **copia** del verificador de entregas @ `f72f4580` (doble declarado, regla 65), no contra
entregas/portal desplegados; y el CI réplica no está completo (ver A medias).

### Completado (H7)
| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H7.S1.M1 | `AtaduraDeEvidencia.ACTOS_SIN_DINERO`: lista blanca **cerrada** por par (acto, audiencia), hoy solo `VERIFICAR_CUENTA_DESTINO`→`aportaya-entregas`. Ese acto se firma con recurso (la cuenta) y **sin** `monto`/`moneda`; con monto o moneda → 422 AP-CU04-12. La invariante del constructor para los actos de dinero no cambió: AUTORIZAR_ENTREGA, EMITIR_DESEMBOLSO, ANULAR_DESEMBOLSO, APROBAR/RECHAZAR_RETIRO sin monto → 422 | `gradlew :servicios:identidad:test --tests "*StepUp*"` | PASS — `StepUpV2Test` 12/12 + `StepUpV2SinDineroTest` 3/3 (correcto / límite / inválido) · `evidencia/h7-m1-dirigidos.txt`, `evidencia/h7-regresion-identidad.txt` |
| H7.S1.M2 | Prueba de contrato del PRODUCTOR: copia del verificador de entregas actualizada a `f72f4580` (rama `esperada.monto()==null`); el payload de P-25 queda fijado (claims exactos: `iss aud sub iat exp jti proposito desafio_id acr amr acto recurso`, sin `monto`/`moneda`); entregas lo acepta una vez (jti), y lo rechaza para otra cuenta, otro acto, otro operador, con monto, o en núcleo; una evidencia con monto no sirve para P-25. Lista de actos de identidad (dinero ∪ sin dinero) = la de los consumidores | `--tests "*Contrato*" --tests "*ActosDe*"` | PASS — `StepUpV2ContratoVerificarCuentaTest` 4/4, `StepUpV2ContratoConsumidoresTest` 11/11, `ActosDeDineroDeLosConsumidoresTest` 2/2 · `evidencia/h7-m2-contrato.txt` |
| H7.S1.M3 | OpenAPI identidad **1.1.0 → 1.2.0** (aditivo): `VERIFICAR_CUENTA_DESTINO` en el enum `acto`, excepción descripta; **R10-31**: ANULAR_DESEMBOLSO documentado con recurso = la ORDEN (YAML, comentario de `AtaduraDeEvidencia`, pruebas de dominio y de contrato). Web: 201 de P-25 con la atadura exacta al caso de uso; 422 (con monto, sin recurso, recurso vacío, otro acto de entregas sin monto, otra audiencia); 400 (acto desconocido, recurso no UUID); 403 a participante por acto 24 → 25 | `gradlew :servicios:identidad:webTest --tests "*SesionesStepUp*"` | PASS — V2 9/9, v1 6/6 · `evidencia/h7-m3-openapi-web.txt` |

### Completado (H7, relevo d)
| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H7.S2.M2 | Catálogo de operaciones regenerado con el script oficial (el mismo que corre `ci_pasos.sh`): solo cambia `abrirDesafioDeStepUp` (POST /sesiones/desafios) en `apps/backoffice/.../operaciones.json` y `servicios/auditoria/.../catalogo-operaciones.json` (los dos que reescribe el generador); diff idéntico al registrado en `h7-catalogo-regenerado.diff.txt`. `packages/simulado`: el ejemplo de identidad solo tiene cuerpos de respuesta y 1.2.0 cambia el request: no se invalida | `python3 scripts/generar_catalogo_operaciones.py` · `yarn vitest run pruebas/ejemplos-contra-esquema.spec.ts` | PASS — `evidencia/h7-m2-catalogo-commit.diff.txt`, `evidencia/h7-m2-simulado.txt` (396/396) |
| H7.S2.M1 | Regresión de identidad + CI réplica completa | `gradlew --no-daemon :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue` · `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | PASS — BUILD SUCCESSFUL, test 195 · webTest 237 · integrationTest 329 · barrido 3, 0 fallos (`evidencia/h7-regresion-identidad-relevo-d.txt`); ci_pasos 15/15, «FALLOS: ninguno» (`evidencia/h7-ci-pasos-15de15.txt`) |

```text
$ bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh
rc=0 del script; pasos exit=0: 15 / 15
...
=== contratos · Catalogo de operaciones sin divergencia
exit=0
...
FALLOS: ninguno
```

### A medias (H7)
Ninguna.

#### Desvíos y hallazgos del relevo d
- `yarn ejemplos` (sin `--forzar`) también creó 4 ejemplos de `aportes/*` y reescribió `identidad/asignarRolesUsuarioInterno.json`
  (deprecado en 7189c7ad2, anterior a 1.2.0). Ninguno viene del cambio de identidad 1.2.0 → fuera del lote: se revirtieron
  y no se commitearon. Quedan como deuda de `packages/simulado` para quien tenga ese alcance.
- 1.ª corrida de la regresión: `generateJooq` FAILED (`Connection to 127.0.0.1:5433 refused`) → `ENVIRONMENT` (contenedor
  nuevo sin base). Se levantó PostgreSQL 16 en 5433 con `sql/aplicar.sql` (exit 0) y `dockerd`, y se re-corrió en verde.
- `gradlew.bat` aparece modificado al clonar (solo fin de línea CRLF); no es de este trabajo, se descartó para cambiar de rama.

### Pendiente (H7)
Ninguna microtarea de H7 sin empezar. Fuera del lote (no es de EJEC-13): el portal (`apps/*`, EJEC-15,
`paso-de-seguridad-v2.ts`) tampoco conoce el acto y su `AtaduraDeDinero` exige monto (R10-26, 2.ª mitad).

### No cubierto (H7)
- P-25 de punta a punta con entregas y portal reales: no ejercitado (entregas con P-25 está en la rama de EJEC-10
  `f72f4580`, no en `nice-mayer`; el portal no tiene la pantalla). La compatibilidad está probada contra la **copia** del
  verificador, no contra el servicio.
- La prueba de contrato del lado CONSUMIDOR (en entregas) no es de este lote.
- `docs/operacion/step-up-gobierno-identidad.md:34` sigue citando `EntradaDesafioDeStepUp, 1.1.0` (doc de operación, no
  cambia el comportamiento); no se tocó.

### Decisiones y ambigüedades (H7)
- La excepción es por **par** (acto, audiencia) en una lista blanca cerrada; agregar otro acto sin dinero es un cambio
  de contrato con su prueba, no un ajuste. Supuesto: P-25 es el único acto sin plata de un servicio de dinero (así lo
  exige entregas @ f72f4580 con `exigirSinMonto`). Confirmar con Pablo si aparecen otros.
- Recurso vacío por HTTP → 422 AP-CU04-12 (no 400): el contrato declara `format: uuid` y Jackson lee `""` como ausente;
  el rechazo ocurre igual en el dominio. Se probó y se documenta así.
- Catálogo generado fuera del lote: se priorizó la restricción explícita del pedido sobre «ci_pasos en verde».
  A confirmar por la orquestadora: regenerarlo en la integración.

### Regla 91.6 / 98.8 (H7)
Identidad no mueve dinero ni genera asientos: firma una evidencia de MFA. El acto nuevo **no** lleva importe. Saltos:
operador → identidad (`POST /sesiones/desafios` + verificación) → evidencia JWT → entregas (`CU18VerificarPorOperador`).
Duplicado: el `jti` se consume una sola vez en el consumidor (probado contra la copia: 2.º consumo → `false`). Caída del
dependido y traza con `correlationId`: no aplican a este cambio de emisor (no hay llamada saliente nueva).

### Seguridad (regla 90.6)
Amenaza: una evidencia de «verificar cuenta» usada para mover plata, o una de dinero sin importe. Control:
`AtaduraDeEvidencia` (constructor + `de`) y el enum del contrato; entregas además exige `monto == null`. Prueba:
`StepUpV2SinDineroTest.excepcionCerrada`, `StepUpV2ContratoVerificarCuentaTest.verificarCuentaNoSeReusa`, 403 por acto.
Riesgo residual: ninguno nuevo en identidad; los logs y el evento de auditoría siguen llevando solo identificadores.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `EmisorDeAcceso.emitirEvidencia` con atadura: `aud` = servicio del acto, claims `acto`, `recurso`, `monto` (cadena exacta), `moneda`; sin atadura emite la v1 de siempre | `gradlew :servicios:identidad:test --tests "*StepUp*"` | PASS — `StepUpV2Test` 7/7, `StepUpTest` 5/5 · `evidencia/h1-dirigidos.txt` |
| H1.S1.M2 | `AtaduraDeEvidencia.de` (dominio): todo-o-nada, solo `ADMIN`, acto↔audiencia, recurso UUID canónico, monto `^\d{1,12}\.\d{2}$`, moneda del catálogo `Moneda`; si no → 422 `AP-CU04-12`. La atadura viaja con el desafío y no se puede cambiar entre abrir y verificar | ídem | PASS — `ataduraIncoherente`, `valoresMalFormados`, `elCasoDeUsoExigeAdmin` |
| H1.S1.M3 | Guarda de arranque: `aportaya.mfa.vigencia-evidencia` debe ser `0 < v ≤ PT5M` (contrato) | ídem | PASS — `vigenciaDelContrato` (PT5M arranca; PT5M1S, 0, −1 s, PT6M no) |
| H1.S1.M4 | El consumidor propio de identidad (gobierno CU-08/CU-134) rechaza una evidencia con `acto` (atada a un acto de núcleo/entregas): un MFA ya no sirve para aprobar un retiro **y** cambiar un rol | `--tests "*EvidenciaDeStepUpJwt*"` | PASS — `EvidenciaDeStepUpJwtTest.invalidas` (4/4 en la clase) |
| H1.S2.M1 | OpenAPI `identidad` **1.0.0 → 1.1.0** (aditivo): `EntradaDesafioDeStepUp` + `audiencia`, `acto`, `recurso`, `monto`, `moneda` opcionales; 422 `AP-CU04-12` documentado. CU-04 de la bóveda: error `ATADURA_INVALIDA` + criterio Gherkin con su prueba (`CU04StepUpAtadoTest`) | `gradlew :servicios:identidad:compileTestJava` · `verificar_criterios.py` | exit 0 · "Sin divergencias entre la boveda y el codigo." |
| H1.S2.M2 | `SesionesController` pasa la atadura tal cual; sin atadura llama a la sobrecarga v1 (camino v1 intacto) | `gradlew :servicios:identidad:webTest --tests "*SesionesStepUp*"` | PASS — `SesionesStepUpV2WebTest` 3/3 (201 + captor, 400 ×4, 422 ×2), `SesionesStepUpWebTest` 6/6 sin cambios |
| H1.S3.M1 | Prueba de contrato del productor: evidencia del `CU04StepUp` real, firmada por el `EmisorDeAcceso` real, decodificada con **su JWKS público** y validada por la copia de referencia de los verificadores de EJEC-10 | `--tests "*StepUp*"` | PASS — `StepUpV2ContratoConsumidoresTest` 10/10 |
| H1.S4.M1 | Regresión de identidad | `gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue` | BUILD SUCCESSFUL — test 172 · webTest 231 · integrationTest 324 · 0 fallos · spotless + cobertura OK · `evidencia/h1-regresion-identidad.txt` |
| H1.S4.M2 | CI de bóveda y contratos sobre el árbol commiteado | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | 15/15 `exit=0`, **FALLOS: ninguno** · `evidencia/h1-ci-pasos.txt` |
| H1.S4.M3 | Reporte, push a la rama y aviso a la orquestadora | `git push -u origin claude/mvp-ejec13-stepup-v2` | ver mensaje de cierre |

| H2.S1.M1 | R10-15 · `ActoDeGobierno` (19 actos) y atadura v2 de identidad: `aud=aportaya-identidad`, acto, recurso (salvo altas), sin monto | `--tests "*StepUp*"` | PASS — `StepUpV2Test` 9/9 (`evidenciaDeGobierno`, `gobiernoIncoherente`) · `evidencia/h2-dirigidos.txt` |
| H2.S1.M2 | Puerto `consumir(actor, evidencia, acto, recurso)`; el validador de gobierno exige su aud/acto/recurso; la v1 (aud núcleo, sin acto) solo hasta `aportaya.step-up.gobierno.v1-hasta` (entonces con tope duro 2026-12-15T00:00:00Z; **reemplazado en H4.S1.M1**: hoy es solo configuración) | `--tests "*EvidenciaDeStepUpJwt*"` | PASS — `EvidenciaDeStepUpJwtTest` 8/8 |
| H2.S1.M3 | Las 19 llamadas de gobierno pasan su acto y su recurso (roles, solicitudes, asignaciones, baja, usuarios internos, cuentas de servicio, recuperación, medidas, revelar dato) | `gradlew :servicios:identidad:compileTestJava` | exit 0 |
| H2.S1.M4 | **Test negativo de reuso cruzado con emisión real** (`StepUpV2ReusoCruzadoTest`): v2 de retiro y de entrega rechazadas en los 19 actos; v2 de RETIRAR_ROL rechazada para otro rol, otro acto, otro usuario y reusada; aceptada una vez para lo suyo; un alta no sirve para otra alta; v2 de identidad rechazada por los verificadores de EJEC-10; v1 aceptada en convivencia y rechazada al terminar | `--tests "*StepUp*"` | PASS — 4/4 |
| H2.S1.M5 | Regresión de identidad + CI | `gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue` · `ci_pasos.sh` | BUILD SUCCESSFUL — test 182 · webTest 231 · integrationTest 324 · barrido 3 · 0 fallos · FALLOS: ninguno · `evidencia/h2-regresion-identidad.txt`, `evidencia/h2-ci-pasos.txt` |

| H3.S1.M1 | REV-13 M1 · `proposito=ADMIN` (con o sin atadura) solo con sesión de operador (`BACKOFFICE`); un PARTICIPANTE recibe 403 `AP-SEG-01` y no se llama al caso de uso | `--tests "*SesionesStepUp*"` | PASS — `SesionesStepUpV2WebTest.participanteNoPideAdmin` · `evidencia/h3-rev13.txt` |
| H3.S1.M2 | REV-13 M2 · `example` v1 en `EntradaDesafioDeStepUp`: el caso válido del humo vuelve a `{"proposito":"RETIRO"}` | `generar_postman.py` | humo regenerado (línea pegada en `h3-rev13.txt`) |
| H3.S1.M3 | REV-13 B1 · invariantes en el constructor compacto de `AtaduraDeEvidencia` | `--tests "*StepUp*"` | PASS — `recordNoSeConstruyeIncoherente` (8 casos) |
| H3.S1.M4 | REV-13 B3 · el desafío solo lo consume su dueño (`remove(id, a)` atómico) | ídem | PASS — `terceroNoQuemaElDesafio` |
| H3.S1.M5 | Regresión + CI | `gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue` · `ci_pasos.sh` | BUILD SUCCESSFUL — 184 · 232 · 324 · 3 · 0 fallos · FALLOS: ninguno · `h3-ci-pasos.txt` |

| H4.S1.M1 | R10-16 · `v1-hasta` es SOLO configuración (`IDENTIDAD_STEP_UP_V1_HASTA`): sin tope en código, obligatoria, ISO con zona, INFO con la fecha efectiva al arrancar; una prórroga (2027-01-31) se configura y funciona. Runbook `docs/operacion/step-up-gobierno-identidad.md` | `--tests "*EvidenciaDeStepUpJwt*"` | PASS — `configuracionDeLaConvivencia` · `evidencia/h4-pruebas.txt` |
| H4.S1.M2 | REV-13 B2 · `monto` como número JSON → 400 (mixin `ModuloDeMontoEstricto` sobre el modelo generado); verificado también con el `ObjectMapper` del contexto real | `--tests "*SesionesStepUp*" "*ArranqueEntradaMalFormadaTest"` | PASS — `montoNumericoEs400` (4 valores), `montoNumericoEnElContextoReal` |
| H4.S1.M3 | REV-13 B4 · cada emisión `ADMIN` deja `identidad.usuario_interno_step_up_emitido` en `identidad.evento_dominio` (outbox, misma transacción) con `desafioId`, `jti`, `contrato`, `acto`, `audiencia`, `recursoId`; sin JWT, monto ni moneda. El tema cae en el patrón del consumidor de auditoría (`bitacora_evento`). Sin cambio de `sql/` (equivalente existente) | `--tests "*CU04StepUpBitacoraTest"` (PostgreSQL real, `SET LOCAL ROLE svc_identidad`) | PASS — 2/2 · `evidencia/h4-tema-auditoria.txt` |
| H4.S1.M4 | `CU01VerificacionCorreoTest` determinista: clave sin cifras. Causa demostrada: 42/200 000 sufijos (0,021 %) chocan; ej. sufijo `9b231607` → teléfono terminado en `2026` | `python3 -I colision_cu01.py` + `--tests "*CU01VerificacionCorreoTest"` | PASS — `evidencia/h4-causa-cu01.txt`, 2/2 |
| H4.S1.M5 | REV-13 M1 · test negativo por cada acto: un PARTICIPANTE recibe 403 `AP-SEG-01` en los 23 actos | `--tests "*SesionesStepUp*"` | PASS — `participanteNoPideNingunActo` |
| H4.S1.M6 | Regresión + CI | `gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue` · `ci_pasos.sh` | BUILD SUCCESSFUL — 184 · 234 · 327 · 3 · 0 fallos · FALLOS: ninguno · `evidencia/h4-ci-pasos.txt` |

| H5.S1.M1 | R10-22 · `ANULAR_DESEMBOLSO` (entregas 2.6.0) se firma con `aud=aportaya-entregas`, recurso = la entrega y monto = el de la orden (contrato `step-up-jwt.md:74` de EJEC-10); con otra audiencia → AP-CU04-12 | `--tests "*StepUp*"` | PASS — `StepUpV2Test.anularDesembolso` · `evidencia/h5-pruebas.txt` |
| H5.S1.M2 | La copia del verificador de entregas (re-verificada sin cambios en 93fccb49) acepta ANULAR_DESEMBOLSO solo para ese acto y esa entrega; la lista de actos de dinero de identidad es exactamente la de los consumidores (entregas 3, núcleo 2) | ídem | PASS — `entregasAceptaAnular`, `ActosDeDineroDeLosConsumidoresTest` |
| H5.S1.M3 | M1 · el 403 para un PARTICIPANTE cubre los 24 actos | `--tests "*SesionesStepUp*"` | PASS — `participanteNoPideNingunActo` |
| H5.S1.M4 | Regresión + CI | `gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue` · `ci_pasos.sh` | BUILD SUCCESSFUL — 187 · 234 · 327 · 3 · 0 fallos · FALLOS: ninguno · `evidencia/h5-ci-pasos.txt` |

| H6.S1.M1 | REV-13 B7 · `IDENTIDAD_STEP_UP_V1_HASTA` obligatoria: `application.yml` sin valor por omisión. Sin la variable el contexto REAL no levanta y la causa raíz nombra la variable; con los mismos argumentos más la variable, levanta (control). Las 4 pruebas de arranque declaran una fecha sintética | `gradlew :servicios:identidad:integrationTest --tests "*Arranque*" --tests "*CU01VerificacionCorreoTest" --tests "*CU04StepUpBitacoraTest" --rerun-tasks` | BUILD SUCCESSFUL — `ArranqueSinV1HastaTest` 2/2, `ArranqueTest` 1/1, `ArranquePuertaDeEntradaTest` 4/4, `ArranqueEntradaMalFormadaTest` 6/6, CU01 2/2, CU04StepUpBitacora 2/2 · `evidencia/h6-dirigidos.txt` |
| H6.S1.M2 | REV-13 B7 · despliegue: `generar_compose.py` lee nombres con dígitos (`V1`); el compose de Coolify declara `IDENTIDAD_STEP_UP_V1_HASTA: ${IDENTIDAD_STEP_UP_V1_HASTA}` (única línea cambiada); valor de desarrollo solo en el compose local. Javadoc, runbook y `despliegue/TEST.md` dicen «ausente = no arranca» | `python3 scripts/generar_compose.py --coolify` + diff | exit 0, diff de 1 línea · `evidencia/h6-compose.txt` |
| H6.S2.M1 | REV-13 B5 · `usuario_interno_step_up_emitido` se registra en `comun.bitacora_evento` como `INICIO_SESION` (acción de autenticación del catálogo cerrado `TipoAccion`), con entidad `usuario_interno` y el detalle en `valor_nuevo.carga`; las demás clasificaciones no cambian. Sin cambio de `sql/` | `gradlew :servicios:auditoria:test --tests "*ConsumidorDeCambiosDeAcceso*" --rerun-tasks` | PASS — `ConsumidorDeCambiosDeAccesoTest` 8/8 (nueva: `emisionDeStepUp`) · `evidencia/h6-dirigidos.txt` |
| H6.S1.M3 | Re-ejecución **en la nube** de los dirigidos de B7 y B5 (los de H6.S1.M1/H6.S2.M1 corrieron en la Mac): sin `IDENTIDAD_STEP_UP_V1_HASTA` el contexto real no levanta; la emisión va a bitácora como `INICIO_SESION`, valor que está en `ck_bitacora_evento_accion` (`sql/10_tablas/09_auditoria_reportes/bitacora_evento.sql:30`) y en `TipoAccion` (`09_auditoria_reportes.puml:63`) | `gradlew :servicios:identidad:integrationTest --tests "*Arranque*" --tests "*CU01VerificacionCorreoTest" --tests "*CU04StepUpBitacoraTest" :servicios:auditoria:test --tests "*ConsumidorDeCambiosDeAcceso*" --rerun-tasks` | exit 0 — `ArranqueSinV1HastaTest` 2/2, `ArranqueTest` 1/1, `ArranquePuertaDeEntradaTest` 4/4, `ArranqueEntradaMalFormadaTest` 6/6, CU01 2/2, `CU04StepUpBitacoraTest` 2/2, `ConsumidorDeCambiosDeAccesoTest` 8/8 · `evidencia/h6-dirigidos-nube.txt` |
| H6.S3.M1 | Regresión de identidad y de auditoría + réplica de CI (bóveda/contratos), en la nube | `gradlew :servicios:identidad:check :servicios:identidad:integrationTest :servicios:auditoria:check --rerun-tasks --continue` y luego `gradlew :servicios:auditoria:check :servicios:auditoria:webTest :servicios:auditoria:integrationTest :servicios:auditoria:contractTest :servicios:auditoria:sagaTest --rerun-tasks --continue` · `ci_pasos.sh` | identidad: test 187 · webTest 234 · integrationTest 329 · barrido 3, 0 fallos, cobertura y spotless OK. Auditoría: BUILD SUCCESSFUL — 66 · 82 · 81 · barrido 2 (contract/saga sin clases), 0 fallos, cobertura y spotless OK. `ci_pasos.sh`: 15/15 `exit=0`, **FALLOS: ninguno** · `evidencia/h6-regresion-nube.txt`, `evidencia/h6-ci-pasos.txt` |

### Matriz de la prueba de contrato (`StepUpV2ContratoConsumidoresTest`)

| Caso | Nivel | Consumidor | Resultado observado |
|---|---|---|---|
| `AUTORIZAR_ENTREGA` y `EMITIR_DESEMBOLSO` de su entrega por 1500.00 BOB | correcto | entregas | acepta |
| `APROBAR_RETIRO` y `RECHAZAR_RETIRO` de su orden por 250.75 USD | correcto | núcleo | acepta |
| Neto `0.00`; firmado `1500.00` vs leído `1500.0` | límite | entregas | acepta (compara con `compareTo`) |
| Otro usuario · otro recurso · **1500.01** · USD · otro acto | inválido | entregas | rechaza los 5; la buena sigue valiendo |
| Evidencia de entregas en núcleo, y de núcleo en entregas | inválido | ambos | rechaza |
| Reusada: mismo `jti` dos veces (almacén del consumidor = `Set` con contrato `ON CONFLICT DO NOTHING`); mismo desafío verificado dos veces | inválido | entregas / identidad | 2.º consumo `false`; 2.ª verificación `ErrorDeNegocio` |
| Vencida (vigencia 1 s, espera por condición `now > exp`) | inválido | entregas | rechaza |
| Sin factor enrolado (`AP-CU04-06`); código errado | inválido | identidad | no hay desafío / no hay evidencia |
| Evidencia v1 (sin atadura) | inválido | ambos | rechaza (falla cerrado, como pide B-56) |
| Firmada con otra clave | inválido | entregas | no decodifica |

## A medias

Ninguna. (H7.S2.M1 estuvo A MEDIAS en el relevo c por `ci_pasos.sh` 14/15; el relevo d la cerró: catálogo regenerado,
`ci_pasos.sh` 15/15 y regresión de identidad verde — ver «Completado (H7, relevo d)».)

Nota para quien retome (de la parada anterior, sigue vigente): en TEST hay que cargar `IDENTIDAD_STEP_UP_V1_HASTA` en
Coolify ANTES de promover esta rama; sin ella identidad no arranca (es justamente lo que pide B7). Hoy TEST corre con el
valor por omisión porque el compose nunca la declaraba. B5 eligió `INICIO_SESION` del catálogo existente: es una
ambigüedad a confirmar con el dueño de auditoría o con Pablo (ver Decisiones).

## Pendiente

- H6.S2.M2 — **DESCARTADO** (sesión de nube EJEC-13, 2026-12-02). El pedido decía «el tercer bajo de REV-13 que no sea B6». La 2.ª pasada de REV-13 tiene exactamente tres bajos: B5, B6 y B7 (`INFORME.md` §6.7); los de la 1.ª pasada (B1–B4) se cerraron en H3/H4. No existe un tercer bajo distinto de B6. B6 es del contrato de EJEC-10 (`servicios/entregas`, `step-up-jwt.md:74`: la anulación se ata a la entrega, no a la orden) y el lote lo excluye. Supuesto registrado; confirmar con Pablo si se refería a otra cosa.


**PARADA ordenada por el usuario (vía orquestadora, 2026-12-02).** REV-13 dio PASS sobre `0acace0b` (2.ª pasada:
0 B, 0 A, 0 M, 3 Bj; `docs/trabajo/2026-12-02-rev13-stepup-v2/INFORME.md` @ `fb0507c4`). Los tres bajos quedan SIN
empezar, por orden de parada:

| ID | Estado | Qué falta exactamente | Qué lo destraba / de quién depende |
|---|---|---|---|
| REV-13 B5 | HECHO en H6.S2.M1 (ver Completado) | En `comun.bitacora_evento` la emisión se registra como `ACTUALIZACION` de `usuario_interno` (el dato correcto está en `valor_nuevo.carga.accion = STEP_UP_EMITIDO`). Falta una acción de catálogo propia. | Decisión del dueño de `auditoria` (`ConsumidorDeCambiosDeAccesoKafka.accionDe` y el catálogo `ck_bitacora_evento_accion`); fuera de `servicios/identidad`. |
| REV-13 B6 | TODO | La evidencia de `ANULAR_DESEMBOLSO` se ata a la entrega y al monto de la orden, no a la orden: dentro de su vigencia (≤ 5 min, un solo uso) sirve para anular otra orden de la misma entrega (reproducido por REV-13 contra entregas real). | Decisión del dueño del contrato (EJEC-10): `recurso` = id de la orden, o un claim `orden`. En identidad solo cambiaría la tabla de actos y sus tests. Relacionado con A8. |
| REV-13 B7 | HECHO en H6.S1.M1/M2 (ver Completado) | Javadoc de `EvidenciaDeStepUpJwt` y runbook `docs/operacion/step-up-gobierno-identidad.md` dicen «obligatoria: vacía no arranca», pero con la variable AUSENTE el placeholder cae en `2026-12-15T00:00:00Z` y el servicio arranca. | Elegir una: quitar el valor por omisión de `application.yml` (`${IDENTIDAD_STEP_UP_V1_HASTA}`, exige la variable en todos los entornos y en los tests de arranque) o corregir los dos textos para decir que hay valor de partida. Decide Pablo (P-18). |

## Evidencia

- `evidencia/h1-dirigidos.txt` — tests dirigidos (unit + web), con la lista de casos.
- `evidencia/h1-regresion-identidad.txt` — regresión completa de identidad, conteos JUnit por suite.
- `evidencia/h1-ci-pasos.txt` — `ci_pasos.sh` completo.

```text
$ ./gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue
BUILD SUCCESSFUL in 1m 51s
test: clases=23 tests=172 skipped=0 failures=0 errors=0
webTest: clases=36 tests=231 skipped=0 failures=0 errors=0
integrationTest: clases=66 tests=324 skipped=0 failures=0 errors=0

$ bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh
... (15 pasos, todos exit=0)
FALLOS: ninguno
```

Entorno local de la corrida (contenedor de la sesión): PostgreSQL 16 en `127.0.0.1:5433` con `sql/aplicar.sql`
aplicado (exit 0) para `generateJooq`, y `dockerd` levantado para Testcontainers de `integrationTest`. Datos
sintéticos (UUID aleatorios, montos inventados para prueba); ningún dato de persona.

### Regla 91.6 (dinero) — cómo aplica a este cambio
`identidad` **no** genera asientos ni mueve fondos: firma una prueba de MFA atada a un monto que el consumidor lee de
su mayor. Por eso: (1) asientos — no aplica, ninguno; (2) idempotencia — el desafío es de un solo uso y cada
evidencia tiene `jti` nuevo (`jtiNuevoPorEvidencia`, `reusada`); el consumo único del `jti` es del consumidor (contrato);
(3) cuadre — no aplica; (4) reversa — no aplica; (5) redondeo — **no hay redondeo**: el monto viaja como cadena
exacta con dos decimales y un valor con 1 o 3 decimales se rechaza (`valoresMalFormados`), nunca se redondea.

### Regla 90.6 (seguridad)
- Amenaza: (a) reuso de una evidencia para otro acto/recurso/monto o en otro servicio; (b) atadura a medias leída
  como v1; (c) vigencia larga por configuración; (d) el mismo MFA usado en núcleo y en el gobierno de identidad.
- Control: (a) `EmisorDeAcceso.emitirEvidencia` + `AtaduraDeEvidencia` (audiencia por acto); (b) `AtaduraDeEvidencia.de`
  todo-o-nada; (c) guarda en el constructor de `CU04StepUp`; (d) `EvidenciaDeStepUpJwt` (identidad) rechaza `acto`.
- Tests: matriz de arriba + `EvidenciaDeStepUpJwtTest.invalidas` + `SesionesStepUpWebTest` (401 sin sesión, 403 otro rol).
- Riesgo residual: ver abajo.
- La evidencia nunca se loguea; ninguna línea nueva escribe el JWT, el monto ni el recurso en bitácora.

## No cubierto

- **H6 (nube 2026-12-02).** B5 se probó así: la clasificación, con `ConsumidorDeCambiosDeAccesoTest.emisionDeStepUp`
  (método estático `leer`), y que `INICIO_SESION` exista en `ck_bitacora_evento_accion`, leyendo el DDL. No se
  ejercitó el `@KafkaListener` de auditoría levantado por Spring insertando esa fila en `comun.bitacora_evento` de
  una base real (es lo mismo que REV-13 dejó como no cubierto en §6.8). B7 se probó con el contexto Spring real
  sin la variable (`ArranqueSinV1HastaTest`), no levantando el `bootJar` ni el contenedor de Coolify.

- **R10-15, portal**: el backoffice todavía manda la v1 a los actos de gobierno; funciona hasta `v1-hasta`
  (2026-12-15). Desde esa fecha, si el portal no pide la v2 (`audiencia: aportaya-identidad`, su `acto` y su
  `recurso`), los actos de gobierno se rechazan (falla cerrado). Las pruebas de integración existentes usan dobles
  del puerto; el único camino v1 de punta a punta es el de convivencia.
- **Test intermitente** (`CU01VerificacionCorreoTest.recorridoCompleto`, `TEST_BUG` preexistente): falló una vez en la
  regresión de H2 (`evidencia/h2-regresion-flaky-cu01.log.txt`); corregido en H4 con la causa demostrada.

- **Consumidores reales**: la prueba de contrato usa una copia del código de EJEC-10 @ `ced6d9ea`; si EJEC-10 cambia
  su verificador en revisión, la copia queda vieja (está marcada con el SHA). No se ejercitó entregas/núcleo
  arrancados, ni el JWKS servido por HTTP, ni el consumo del `jti` en sus tablas reales.
- **Prueba de caída del dependido / traza con `correlationId`** (regla 98.8): no aplica a la emisión (identidad no
  llama a nadie; los consumidores validan offline con el JWKS). No se ejercitó.
- **Front (portal de backoffice)**: todavía no manda los campos v2; nada se cambió ahí (fuera de alcance).
- El `Idempotency-Key` de `POST /sesiones/desafios` sigue sin efecto (comportamiento previo, no tocado).

## Desvíos del plan

- **H6.S3.M1 (nube 2026-12-02).** La primera corrida del DoD tal como estaba escrito dio rojo **solo** en
  `:servicios:auditoria:jacocoTestCoverageVerification` (líneas 0,41 contra 0,89 y ramas 0,40 contra 0,70); los tests en sí
  quedaron 0 fallos. Clasificación: `TEST_BUG` del comando de réplica, no `PRODUCT_BUG`. Causa demostrada:
  `buildSrc/src/main/kotlin/aportaya.base.gradle.kts:362-364`, la verificación depende solo de `test` y mide con los `.exec`
  que existan. El comando no incluía `webTest`/`integrationTest` de auditoría, que CI corre antes de la cobertura
  (`ci.yml:822-843`). Con esa secuencia, sin tocar umbrales ni pruebas, da BUILD SUCCESSFUL. Las dos salidas están en
  `evidencia/h6-regresion-nube.txt`.

0. **H4 · B4 sin tocar `sql/`**: la orquestadora autorizó `sql/` solo si hacía falta; se usó el equivalente existente
   (outbox `identidad.evento_dominio` + consumidor de auditoría ya suscripto a `usuario_interno_*`).

1. **Reformateo de `CU135QuitarPermisoRolRealTest.java`** (1 línea, solo formato, por `spotlessApply`): no estaba en
   el plan. Es una violación **preexistente** en la base que hace fallar `spotlessJavaCheck` → `check` de identidad
   (reproducido: con el archivo original, `BUILD FAILED … had format violations`). Se mantuvo para que la regresión
   pase; está dentro de `servicios/identidad/**`.
2. **Archivos generados fuera de `servicios/identidad`**: `postman/coleccion|humo/identidad*.json`,
   `servicios/auditoria/.../catalogo-operaciones.json` y `apps/backoffice/.../operaciones.json` cambiaron **solo por
   los generadores** (`generar_postman.py`, `generar_catalogo_operaciones.py`) a partir del OpenAPI de identidad; el CI
   exige que no diverjan. Ninguno se editó a mano.
3. **`docs/CasosDeUso/CU-04 …md`** (doc propio de identidad en la bóveda): un error y un criterio nuevos; el gate
   `verificar_criterios.py` exige que cada criterio tenga su prueba → se agregó `CU04StepUpAtadoTest`.

## Riesgos residuales y deuda

- REV-13 B2 y B4: cerrados en H4.
- **Rastro de emisión (B4)**: verificado hasta `identidad.evento_dominio` con base real; el paso
  `auditoria` → `bitacora_evento` no se ejercitó (otro servicio): solo se comprobó que el tema cumple su patrón de
  suscripción. La evidencia de un PARTICIPANTE (RETIRO/CAMBIO_CUENTA) no deja este rastro (su consumo lo registra
  núcleo).

- **Desafíos en memoria** (heredado, ya anotado en `CU04StepUp`): con más de una réplica de identidad, un desafío
  abierto en A no se verifica en B. El "un solo uso" del desafío vale por réplica; el del `jti`, en cada consumidor.
- **No hay registro de evidencias emitidas en identidad** (A1): no se puede auditar desde identidad qué evidencia v2
  se emitió para qué acto. Agregarlo exige tabla en `sql/` (fuera de alcance). Ver ambigüedad A1.
- La v1 `ADMIN` (`aud=aportaya-nucleo-financiero`, sin acto) se sigue aceptando en el gobierno de identidad hasta la
  fecha configurada (A6, runbook); ya no sirve en núcleo ni en entregas. El portal tiene que migrar a la v2 de
  identidad antes de esa fecha.

## Decisiones y ambigüedades

- **Tercer bajo de REV-13 (pedido de la sesión de nube 2026-12-02).** El pedido decía «el tercer bajo de REV-13 que no
  sea B6». La 2.ª pasada tiene B5, B6 y B7, y B1–B4 de la 1.ª ya estaban cerrados. Supuesto: no queda ninguno en el
  alcance de identidad, así que H6.S2.M2 quedó `DESCARTADO`. Confirmar con Pablo o con la orquestadora si se refería a
  otro hallazgo (por ejemplo, a una nota de §6.8).

| # | Decisión / supuesto | A quién confirmar |
|---|---|---|
| A1 | "Registro anti-replay": identidad garantiza desafío de un solo uso y `jti` nuevo; el consumo único del `jti` queda en cada consumidor, como dice el contrato. Sin tabla nueva en identidad. | Orquestadora / Pablo |
| A2 | Monto con exactamente dos decimales, sin signo, ≤ 12 dígitos enteros (`DECIMAL(14,2)`); neto `0.00` admitido. | Dueño de entregas (EJEC-10) |
| A3 | Acto↔audiencia fijo según la tabla del §v2; la atadura exige `proposito=ADMIN`. | Dueño del contrato |
| A4 | Vigencia de la evidencia acotada a `(0, PT5M]` al arrancar; se mantiene la misma clave de configuración. | — |
| A6 | R10-15 · convivencia de la v1 en los actos de gobierno; la fecha es configuración (`IDENTIDAD_STEP_UP_V1_HASTA`, valor de partida 2026-12-15T00:00:00Z) y la decide Pablo (P-18). | Pablo |
| A7 | R10-15 · las altas (CREAR_ROL, CREAR_USUARIO_INTERNO, REGISTRAR_CUENTA_DE_SERVICIO) se atan solo al acto: no hay recurso previo. ASIGNAR_ROL se ata al operador destinatario. | Orquestadora |
| A8 | R10-22 · el aviso de la orquestadora decía «recurso = ordenId» para ANULAR_DESEMBOLSO; el contrato (`step-up-jwt.md:74`) y el código de EJEC-10 (`CU28AnularOrden.java:95-102`) usan la ENTREGA como recurso y el monto de la orden. Se siguió el contrato. | Orquestadora / EJEC-10 |
| A5 | El estado del §v2 en `step-up-jwt.md` sigue diciendo "PROPUESTA … identidad todavía emite v1": el doc vive en la rama de EJEC-10 y no se tocó. Tras integrar ambas ramas, su dueño debería pasarlo a "implementado en identidad 1.1.0". | Orquestadora |

### Observaciones sobre el contrato de EJEC-10 (reportadas, no corregidas)

- No encontré defectos que rompan la interoperabilidad: los dos verificadores aceptan exactamente lo que identidad
  emite y rechazan toda la matriz negativa.
- El §v2 no fija el **formato** del `monto` (los consumidores comparan con `BigDecimal.compareTo`, así que `1500.0`
  y `1500.00` son iguales); identidad lo fija en dos decimales. Conviene escribirlo en el contrato.
- El §v2 no dice que **el gobierno de identidad** deba rechazar una evidencia atada; sin eso el reuso cruzado seguía
  abierto del lado de identidad (R10-15). Quedó cerrado acá (H1.S1.M4 y H2): identidad tiene su propia audiencia
  `aportaya-identidad` y sus actos; conviene agregarlo al contrato.
- `entregas` toma su audiencia de `aportaya.step-up.audiencia` (por omisión `aportaya-entregas`): una mala
  configuración que la iguale a la de núcleo reabriría el reuso entre esos dos servicios. Sugerencia: fijarla como
  constante, igual que núcleo.

## Cierre de procesos

PostgreSQL local (5433) y `dockerd` levantados para la sesión se detienen al cerrar (ver mensaje de cierre).
Sesión de nube 2026-12-02: PostgreSQL 16 (5433, datos en `/var/lib/pg16e13`) y `dockerd` se detuvieron al cerrar; ningún Gradle quedó corriendo (`--no-daemon`).
Relevo c (nube 2026-12-02): PostgreSQL 16 (5433, datos en `/var/lib/pg16e13c`) y `dockerd` levantados para jOOQ y
Testcontainers; se detienen al cerrar.
Relevo d (nube 2026-12-02): PostgreSQL 16 (5433, datos en `/var/lib/pg16e13d`) y `dockerd` levantados para jOOQ y
Testcontainers; se detienen al cerrar. Gradle con `--no-daemon`.

## Nota sobre el candado `blocker_gate.py` (regla 65)

Al cerrar, el candado marca 15 microtareas `EN CURSO` en `docs/trabajo/2026-12-01-mvp-ciclo-central/PLAN.md`
(H2.S1.M1, M3, M5, …). Ese plan es de la **orquestadora** y lo actualizan otras sesiones: está fuera del alcance de
EJEC-13 y no se editó, para no pisar su estado. El plan de EJEC-13 no tiene ninguna microtarea `BLOQUEADO` ni
`EN CURSO`. Su única dependencia externa, los verificadores de EJEC-10, quedó cerrada contra un doble declarado y
probada en los tres niveles (§ Matriz de la prueba de contrato).
