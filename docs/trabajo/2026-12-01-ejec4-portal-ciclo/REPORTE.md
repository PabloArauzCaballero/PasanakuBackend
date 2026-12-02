> **AVANCE: 26 / 29 — 89,7 %.** (calculado con `python3 .claude/hooks/plan_status.py --path …/PLAN.md`)

# Reporte — EJEC-4: el portal admin cubre su parte del ciclo central del MVP

- Fecha: 2026-12-01/02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec4-portal-ciclo` (base `dev`)
- Peldaño por área (regla 30.5): **mesa de entrega (front)** `VERIFIED` contra `identidad` + `entregas` + `aportes` reales
  (con un tramo B no repetible, ver «A medias») · **recorrido del ciclo (H2)** `VERIFIED_FUNCTIONAL_ONLY`+captura, solo lectura;
  KYC «aprobar» solo contra doble (bandeja real vacía) · **A-01** `VERIFIED` contra doble (prueba visual existente, sin backend real) · gates del
  backoffice en verde. **No** `REGRESSION_VERIFIED`: las pruebas reales no corren en CI y el ciclo no se llevó por pagos reales
  hasta un turno nuevo.
- Total del plan: 29 microtareas (H0 3 · H1 9 · H2 8 · H3 3 · H4 3 · H5 3). HECHO 26 · A MEDIAS 2 · DESCARTADO 1 (H5.S1.M3, cuenta en el total de `plan_status.py`) · BLOQUEADO 0.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H0.S1.M1 | Postgres 16 local + `aplicar.sql` + semillas base y dev | `docker exec aportaya-postgres psql -f /repo/sql/aplicar.sql` (y `sembrar.sql`, `sembrar_dev.sql`) | EXIT=0 las tres |
| H0.S1.M2 | identidad, entregas, aportes, cumplimiento, organizador, grupos, nucleo-financiero, auditoria arrancan (bootJar) + Kafka | `curl :808{1..8}/actuator/health/readiness` | 8× `{"status":"UP"}` |
| H0.S1.M3 | 4 operadores sintéticos con TOTP real entran por la pantalla de ingreso | e2e-real (ver H1.S2/H2) | login real en todas las corridas |
| H1.S1.M1 | Dominio de la mesa (`fondearPozo`, `autorizarEntrega`, `emitirOrdenDesembolso`) con tipos generados e Idempotency-Key por contenido | `ng test --include='src/app/rutas/operacion/entregas/**/*.spec.ts'` | 14/14 → [h1-unit-mesa.txt](./evidencia/h1-unit-mesa.txt) |
| H1.S1.M2 | Pantalla `/operacion/entregas`: 3 pasos, confirmación, envío bloqueado, errores al campo, sin «ejecutar» | ídem | PASS |
| H1.S1.M3 | Ruta con `ENTREGA_EJECUTAR` o `ENTREGA_AUTORIZAR` (no con solo `AUDITORIA_LEER`) + menú agrupado «Entregas» | `ng test --include=…/operacion.routes.spec.ts` | 11/11 → [h1-rutas.txt](./evidencia/h1-rutas.txt) |
| H1.S1.M4 | a11y (axe) de la mesa: inicial, errores, detalle, separación de funciones | `ng test --include=…/mesa-de-entrega.a11y.spec.ts` | 4/4 → [h1-a11y-mesa.txt](./evidencia/h1-a11y-mesa.txt) |
| H1.S1.M5 | E2E dirigido contra doble, 3 niveles: correcto (fondeo→autorizar→emitir, foco del modal, Escape, foco restaurado), límite (botón bloqueado, sin respuesta, MISMA clave al reintentar, CON_PENDIENTE), inválido (422 al campo, 403 en castellano) | `yarn playwright test mesa-de-entrega --retries=0` | 3/3 → [h1-e2e-doble.txt](./evidencia/h1-e2e-doble.txt) |
| H1.S2 | Contra el backend REAL: fondeo 201; idempotencia (misma clave y otra clave → 200, mismo `entregaId`, `esNuevo=false`); kill-test (Tesorería autoriza → 403); por la UI: fondeo rechazado (422 traducido), fondeo idempotente (200), orden sin autorizar (AP-CU28-01 al campo), autorización por OTRA persona (Riesgos), cuenta inexistente (AP-CU28-02), cuenta en enfriamiento (AP-CU28-02), orden emitida (201), orden ya viva (409 traducido); misma clave de la orden → 200 mismo `ordenId` | ver «Evidencia» | PASS por paso (ver la nota de B en «A medias») |
| H1.S3.M1 | 66 capturas reales + 48 contra doble (390/768/1440 × claro/oscuro), miradas | — | defectos vistos y corregidos: selector de pasos desbordaba a 390, ayuda de fecha incoherente, estado de la orden en crudo |
| H2.S1.M1–M7 | Las 7 pantallas del ciclo cargan contra servicios reales, sin respuestas ≥ 400 propias ni errores de consola nuevos, 42 capturas | `yarn playwright test -c playwright.real.config.ts recorrido-del-ciclo` | 3/3 → [h2-recorrido-real.txt](./evidencia/h2-recorrido-real.txt), [h2-recorrido-real-adm.txt](./evidencia/h2-recorrido-real-adm.txt) |
| H2.S1.M8 | Aprobar un KYC — **contra doble** (regla 65): correcto (aprobar resuelve y la cola se actualiza), límite e inválido (sin fotos / sin fecha / id inexistente) | `yarn playwright test verificacion-de-identidad -g "correcto\|límite" --retries=0` | 2/2 → [h2-kyc-aprobar-doble.txt](./evidencia/h2-kyc-aprobar-doble.txt) |
| H3.S1.M1–M3 | A-01: invitación con errores por campo, paso del QR TOTP y estado de carga, 18 capturas (390/834/1440 × 2 temas) miradas | `yarn playwright test visual-cuenta -g "invitación (errores\|código QR\|cargando)" --retries=0` | 18/18 → [h3-a01.txt](./evidencia/h3-a01.txt), `evidencia/capturas-a01/` |
| H4.S1.M1 | typecheck + lint del backoffice | `yarn typecheck` · `yarn lint` | EXIT=0 → [h4-typecheck.txt](./evidencia/h4-typecheck.txt), [h4-lint.txt](./evidencia/h4-lint.txt) |
| H4.S1.M2 | unit + a11y del backoffice completos | `yarn test:front` · `yarn test:a11y` | 204 archivos / 1454 tests · 48 / 102, EXIT=0 → [h4-test-front.txt](./evidencia/h4-test-front.txt), [h4-test-a11y.txt](./evidencia/h4-test-a11y.txt) |
| H5.S1.M1 | UX-P-01: la orden de retiro que se decide se lee del servidor (bandeja por id, con cursor) y tiene sus cuatro estados; se corrigió un `effect` que re-disparaba búsquedas | `ng test --include='src/app/rutas/operacion/retiros/**/*.spec.ts'` | 27/27 → [ux-p-01-unit.txt](./evidencia/ux-p-01-unit.txt) |
| H5.S1.M2 | UX-P-01: resumen (montos, fecha, segundo factor, enfriamiento, quién pidió, billetera) y confirmación con el neto antes de registrar; por enlace directo ya no se decide sin ver el monto | `yarn playwright test retiro-aprobacion --retries=0` | 2/2 → [ux-p-01-e2e.txt](./evidencia/ux-p-01-e2e.txt), `capturas-ux-p-01/` (r1 390 oscuro y r2 1440 claro miradas) |
| H4.S1.M3 | REPORTE + push + mensaje a la orquestadora | `git push` | ver el mensaje de cierre de la sesión |

## A medias

### H1.S2.M2 — Tramo B del E2E real («orden emitida y repetida»)
- Qué anda: la orden se emitió de verdad desde la UI (201, `ordenId 16679d76…`, log de `entregas` «Orden de desembolso emitida» a las 00:01:31Z) y la repetición con otra clave dio 409 `R-DES-01`; después de mapearlo, el caso C («orden ya viva») pasa contra el real ([h1-real-e2e-C.txt](./evidencia/h1-real-e2e-C.txt)).
- Qué no anda: el archivo B no tiene una corrida verde completa: la corrida que emitió la orden falló en la repetición (esperaba 200 y el backend da 409), y ya no se puede repetir sobre el mismo turno (la orden existe).
- Qué falta exactamente: un turno nuevo con obligaciones y pagos (abrir periodo 4 en `grupos`, `generarObligacionesDelPeriodo`, pagar cuotas, fondear) y correr A + B de punta a punta.
- Dónde quedó: `apps/backoffice/e2e-real/mesa-de-entrega.real.ts` (A, B, C), compila; evidencia [h1-real-e2e-B.txt](./evidencia/h1-real-e2e-B.txt).

### H1.S2.M1 — Tramo A del E2E real en su forma final
- Qué anda: los pasos 1–9 de A pasaron contra el real en la corrida [h1-real-e2e-corrida1.txt](./evidencia/h1-real-e2e-corrida1.txt) (falló recién en el paso 10, que hoy es B).
- Qué no anda: A no se re-ejecutó después de partir el archivo y de cambiar la captura (scroll arriba); hoy no se puede repetir porque la entrega quedó AUTORIZADA.
- Qué falta exactamente: lo mismo que B (un turno nuevo).
- Dónde quedó: mismo archivo.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H5.S1.M3 — step-up al aprobar un retiro | DESCARTADO en este carril | `EntradaAprobacionRetiro` no acepta `evidenciaMfa`; hace falta cambiar el contrato de nucleo-financiero (EJEC-1/2). Un step-up solo en el cliente sería una barrera falsa (95.6.1). |

Hallazgos de REV-UX-2 (`claude/mvp-revux2-portal`) que no se atendieron en este carril:

| ID | Estado | Motivo / qué lo destraba |
|---|---|---|
| UX-P-01 (parte) | cuenta de destino, titular y fecha de cambio de cuenta | la bandeja no los publica (respuesta mínima); la tarjeta lo dice. Requiere contrato (EJEC-1/2) |
| UX-P-06 | TODO | requiere `GET /entregas` con beneficiario, grupo, turno y deducciones (R3); la acción por fila y las colas «por autorizar / por ejecutar» no tienen endpoint |
| UX-P-03 · UX-P-04/05 · UX-P-07/08 · UX-P-09 · UX-P-10 | TODO | sin tiempo en esta sesión; siguientes en la cola de la orquestadora |
| UX-P-02 | fuera de alcance | contrato de nucleo-financiero, lo toma otra sesión |
| Media/Baja del informe | TODO | no se revisaron una por una |

## Evidencia

```text
# Fondeo real e idempotencia (evidencia/h1-real-fondeo-idempotencia.txt)
periodo3 primera      201 {'entregaId': 'e0d46e14-…', 'estado': 'CON_PENDIENTE', 'esNuevo': True, 'pozo': 500.00 BOB, 'confirmado': 0.00 BOB, 'pendiente': 500.00 BOB}
periodo3 misma clave  200 {'entregaId': 'e0d46e14-…', 'estado': 'CON_PENDIENTE', 'esNuevo': False, …}
periodo3 otra clave   200 {'entregaId': 'e0d46e14-…', 'estado': 'CON_PENDIENTE', 'esNuevo': False, …}
# (periodo 2, primera: 201 FONDEADO pozo 3000.00 · confirmado 2500.00 · cubiertoMutual 500.00 · cubiertoEmpresa 0.00 · pendiente 0.00 BOB)

# Kill-test (evidencia/h1-real-killtest-autorizar.txt)
autorizar con USR000008 (TESORERIA, sin ENTREGA_AUTORIZAR): 403 AP-SEG-01

# Orden: reintento con la MISMA clave (evidencia/h1-real-orden-misma-clave.txt)
200 {'ordenId': '16679d76-7b21-4fff-a547-fcc3b24672d9', 'estado': 'ENVIADA_A_PROVEEDOR', 'esNueva': False}

# Base (evidencia/h1-real-bd.txt)
entrega 7b6e5d56… AUTORIZADA · bruto 3000.00 · deducciones 0.00 · neto 3000.00 BOB · autorizada=t
fondeos por entrega: 1 · órdenes por entrega: 1 (ENVIADA_A_PROVEEDOR)
outbox: entregas.pozo_fondeado 1 · entregas.entrega_autorizada 1 · entregas.desembolso_ordenado 1 (los tres PUBLICADO)
asientos del mayor para la entrega/orden: 0 filas (ver «No cubierto»)

# E2E real, caso C (evidencia/h1-real-e2e-C.txt)
✓ C · la orden ya viva no se duplica: el 409 real se traduce (22.7s) — 1 passed

# E2E contra doble (evidencia/h1-e2e-doble.txt)
✓ correcto · ✓ límite · ✓ inválido — 3 passed

# Recorrido H2 (evidencia/h2-recorrido-real*.txt)
✓ OP_CUM (KYC) · ✓ OP_ADM (postulaciones, admisiones, grupos) · ✓ OP_TES (custodia, cierres, tablero financiero)
cada pantalla: «respuestas >= 400: []»
```

Índice de capturas (todas miradas en al menos un ancho y tema; las enumeradas abajo, en detalle):

| Paso | Carpeta / prefijo | Fuente | Mirada |
|---|---|---|---|
| Mesa inicial | `capturas/01-mesa-inicial-*` | real | 390 oscuro |
| Errores por campo del fondeo | `capturas/02-fondeo-errores-por-campo-*` | real | 390 oscuro (selector desbordado → corregido) |
| Confirmación del fondeo | `capturas/03-fondeo-confirmacion-*` | real | — |
| Fondeo rechazado por el servidor (AP-CU22-06) | `capturas/04-fondeo-error-del-servidor-*` | real | 1440 claro |
| Detalle del fondeo (idempotente) | `capturas/05-fondeo-detalle-real-*` | real | 1440 claro |
| Orden sin autorizar (AP-CU28-01) | `capturas/06-orden-sin-autorizar-*` | real | — |
| Autorizar: confirmación / autorizada | `capturas/07-*`, `capturas/08-autorizada-*` | real (otro operador) | — |
| Cuenta inválida (AP-CU28-02) | `capturas/09-orden-cuenta-invalida-*` | real | 768 oscuro |
| Orden emitida | `capturas/10-orden-emitida-*` | real | — |
| Orden ya viva (409) | `capturas/11-orden-ya-viva-*` | real | — |
| Fondeo nuevo · autorizada · formulario de orden · orden emitida | `capturas-doble/d1…d4-*` | doble | d4 390 claro |
| Enviando (botón bloqueado) · con pendiente | `capturas-doble/d5`, `d6` | doble | d5 768 oscuro |
| Error al campo · sin acceso | `capturas-doble/d7`, `d8` | doble | — |
| KYC · postulaciones · admisiones · grupos · custodia · cierres · tablero financiero | `capturas-ciclo/h2-1…h2-7-*` | real | h2-1 1440 claro · h2-7 390 oscuro |
| A-01 invitación (errores, QR, cargando) | `capturas-a01/invitacion-{errores,qr,cargando}.*` | doble | errores móvil oscuro · QR escritorio claro · cargando tablet claro (obs.: en móvil la leyenda «Activá tu aplicación…» pisa el borde del bloque; componente de gu-c, no se tocó) |

Las capturas reales de `capturas/` se tomaron **antes** de dos arreglos visuales (selector a 390 px y estado de la orden en
palabras) y algunas con la cabecera fija a media página (captura `fullPage` con scroll). Las de `capturas-doble/` son
posteriores a los arreglos y suben al inicio antes de capturar.

## No cubierto

- **Gateway y NGINX**: el portal habló con cada servicio por un proxy por prefijo (`/api/v1/<prefijo>` → puerto); `proxy.stack-local.json` (NGINX :80) no se ejercitó.
- **Acreditación del desembolso** (aviso firmado del proveedor) y, con ella, **el cierre de la entrega (ENTREGADA)** y los **asientos del mayor**: 0 asientos para la entrega/orden. La regla 91.6 (asientos con su cuadre, reversa) no se cumple con este trabajo: la mesa no mueve el mayor; la contabilidad ocurre al acreditar.
- **Reversa** de una orden: no hay operación en el contrato vigente.
- **KYC «aprobar» contra el real**: la bandeja real está vacía («No hay expedientes esperando una decisión»); hace falta un alta con expediente pendiente (app móvil, EJEC-3) o una semilla de dev con expediente `PENDIENTE`. Verificado solo contra doble (H2.S1.M8).
- **Deducciones línea por línea**: el contrato vigente no las expone (ver ambigüedad A3).
- Separación autorizador ≠ emisor: solo en la UI y solo dentro de la misma sesión de la mesa (ver R1).
- Datos: semillas de dev (sintéticas) y 5 cuentas sintéticas (4 operadores con TOTP nuevo + 1 cuenta de servicio `USR000099`) insertadas/modificadas por SQL en una base **local descartable**; secretos solo en el scratchpad de la sesión.
- A-01 no se ejercitó contra `identidad` real (la prueba visual existente usa `page.route`).

## Desvíos del plan

- Docker Hub respondió 429: imágenes por `mirror.gcr.io`. Yarn 4 por `@yarnpkg/cli-dist` (el proxy bloquea `repo.yarnpkg.com`). Kafka local con auto-creación de temas y `aportaya.identidad.revocacion` creado a mano (la creación masiva por script se cortó a los 300 s).
- `dockerd` corría en una tarea de background con tope de 30 min: se cortó una vez; se relanzó y los contenedores se reiniciaron (los datos persistieron en el volumen).
- Enfriamiento de cuentas de ensayo `APORTAYA_CUENTAS_ENFRIAMIENTO=PT4M` (en el código es `PT24H`) para poder ver el enfriamiento y su vencimiento en la misma sesión.
- El E2E real se partió en A/B/C porque el recorrido deja la entrega autorizada y no se repite sobre el mismo turno.
- A-01 se capturó con los viewports del proyecto (390/834/1440, regla 80.6.2) y no con 768.

## Riesgos residuales y deuda (hallazgos de backend, para EJEC-1/2 — no se tocó `servicios/**`)

- **B1 · AP-CU22-06 engañoso**: cuando `aportes` responde 422 `AP-CU21-05` («el periodo no tiene obligaciones»), `RecaudoPorHttp` devuelve vacío y `entregas` dice «no se pudo confirmar el recaudo con aportes» (= «aportes no respondió»). Reproducción: fondear periodo 4 del grupo demo → 422 AP-CU22-06; log de aportes: `AP-CU21-05`. La UI muestra «Aportes no respondió» y recomienda reintentar: reintentar no sirve.
- **B2 · 409 fuera de contrato**: `POST /desembolsos` con otra clave sobre una entrega con orden viva responde **409** `{"codigo":"R-DES-01"}`: ni el 409 está declarado en `emitirOrdenDesembolso`, ni `R-DES-01` cumple el patrón `^AP-CU\d+-\d{2}$` del esquema `Error`. La UI lo mapea a mano.
- **R1 · Separación de funciones**: `CU28EmitirDesembolso` no compara al emisor con quien autorizó; con un rol que tenga ambos permisos, la misma persona autoriza y emite. La UI lo bloquea solo si autorizó en esta misma sesión de la mesa.
- **R2 · `saldoRetenido` lo afirma el cliente** (casilla): el contrato confía en un booleano del pedido para «saldo retenido».
- **R3 · Sin lectura de entregas**: no hay `GET /entregas` ni `GET /entregas/{id}`; la mesa trabaja por identificador y el operador tiene que conseguirlo fuera de la pantalla (grupos / turnos).
- **B3 · `historial_estado_entrega` vacío** tras fondear y autorizar (0 filas): o no se escribe, o se escribe en otro lugar.
- El campo «Fecha programada» usa el selector nativo del navegador: en Chromium en inglés se ve `mm/dd/yyyy`.
- Las pruebas reales (`e2e-real/`) siguen fuera del CI.
- A 390 px el chip «Sin segundo factor» del resumen del retiro se corta con «…» (`ChipEstado` compartido, `nowrap`).
- La búsqueda del retiro recorre como máximo 10 páginas de 100 de la bandeja; más allá dice «no está en revisión».

## Decisiones y ambigüedades

- **A1** (confirmar con Pablo / dueño de `entregas`): no hay botón «ejecutar» — el contrato lo retiró (410 AP-CU22-11); la pantalla lo explica.
- **A2** (ídem): «bandeja de entregas» sin endpoint de lectura → mesa por identificador; no se inventó contrato.
- **A3** (ídem): las deducciones por línea no están en el contrato vigente; se muestran las líneas que sí expone el fondeo (pozo, confirmado, cubierto por fondo del grupo, cubierto por la empresa = 0, pendiente), sin sumar en el cliente.
- Step-up: el backend no lo exige en estas tres operaciones (solo `@Permiso`); la UI no lo pide.
- Menú: «Mesa de entrega» y «Desembolsos» se agrupan en «Entregas» para no pasar de ocho pestañas (prueba `menu.spec`).

## Procesos al cerrar

Se bajan al terminar: los 8 servicios Java (pids en el scratchpad), `ng serve`, y los contenedores `aportaya-postgres` y `aportaya-kafka` quedan detenidos.
