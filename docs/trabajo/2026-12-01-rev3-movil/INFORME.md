# Informe REV-3 — revisión estricta de EJEC-3 (app móvil, ciclo central)

> **VEREDICTO GLOBAL: FAIL — no mergeable tal como está.** 1 Bloqueante · 7 Altas (6 nuevas + 1 heredada abierta) · 10 Medias · 8 Bajas (26 hallazgos R3).
> Gates estáticos y suites en verde (reproducidos); el dinero en el envío está bien (sin doble, sin monto en URL, botón bloqueado, misma Idempotency-Key al reintentar). Lo que falla es **qué afirma la app cuando le falta un dato** (inventa Bs 0,00, «ya pagaste», «lista para recibir», «no tenés cuenta») y que **contra el backend real no se puede pagar la cuota**.

- Fecha: 2026-12-02 · Revisada: `claude/mvp-ejec3-movil-ciclo` @ `90a39346` contra `origin/dev`
- Revisora: sesión REV-3 (orquestadora `session_01979NUjuGtxGjtpR6w8PLXu`). Sin cambios de código de producto.
- Cómo: Flutter 3.44.8 / Dart 3.12.2 instalado desde storage.googleapis.com; tokens + clientes OpenAPI + build_runner
  generados; gates corridos; app compilada como Flutter web (`--profile`) y recorrida en **un** Chromium
  (Playwright) contra el simulado del repo + **doble de red declarado** (`evidencia/arnes/doble.js`, regla 65:
  respuestas sintéticas con la forma de los contratos y de los contratos propuestos; el caso «real404» replica la
  respuesta del backend real registrada por EJEC-3). **147 capturas miradas** en 360/390/768/1280, claro/oscuro,
  con carga/vacío/error, más texto al 200 %.
- Peldaño de esta revisión: `VERIFIED` contra doble para lo observado en la app web; contra el **stack real: BLOCKED**
  (ver ítem 3b).

## Veredicto por ítem del encargo

| # | Ítem | Veredicto | Evidencia |
|---|---|---|---|
| 1 | Diff dentro de alcance (`apps/movil`, `clientes/dart`, su carpeta) | **PASS** (con nota R3-24) | `git diff --name-only origin/dev...HEAD`: 97 docs propios, 60 `apps/movil/lib`, 12 `apps/movil/test`, 1 `integration_test`, 7 barriles de `clientes/dart`. Tras `./gradlew generateOpenApiClients` el árbol queda limpio: los barriles commiteados son **salida exacta** del generador. |
| 2 | `dart analyze --fatal-infos` | **PASS** | `No issues found!` EXIT=0 (tras generar; sin generar: 3322 issues — dependencia de artefactos ignorados, no defecto de la rama) — `evidencia/gates.txt` |
| 2 | `dart format --set-exit-if-changed` | **PASS** | `Formatted 726 files (0 changed)` EXIT=0 |
| 2 | `verificar_frontend.py movil` | **PASS** | `TODO OK` EXIT=0 |
| 2 | `test:front` | **PASS** | `02:43 +1015: All tests passed!` EXIT=0 (además `test:a11y` +6 y `ejec3_capturas_test` +70 en verde) |
| 3 | App web contra el mock + ≥25 capturas miradas | **PASS (ejecutado) / FAIL (lo observado)** | 147 PNG en `evidencia/capturas/`; hallazgos R3-02, 03, 05, 08, 11–16, 20–23 salen de mirarlas |
| 3b | Stack real (`ciclo_central_stack.sh`, rama ejec5) | **BLOCKED** | `dockerd` no estaba corriendo; se arrancó y responde (`Server Version: 29.9.3`), pero levantar 15 servicios + gateway desde el script de **otra rama** (bootJar con jOOQ contra base viva) excede esta revisión. Se verificó estáticamente lo que el real aportaba: `aportes.yaml` solo tiene `/aportes/obligaciones/{id}/pagos` (l.68), `…/pago-con-saldo` (l.107) y `/participantes/{id}/estado` (l.363); `entregas.yaml` no tiene `/entregas/mi-cobro`. Esas rutas responden 404 en el real (EJEC-3, `paso6-cobrar-real`). Se simuló ese 404 (nivel inválido) junto a correcto/límite. **No cubierto:** aceptación real de `fechaDeInicio` con hora (R3-09) y de la auto-verificación (R3-04). |
| 4 | Dinero: sin double, con moneda, nada en URL, botón bloqueado, Idempotency-Key estable | **FAIL parcial** | PASS: `grep double/toDouble/num.parse` en el diff = 0 usos de código; `multiplicarMonto` en centavos; ruta `/pasanaku/obligaciones/:id/aportar` sin `?monto`; doble toque = 1 POST (pago y crear grupo); 503 → reintento con la **misma** clave `7c4c6fad-…`. FAIL: **importe y moneda inventados** cuando falta el campo (R3-02); resumen de crear grupo promete el bruto como cobro (R3-10). |
| 5 | «Cobrar mi turno»: cuenta destino con enfriamiento, líneas de la entrega, estados, enmascarado | **FAIL parcial** | PASS: `•••• 4821`, «Espera de seguridad» + «Va a poder recibir desde 3 dic 2026», pozo / cada descuento / neto, vacío («Cuando llegue el turno 4…»), error con referencia, esqueleto. FAIL: «Lista para recibir» sin dato (R3-03), auto-verificación (R3-04), «no tenés cuenta» sin saberlo (R3-05), 404 genérico (R3-18), neto inventado (R3-02). |
| 6 | Cuatro estados y errores accionables; errores del servidor al campo | **FAIL parcial** | PASS: AP-CU20-07 al campo con topes, datos conservados (`crear-grupo-422-medio-390-light.png`); AP-CU18-01 al titular (tests EJEC-3). FAIL: 422/403 con «Volver a intentar» (R3-12); error no vinculado accesiblemente (R3-11); billetera sin feedback (R3-15); timeout como «sin conexión» (R3-23). |
| 7 | a11y: nombres, contraste, objetivos ≥48, texto 200 % | **FAIL parcial** | Contraste medido ≥4,5:1 en CTA claro (4,62), oscuro (7,08), chip espera (4,62/6,75). Texto 200 % legible en aportar y cobrar. FAIL: UX-M-06 sigue (R3-19), fecha sin nombres de campo y 40×40 (R3-20), verbosidad (R3-21). |
| 8 | Ningún «sorteo» en lo tocado | **FAIL** | R3-06: textos nuevos con «sorteo» en `textos_primera_cuota.dart:8-9` y `errores_catalogados.dart:65-69`; «Definir el orden de cobro» abre la pantalla de sorteo. |
| 9 | Palabras del reporte vs evidencia | **FAIL** | R3-07. |

## Hallazgos

Severidad: **Bloqueante** impide un paso del ciclo o induce error de dinero · **Alta** viola regla 91/90/95/30 o WCAG AA dentro del ciclo · **Media** fricción, inconsistencia o riesgo acotado · **Baja** pulido/proceso.
Rutas de archivo en la rama revisada (`origin/claude/mvp-ejec3-movil-ciclo`). Capturas en `evidencia/capturas/`.

### R3-01 — Bloqueante — Contra el backend real sigue sin haber forma de pagar la cuota (UX-M-01 abierto)
- **Dónde:** `apps/movil/lib/pantallas/pasanaku/aporte/dominio/obligaciones_por_api.dart:30-41` (rutas propuestas), `acciones_de_saldo.dart:29-41`, `pantalla_aportar.dart`.
- **Captura:** `aportar-real404-{360,390,768,1280}-{light,dark}.png`, `detalle-curso-real404-390-*.png`, `billetera-aportar-tap-real404-390-light.png`.
- **Qué pasa:** las lecturas que usa la app (`GET /aportes/obligaciones/{id}`, `…/participantes/{id}/obligaciones-abiertas`) no existen en `aportes.yaml`; con el 404 real la pantalla dice «no te dejamos pagar a ciegas» y apaga el botón; el detalle y «mi aporte» muestran «Pagar mi cuota» apagado; la billetera manda a «Tus grupos» sin explicar. El paso 5 del ciclo («PASS real» en el reporte) **ya no es posible** con el código de HEAD. Es honesto, pero el Bloqueante UX-M-01 queda resuelto **solo contra doble**.
- **Reproducción:** abrir `/pasanaku/obligaciones/<id>/aportar` contra el stack de EJEC-3 (o el doble `cuota: real404`).
- **Corrección:** no mergear a `dev` hasta que exista la lectura (B-39, `contrato-propuesto-obligaciones.yaml` de EJEC-3) o hasta que la orquestadora decida una lectura alternativa existente (p. ej. ampliar `EstadoDelParticipante` con `obligacionId`/`pendiente`/`vence`). Es dependencia de backend: registrar como bloqueo del hito, no como «HECHO».

### R3-02 — Alta — La app inventa importe y moneda cuando el servidor no los manda, y afirma «Ya pagaste»
- **Dónde:** `aporte/dominio/obligaciones_por_api.dart:51-52` (`?? '0.00'`, `?? 'BOB'`), `aporte/dominio/obligacion_abierta.dart:35` (`pagada` por regex de cero), `cobro/dominio/cobro_por_api.dart:109-110` (`_importe` con los mismos defaults).
- **Captura:** `aportar-sinpendiente-390-light.png` («Aporte de este período Bs 0,00 … Ya pagaste esta cuota»), `cobrar-sinmoneda-abajo-390-light.png` («Pozo Bs 5.000,00 · Neto Bs 0,00 · Sin descuentos, te llega el pozo entero»).
- **Regla:** 91.1.2 (importe sin moneda → la app la inventa), 91.3 (nada se promete / afirma sin dato), 95.2.3.
- **Reproducción:** doble con la cuota sin `pendiente` (`esc.cuota='sinPendiente'`) o la entrega sin `neto` (`esc.cobro='sinMoneda'`).
- **Corrección:** un `Dinero` ausente o con forma inválida es **error de contrato** (excepción → estado de error «No pudimos leer…» con reintento), nunca `0.00 BOB`. `pagada` solo por `estado == 'PAGADO'`. Test de nivel inválido para ambos mapeos.

### R3-03 — Alta — «Lista para recibir» cuando no se pudo saber si la cuenta puede recibir
- **Dónde:** `cobro/seccion_de_cuenta.dart:131-132`: `d.value?.disponible ?? (desde == null || !desde.isAfter(ahora))`.
- **Captura:** `cobrar-disp-error-390-light.png` (503 en `/cuentas-bancarias/{id}/disponibilidad` y `disponibleDesde` nulo → chip verde «Lista para recibir»).
- **Regla:** 91.3.3 (enfriamiento tras cambio de cuenta), 95.2.1 (la llamada no tiene estado de carga ni de error).
- **Corrección:** `AsyncLoading` → «Comprobando…»; `AsyncError` → aviso con reintentar; solo `disponible == true` del servidor pinta «Lista para recibir».

### R3-04 — Alta — La persona se auto-verifica la cuenta destino con un botón
- **Dónde:** `cobro/dominio/puerto_del_cobro.dart:46` (`metodoDeVerificacion = 'DECLARACION_TITULAR'`), `cobro/seccion_de_cuenta.dart` («Confirmar que la cuenta es mía» → `POST /cuentas-bancarias/{id}/verificacion`).
- **Captura:** `cobrar-pendiente-390-{light,dark}.png`.
- **Qué pasa:** el endpoint existe en el real y acepta `metodo` libre (EJEC-3, bug de backend #7). La app convierte en `VERIFICADA` una cuenta por declaración de la propia persona: eso no es verificación y es la mitad del patrón «cambio de cuenta + desembolso».
- **Regla:** 91.3.3, 90.1.2, 00.1.7 (ambigüedad resuelta por conveniencia en código productivo).
- **Corrección:** `DECISION_REQUIRED` (Pablo / EJEC-1/2): hasta definir el método, el botón no se cablea en producción (sin la acción, la cuenta queda «Pendiente de verificación» con el texto de quién la verifica).

### R3-05 — Alta — Sin la lectura del cobro, la app afirma «Todavía no tenés una cuenta para cobrar»
- **Dónde:** `cobro/pantalla_cobrar_mi_turno.dart:140` (`const SeccionDeCuenta()` sin cuenta), `cobro/seccion_de_cuenta.dart:79` (la cuenta registrada vive solo en el estado local).
- **Captura:** `cobrar-real404-390-light.png`, `cobrar-real404-abajo-390-dark.png`.
- **Qué pasa:** con el 404 real la app no sabe si ya hay cuenta, pero lo afirma y ofrece registrar otra; y lo registrado en una visita se olvida al salir. Resultado: cuentas duplicadas o «cambios» que reinician la espera de seguridad justo antes del cobro.
- **Regla:** 95.2.2/95.2.3 (no mentir en el vacío), 91.3.3.
- **Corrección:** con `LecturaDelCobroNoDisponible`, texto «No podemos mostrarte si ya registraste una cuenta» y advertencia explícita «registrar otra reinicia la espera de seguridad»; o no ofrecer el formulario hasta que exista la lectura.

### R3-06 — Alta — Sigue habiendo sorteo: textos nuevos y un botón renombrado que lo dispara
- **Dónde:** `textos_primera_cuota.dart:8-9` («El sorteo se hace con la plata ya cobrada… vas a poder sortear», **nuevo en esta rama**), `dominio/errores_catalogados.dart:65-69` (nuevo), `textos_detalle_del_grupo.dart:59` (`iniciarSorteo = 'Definir el orden de cobro'`), `seccion_del_grupo.dart:83-90` (navega a `/pasanaku/grupos/$id/sorteo`, la ruleta CU-60).
- **Captura:** `detalle-conformado-{390,1280}-light.png` («Definir el orden de cobro»).
- **Regla:** encargo ítem 8; 00.1.6 (cambiar la semántica: un sorteo presentado como «definir el orden»).
- **Corrección:** ocultar la acción mientras no exista el orden por calificación (o `DECISION_REQUIRED`); quitar los textos de sorteo de M-04 o retirar M-04 (EJEC-3 ya lo marcó «posiblemente obsoleto»).

### R3-07 — Alta — El reporte de EJEC-3 usa palabras más fuertes que su evidencia
- **Dónde:** `docs/trabajo/2026-12-01-ejec3-movil-ciclo/REPORTE.md`.
- (a) «5 Aporte — **PASS real**» y H1.S1.M5 en *Completado*: la evidencia es del código **anterior** a UX-M-02; con HEAD ese camino da 404 (R3-01). Regla 30.4: el área volvió a `WRITTEN`/`TESTED` contra doble.
- (b) «Verificado contra doble **y con el 404 real en test**»: el 404 del test es un `dioSimulado` (doble), no el real (regla 65.4.1).
- (c) «UX-M-08 **NO REPRODUCIDO**»: se reproduce (R3-08).
- (d) «UX-M-10 **HECHO**»: «Invitar» sigue como primario relleno y el monto se repite (R3-14).
- (e) «Textos «sorteo» quitados»: la misma rama agrega textos nuevos de sorteo (R3-06).
- **Corrección:** bajar esos ítems a `A MEDIAS` / «PASS contra doble» y declarar en la primera línea que el paso 5 real hoy no se puede ejecutar desde la app.

### R3-08 — Media — Cabecera clara en modo oscuro al cambiar el tema con la app abierta (UX-M-08 reproducido) y la apertura de marca se repite
- **Captura:** `detalle-curso-390-dark.png`, `mi-estado-1280-dark.png`, `cobrar-datos-768-dark.png` (franja del título blanca sobre pantalla oscura, incluida la pantalla **nueva** «Cobrar mi turno»); control: arrancando en oscuro se ve bien (`oscuro-directo-{cobrar,detalle,aportar}-390-dark.png`). Primer cuadro tras el cambio de tema = apertura «AportaYa» (`aportar-cargando-360-dark.png`, `detalle-error-360-dark.png`, `enlace-valido-390-dark.png`).
- **Reproducción:** con la app abierta, cambiar el tema del sistema (Playwright `emulateMedia({colorScheme:'dark'})`; en el teléfono: modo oscuro automático al anochecer).
- **Regla:** 95.5.4; 95.5.2 (movimiento no pedido).
- **Corrección:** la cabecera colapsable de `PantallaConCabecera` debe resolver el color en cada `build` (no al montar) y la `CapaDeApertura` una sola vez por arranque. Paquete de diseño / shell: registrar al dueño; agregar golden «cambio de tema en caliente».

### R3-09 — Media — `fechaDeInicio` viaja con hora aunque el contrato pide fecha
- **Evidencia:** cuerpo capturado del `POST /grupos`: `"fechaDeInicio":"2026-12-09T00:00:00.000"` (`evidencia/recorrido-web.txt`); `grupos.yaml` `EntradaGrupo.fechaDeInicio: { type: string, format: date }`.
- **No verificado:** si el real lo acepta (Jackson puede tolerarlo; un validador de contrato no).
- **Corrección:** serializar `AAAA-MM-DD` (configurar `dateLibrary`/`Date` en el generador Dart o mapear antes de enviar); test de contrato del cuerpo.

### R3-10 — Media — El resumen de crear grupo promete el bruto como lo que se cobra
- **Dónde:** `crear_grupo_resumen.dart:33` («cada uno cobra Bs 5.000,00 una vez»).
- **Captura:** `crear-grupo-resumen-390-light.png` vs. `cobrar-datos-abajo-360-light.png` (la entrega descuenta fondo de garantía y deudas: neto Bs 4.750,00).
- **Regla:** 91.3.4, `fintech-ux`. **Corrección:** «el pozo de cada turno es Bs 5.000,00, antes de descuentos».

### R3-11 — Media — El error del servidor se ve en el campo pero no está vinculado accesiblemente
- **Evidencia:** árbol tras AP-CU20-07: `input name="Monto de cada aporte | Con 10 personas, cada turno junta Bs 5.000,00"`, `button name="Cuántas personas 10 personas"` — sin el texto «Tu etapa permite… hasta Bs 300,00» que se ve (`crear-grupo-422-medio-390-light.png`).
- **Regla:** 95.3.1, WCAG 3.3.1/4.1.2. **Corrección:** exponer `errorText` en la semántica de `Campo` y `CampoDeSeleccion` (paquete).

### R3-12 — Media — Rechazos de regla (422/403) ofrecen «Volver a intentar»
- **Captura:** `aportar-422-duplicado-390-light.png` (AP-CU21-01 «Esta cuota ya no se puede pagar…» + «Volver a intentar» y el CTA «Aportar Bs 500,00» sigue activo); `cobrar-403-390-light.png`.
- **Regla:** 95.2.3 (mismo patrón que UX-M-05). **Corrección:** 4xx de regla sin reintento; tras AP-CU21-01 invalidar la cuota y apagar el CTA con su motivo; 403 → «Solo los integrantes del grupo ven su cobro».

### R3-13 — Media — La billetera dice «todo al día» con una cuota por pagar
- **Captura:** `billetera-360-light.png` («Estás en 1 grupo · todo al día») vs. `mi-estado-390-light.png` («Tenés una cuota por pagar · Bs 500,00»). `billetera/textos.dart:35-36`.
- **Corrección:** la línea de la billetera usa la misma prioridad que `TarjetaDeAporte` (deuda > cuota > al día).

### R3-14 — Media — UX-M-10 a medias en «mi aporte»
- **Captura:** `mi-estado-390-light.png`: «Invitar a alguien a mi grupo» sigue como botón primario relleno bajo «Aportar»; «Por aportar este período Bs 500,00» aparece dos veces; no dice qué pasa si no se paga.
- **Corrección:** «Invitar» como secundario; quitar la fila duplicada; consecuencia con fecha.

### R3-15 — Media — «Aportar» de la billetera: sin respuesta visible y con salida silenciosa
- **Dónde:** `acciones_de_saldo.dart:29-41`, `aporte/dominio/proxima_cuota.dart:20` (lecturas en serie por participación).
- **Qué pasa:** el toque espera N lecturas sin indicador ni bloqueo de doble toque; si fallan, cae a «Tus grupos» sin aviso (`billetera-aportar-tap-real404-390-light.png`).
- **Regla:** 95.2.1, 95.3.4. **Corrección:** estado «buscando tu cuota» en el botón, guardia de doble toque y aviso cuando no se pudo leer.

### R3-16 — Media — Pantalla «Aportar» incompleta frente a la corrección pedida en UX-M-02
- **Captura:** `aportar-cuota-*.png`, `aportar-pagada-390-*.png`.
- **Qué falta:** saldo disponible, «te queda Bs X», y «Recargar» si no alcanza. La tarjeta rotula el **pendiente** como «Aporte de este período · Lo fija el reglamento» (con pago parcial o pagada muestra «Bs 0,00 · Lo fija el reglamento»).
- **Corrección:** etiqueta «Te falta pagar» cuando es pendiente; bloque de saldo con la cuenta de la billetera.

### R3-17 — Baja — «Cobrar mi turno» no exige identidad verificada
- **Dónde:** `navegacion/acceso_a_rutas.dart:17-27` (no incluye `/pasanaku/grupos/[^/]+/cobrar`), aunque la pantalla registra la cuenta destino. El servidor rechaza igual (95.6.1); es consistencia con retiro/aportar.

### R3-18 — Media — Cualquier 404 se presenta como «la lectura todavía no existe»
- **Dónde:** `cobro/dominio/cobro_por_api.dart:31` (`estado == 404 || estado == 405`), a diferencia de `ObligacionesPorApi` que exige `AP-VAL-05`. Un 404 de grupo inexistente diría «Tu turno y tu entrega siguen su curso».
- **Corrección:** distinguir por código (`AP-VAL-05`), como en aportes.

### R3-19 — Alta (heredada, abierta) — UX-M-06: campos del ingreso sin nombre accesible y botones anidados
- **Evidencia:** `input name="71234567"`, `input name="Mínimo 8 caracteres"`; cada `Boton` aparece como `role=button name=""` envolviendo al nombrado (`recorrido-web.txt`). EJEC-3 lo registró fuera de alcance (`packages/diseno_flutter/lib/atomos/campo.dart:91-109`): no es defecto introducido, pero **sigue abierto** y afecta todos los formularios del ciclo.

### R3-20 — Baja — Fecha de inicio: selectores sin nombre de campo y botón de calendario de 40×40
- Árbol: `button name="9"`, `"Diciembre"`, `"2026"` sin «Día/Mes/Año»; «Elegir en el calendario» 40×40 (cumple 24×24 de AA, no el ≥48 del proyecto). `crear-grupo-fecha-390-light.png`.

### R3-21 — Baja — Integrantes anunciados con el nombre tres veces
- Árbol: `"Ana Q., Firmó, turno 1\nAna Q.\nAna Q.\nCupo 1\nTurno 1"`; «10 de 10 cupos ocupados» dos veces. `tarjeta_de_integrante.dart` (modificado en la rama): `ExcludeSemantics` en los textos ya cubiertos por la etiqueta.

### R3-22 — Baja — Reloj de plazo a 360: «Faltan 1 día» repetido y mal concordado
- `cobrar-datos-360-light.png`, `cobrar-datos-fondo-360-light.png`: texto y chip dicen lo mismo, «Va a poder recibir desde» se parte; «Falta 1 día». Paquete (declarado por EJEC-3).

### R3-23 — Baja — Una respuesta lenta se anuncia como «No hay conexión»
- `cobrar-cargando-1280-dark.png`: tras el timeout, «No hay conexión. Te mostramos lo último que vimos» sin mostrar nada.

### R3-24 — Baja — Barriles de `clientes/dart` regenerados dentro del carril de pantallas
- `apps/movil/pubspec.yaml` declara «No se editan en un carril de pantallas — micro-PR al troncal». Verificado que son salida exacta del generador (sin edición manual); aun así es un cambio de troncal mezclado en el carril.

### R3-25 — Baja — Un TEST_BUG que en realidad es UX-M-14
- `test/widget/crear_grupo_etapa_test.dart`: se agregó un `drag` porque «el toque caía bajo el pie fijo». Aserciones intactas (verificado en el diff), pero el síntoma es el pie fijo que tapa ~¼ de pantalla a 360 (`crear-grupo-360-light.png`), no un error del test.

### R3-26 — Baja — El desglose usa la moneda del neto para todas las líneas
- `cobro/tarjeta_de_entrega.dart:77` (`moneda: e.neto.moneda`): si el bruto o una deducción llega en otra moneda se pinta con la del neto sin avisar (91.1.2). Validar igualdad de moneda y, si difiere, error de contrato.

## Estado de los 26 hallazgos de REV-UX-1 (verificado, no copiado del reporte)

| UX | Sev. original | Declarado por EJEC-3 | Verificado por REV-3 |
|---|---|---|---|
| M-01 | Bloqueante | HECHO contra doble | **PASS contra doble** (billetera → cuota, detalle y mi aporte con «Aportar Bs 500,00 · vence…»); **FAIL contra el real** (R3-01) |
| M-02 | Bloqueante | HECHO contra doble | **Parcial**: monto por id, sin `?monto` (PASS); faltan saldo/«te queda»/recargar (R3-16); defaults inventados (R3-02) |
| M-03 | Bloqueante | HECHO | **PASS** con notas: cupos, día e inicio elegibles y resumen (`crear-grupo-*.png`); el POST lleva lo elegido; R3-09, R3-10 |
| M-04 | Alta | Parcial | **Parcial (honesto)**: pozo por período y aviso de fechas visibles |
| M-05 | Alta | HECHO | **PASS** (`enlace-vencido-390-light.png`, `crear-grupo-422-*`); queda R3-12 en otras pantallas |
| M-06 | Alta | Registrado | **ABIERTO** (R3-19) |
| M-07 | Alta | HECHO | **PASS** (chips neutros con punto de color, `detalle-curso-*`) |
| M-08 | Alta | No reproducido | **REPRODUCIDO** al cambiar de tema en caliente (R3-08) |
| M-09 / M-21 | Alta / Media | No aplica | Pantalla de sorteo aún alcanzable y textos nuevos de sorteo (R3-06) |
| M-10 | Alta | HECHO | **Parcial** (R3-14, R3-13) |
| M-11 | Alta | HECHO | **PASS** en lo observado: un solo primario; «Definir el orden de cobro» secundario (pero ver R3-06) |
| M-12 | Alta | HECHO | No re-capturado; tests `limites_en_cero_test.dart` en verde dentro de `test:front` → `TESTED` |
| M-13 | Alta | Parcial | **Parcial (honesto)**: la invitación dice qué no informa (`enlace-valido-390-light.png`) |
| M-14 | Media | Registrado | **ABIERTO** (pie fijo ~¼ de pantalla a 360; «Movimientos» no escala) |
| M-15 | Media | HECHO | **Parcial**: el error del servidor va al campo; vínculo accesible falta (R3-11) |
| M-16, M-18, M-24 | Media/Baja | Registrado | Abiertos (no re-evaluados en profundidad) |
| M-17 | Media | Registrado | **ABIERTO y ampliado**: también al cambiar de tema (R3-08) |
| M-19 | Media | HECHO | **PASS**: sin `?nombre` el título es el del servidor (`detalle-conformado-390-light.png`) |
| M-20 | Media | Registrado | **ABIERTO**: «En proceso» en la lista vs «En curso» en el detalle (`billetera-aportar-tap-real404-390-light.png`) |
| M-22, M-23 | Media/Baja | Registrado | Abiertos (`billetera-*.png`: «Retenido Bs 150,00» sin explicación) |
| M-25 | Baja | Registrado | **ABIERTO** (avatar de «Tú» vacío, `detalle-conformado-390-light.png`) |
| M-26 | Baja | Registrado | **ABIERTO** (el hash no cambia tras `push`) |

Resumen: de 26, **resueltos y verificados** 6 (M-03, M-05, M-07, M-11, M-19, M-01 solo contra doble); **parciales** 6 (M-02, M-04, M-10, M-12 por test, M-13, M-15); **abiertos/registrados** 11 (M-06, M-14, M-16, M-17, M-18, M-20, M-22, M-23, M-24, M-25, M-26); **reproducido pese a «no reproducido»** 1 (M-08); M-09/M-21 (2) superados por la regla nueva pero con remanentes (R3-06).

## Lo que está bien (verificado)
- Sin `double` para dinero en el diff; importes como cadena; producto en centavos (`multiplicarMonto`).
- Ningún importe en la URL de aportar; el monto sale de la lectura por id.
- Envío protegido: «Aportar Bs 500,00, enviando» `disabled`, 1 POST con dos toques; 503 → reintento con la misma `Idempotency-Key`; respuesta repetida → «Ya habíamos registrado este pago: no se cobró dos veces» (`aportar-503-reintento-390-dark.png`).
- Crear grupo: 1 POST con dos toques; AP-CU20-07 al campo con el tope del servidor; datos conservados.
- «Cobrar mi turno»: número solo enmascarado, cada descuento con su línea, neto del servidor, estados de carga/vacío/error con referencia; enfriamiento visible.
- Contraste de los puntos medidos ≥4,5:1 en claro y oscuro; texto al 200 % sin cortes en aportar y cobrar.
- Consola: sin errores nuevos salvo los provocados (404 `/version` del simulado y los 4xx/5xx del doble).

## No cubierto
- Stack real (BLOCKED, ítem 3b): aceptación real de `fechaDeInicio` con hora, auto-verificación real, registro real de cuenta.
- Dispositivo Android/iOS, TalkBack/VoiceOver, Patrol (`integration_test/entrega_test.dart` no ejecutado).
- Pantallas de identidad/KYC, recarga, retiro; M-12 no re-capturado.
- Capturas a 768/1280 de todos los estados (se cubrieron los críticos; ver índice en `evidencia/capturas/`).
