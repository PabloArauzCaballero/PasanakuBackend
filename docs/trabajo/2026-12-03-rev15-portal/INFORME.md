# VEREDICTO REV-15: **FAIL** — 1 alta, 1 media, 6 bajas

> Revisión independiente de `origin/claude/mvp-ejec15-portal-stepup-v2` @ `51ae83386` contra
> `origin/claude/nice-mayer-29szbv` @ `4108b8530` (base común `8a1a6ba4f`). Revisora: REV-15, que no escribió el código.
> Fecha: 2026-12-03. Evidencia en [`evidencia/`](./evidencia/). No se tocó la rama revisada ni código de producción.

## Resumen

| # | Sev. | Hallazgo | Dónde |
|---|---|---|---|
| A1 | **ALTA** | `yarn lint` del backoffice **en rojo** en la punta de la rama: `menu.ts` tiene 207 líneas (tope 200 de `verificar_frontend.py`). Lo introdujo `c13566c72` (H5.S1.M6), después de la última corrida de lint registrada; el REPORTE da lint por verde y `relevo-e-gates.txt` no incluye lint. | `apps/backoffice/src/app/nucleo/menu.ts` (diff +9/−2 en líneas 94–104) |
| M1 | **MEDIA** | Mesa de entrega: tras un rechazo de la firma (p. ej. 422 AP-CU22-14 porque el neto cambió en el servidor), `ConsultaDeEntrega` **no vuelve a leer la entrega**: la segunda revisión muestra el neto viejo en la confirmación y vuelve a firmar sobre él → rechazo en bucle con el mensaje «el código no sirve». El dinero no se mueve mal (el servidor compara la atadura), pero la pantalla presenta un importe que ya no es el del servidor (regla 91 / 98.4.2) y deja a la operadora sin salida salvo reescribir el id. **Reproducido**. | `operacion/entregas/dominio/consulta-de-entrega.ts:20` (`if (actual?.entregaId === entregaId) return actual`) · `paso-autorizacion.ts:101-111` · `paso-orden.ts:147-160`; `EnvioDeMesa.alFallarFirmado` no invalida la consulta |
| B1 | baja | Retiro y mesa no bloquean desenlace/motivo/entrega mientras hay evidencia pendiente de un envío sin respuesta (P-25 sí lo hace con `firma.conEvidencia()`). Cambiar el desenlace o la entrega reusa una evidencia atada a otro acto/recurso → el servidor la rechaza (AP-CU11-07 / AP-CU22-14). Seguro, pero incoherente y confuso. | `retiros/pantalla-de-aprobacion-de-retiro.ts:66-79` · `entregas/paso-autorizacion.ts:93-98` (`escribir` llama `consulta.olvidar()` pero no `firma.limpiar()`) |
| B2 | baja | Rama **48 commits atrás** de nice-mayer: identidad ya es **1.2.0** y su enum **ya trae `VERIFICAR_CUENTA_DESTINO`** (`aportaya-entregas`, recurso, sin monto; commit `795068619`, merge `2bad446c6`). `ACTOS_PENDIENTES_DE_IDENTIDAD` y la línea de «No cubierto» («identidad real lo rechazaría») están vencidos; hay que sincronizar, regenerar el cliente y mover el acto a la tabla real. | `sistemas/dominio/paso-de-seguridad-v2.ts:69-80` · REPORTE §No cubierto |
| B3 | baja | AP-CU04-12 (atadura fuera de contrato o distinta) se manda al campo del código: el mensaje culpa al código cuando la causa son los datos atados. | `entregas/dominio/envio-de-mesa.ts:31` |
| B4 | baja | `paso-orden` sigue exigiendo la casilla `saldoRetenido` y le manda AP-CU28-04, cuando el contrato lo declara `deprecated` e **ignorado** desde 2.3.0 (el servidor decide desde el fondeo). La UI bloquea por un dato que el servidor no usa. | `entregas/paso-orden.ts:62,130,151,167` |
| B5 | baja | Los dobles citan entregas 2.5/2.9.1 y núcleo 1.7.0; EJEC-10 ya publica entregas **2.10.0** y núcleo **1.8.0** (el cambio de 2.10.0 es solo `montoAcreditado` en la respuesta del proveedor: sin impacto). El fixture `vista()` omite 10 campos `required` de `VistaDeEntrega`: el doble no es una respuesta válida del contrato. | `entregas/mesa.apoyo.ts:26` |
| B6 | baja | P-12 (`H5.S1.M2`) está bien no cerrado, pero el rótulo es impreciso: no falta una decisión de negocio sino **contrato** de EJEC-14 (no hay lectura del expediente/descargo) más la deuda R14-03 (sin step-up). Ver §3. | REPORTE §Pendiente |

## 1. Diff contra nice-mayer (step-up v2, UI, estados, a11y, privacidad)

- **Actos de gobierno**: `AUDIENCIA_SIN_MONTO` coincide 1:1 con `ActoDeGobierno.java` (19 actos, `aud=aportaya-identidad`); las 3 altas sin recurso coinciden con `conRecurso=false`. Muestreo de recurso firmado vs lo que compara identidad: `ASIGNAR_ROL`→usuario (`GobiernoDeAccesos.java:100` `pedido.operador()`), `REVOCAR_ASIGNACION`→asignación (`:161`), `REVELAR_DATO_DE_PARTICIPANTE`→usuario (`CU134ConsultarParticipante.java:146`), `DECIDIR/RESOLVER/LIBERAR_*_MEDIDA`→expediente (`CU134GestionarMedida.java:182,235`, `CU134LiberarEntrega.java:51`), `ACTUALIZAR/DESBLOQUEAR_USUARIO_INTERNO`, `DAR_DE_BAJA_OPERADOR`→usuario. Correcto.
- **Dinero**: retiro firma `APROBAR_RETIRO`/`RECHAZAR_RETIRO` + orden + **solicitado** (núcleo: «`monto`/`moneda` (lo solicitado)»); mesa firma entrega + **neto** leído del servidor; P-25 firma la cuenta sin monto con `aportaya-entregas` (coincide con identidad 1.2.0). Monto validado `^\d{1,12}\.\d{2}$` antes de gastar un desafío.
- **La UI no es la barrera**: el permiso solo cambia avisos (`puedeDecidir`, «Autorizar es de quien tiene el permiso»); los formularios siguen enviando y el 403 del servidor se traduce. Correcto (regla 95.6.1).
- **Estados**: `ap-entrega-a-firmar` cubre cargando/hallada/404/503/error; P-25 cubre sin conexión, sin confirmar, rechazado, éxito y «ya estaba registrada». Falta el refresco tras rechazo (M1).
- **Doble envío / idempotencia**: botón bloqueado en vuelo; evidencia reusada tras respuesta perdida con la misma clave por contenido. Correcto, salvo B1.
- **Privacidad**: sin `console.*`, `localStorage`, `innerHTML` ni datos en query en el diff; ids uuid en la ruta (igual que el contrato). El código TOTP solo vive en una señal.
- **Accesibilidad**: `test:a11y` 105/105 (axe); el error de código va junto a su campo.

## 2. Dobles de entregas vs `entregas.yaml` 2.10.0 (`origin/claude/mvp-ejec10-entregas-stepup`)

| Doble del portal | Contrato 2.10.0 | Diferencia |
|---|---|---|
| `VistaDeEntregaParaFirmar` {entregaId, estado: string, neto: Dinero, moneda, puedoAutorizar, puedoEmitir} | `VistaDeEntrega` (16 `required` + 5 opcionales) | Subconjunto compatible. `estado` es `string` vs `EstadoDeEntrega` (más laxo). `neto.monto` del contrato admite signo y >12 enteros (`^-?\d+\.\d{2}$`); el portal lo rechaza localmente (correcto). Fixture incompleto (B5). |
| `GET /entregas/{id}` 404 → `noEsta`, 503 → `noDisponible` | 404 AP-CU22-16, 503 AP-CU22-20, 403, 401 | Igual. 403 cae en `error` genérico (aceptable). |
| `POST /entregas/{id}/autorizacion` cuerpo `{ evidenciaMfa }`, sin Idempotency-Key | `EntradaAutorizacionEntrega {evidenciaMfa?}`, sin clave declarada | Igual. |
| `EntradaOrdenDesembolso & { evidenciaMfa? }` + `saldoRetenido` | `evidenciaMfa` presente; `saldoRetenido` deprecated/ignorado | Igual en forma; B4 en semántica. |
| Códigos de mesa: AP-CU22-13/14, AP-CU28-10/11 → código; AP-CU22-22/AP-CU28-14 → aviso | mismos códigos | Igual. AP-CU28-09 (409 orden viva) y AP-CU22-04 sin campo: caen al texto del catálogo. |
| `EntradaVerificacionOperador {decision, motivo, evidenciaMfa?}` · motivo 10..300 | igual (`required: [decision, motivo]`) | Igual. |
| `SalidaVerificacionOperador {cuentaId, verificacionId, estado, disponibleDesde?: string\|null, esNueva}` | igual | Igual. |
| AP-CU18-04/08/09/10/11/12/13/14/15/16 | 404/422/403/409 con esos códigos | Todos mapeados. |
| Retiro `EntradaAprobacionRetiro & {evidenciaMfa?}` | núcleo 1.8.0: `{desenlace, motivo?, evidenciaMfa?}`; AP-CU11-02/07/17 | Igual. |

Cambio 2.9.1 → 2.10.0 (`e683600dd`): solo `EntradaRespuestaDesembolso.montoAcreditado` (operación retirada, 410). No afecta al portal.

## 3. P-12: ¿el contrato de garantía integrado expone la lectura del descargo?

**No.** `garantia.yaml` 1.3.1 en nice-mayer publica `POST /incumplimientos`, `POST /incumplimientos/{expedienteId}/descargo` y
`POST /incumplimientos/{expedienteId}/descargo/resolucion` (P-12, permiso `INCUMPLIMIENTO_RESOLVER`), pero **ninguna
operación `get`** sobre expediente ni descargo; `IncumplimientosController.java` tampoco tiene `@GetMapping`. Las otras
menciones de «descargo» (identidad CU-134 medidas, organizador CU-93, cumplimiento) son de otros expedientes. El propio
REPORTE de EJEC-14 lo deja como deuda (R14-03 step-up, «no existe pantalla/operación del backoffice que llame
`resolverDescargo`»). Conclusión: el bloqueo es real; no se marca hallazgo contra EJEC-15. Solo B6 sobre el rótulo: lo que
falta es contrato (GET del expediente) y decidir si la resolución exige step-up — a confirmar con coordinadora/EJEC-14.

## 4. Gates corridos por REV-15 (worktree en `51ae83386`)

| Gate | Resultado | Evidencia |
|---|---|---|
| `yarn lint` (turbo, `--continue`) | **FAIL** backoffice (`menu.ts (207)`); movil y diseno-flutter `dart: command not found` (ENVIRONMENT, fuera del diff); el resto «TODO OK» | `evidencia/lint-backoffice.txt` |
| `yarn test:front` (`--concurrency=1`) | backoffice **1545/1545** (211 archivos); ui 233, web 74, tokens, simulado, dominio-cliente, tutoriales verdes; flutter 127 ENVIRONMENT | `evidencia/test-front.txt` |
| `yarn test:a11y` (backoffice) | **105/105** | `evidencia/test-a11y.txt` |
| E2E dirigidos (mesa, retiro, P-25) | **12/12** | `evidencia/e2e-dirigidos.txt` |
| E2E de gobierno que usan `ap-dialogo-de-acto` (no corridos por EJEC-15): visual-personal-y-accesos, visual-roles-y-cuentas-de-servicio, catalogo-gobierno, visual-participantes, caso-de-cumplimiento, f2-posiciones-y-roles | **127/127** | `evidencia/e2e-gobierno.txt` |
| `ci_pasos.sh` (ejec5) | 15/15, «FALLOS: ninguno» | `evidencia/ci-pasos.txt` |
| Reproducción M1 (spec temporal, borrado tras correr) | FAIL esperado: 0 GET en la segunda revisión, neto mostrado `Bs 1.180,00` (el servidor ya tenía otro) | `evidencia/repro-m1-neto-cacheado.txt` (+ el spec) |

Entorno: yarn 4.18.0 desde el registro npm (corepack no llega a `repo.yarnpkg.com`); clientes con
`./gradlew generateOpenApiClients` (exit 0) y `@aportaya/tokens build`. Los efectos colaterales en archivos versionados
(clientes Dart, ejemplos de simulado, capturas viejas) se revirtieron en el worktree.

## No cubierto

- Integración real con entregas/núcleo/identidad corriendo (todo contra dobles o Prism), cross-browser, lector de pantalla.
- No se inspeccionaron las 42+ capturas de EJEC-15; solo se corrieron los E2E que las producen.
- `e2e-real/` y el resto de los E2E del backoffice.

## Para pasar a PASS

1. A1: bajar `menu.ts` a ≤ 200 líneas (p. ej. extraer el grupo de Cumplimiento) y re-correr `yarn lint`.
2. M1: invalidar la consulta (`consulta.olvidar()`) ante cualquier rechazo firmado y volver a leer la entrega antes de confirmar; test de regresión con neto cambiado.
3. Recomendado: sincronizar con nice-mayer (identidad 1.2.0) y resolver B1–B5.
