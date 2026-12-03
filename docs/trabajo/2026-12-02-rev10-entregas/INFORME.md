# VEREDICTO: PASS — 0 altas · 0 medias · 3 bajas (R10-44 nueva; R10-42 parte G2 y R10-38 de antes) + R10-35/R10-10 no re-verificadas — REV10 10.ª pasada sobre `087dc958`

> **10.ª PASADA (cerrada) sobre `origin/claude/mvp-ejec10-entregas-stepup` @ `087dc9588`** (H19: R10-40, barrido de la
> máquina de estados, partición de archivos, merge de nice-mayer; contrato entregas 2.11.0). Revisora independiente: no
> escribí el código. Mis ataques corrieron en un worktree local de `087dc958` y se sacaron del árbol antes de la regresión;
> su fuente queda en `evidencia/r10-ataques.java.txt` y su salida en `evidencia/r10-ataques-salida.txt`. No toqué ramas
> revisadas ni código de producción. Proveedor de pagos = **doble declarado** (regla 65, P-14); el mayor, `MayorDeDoble`.
>
> **R10-40 queda cerrado.** El pago confirmado durante `ANULACION_PENDIENTE` sobre cuenta apta se acredita una sola vez por
> `AcreditacionDePago` (1 evento, 1 asiento cuadrado, entrega `ENTREGADA`) y la anulación no puede deshacerlo. R10-41,
> R10-43 y la parte principal de R10-42 también cerrados. Lo único nuevo es una Baja (R10-44) que exige que el proveedor se contradiga.

## 10.ª pasada — pruebas que corrí yo (dockerd en la nube; `mirror.gcr.io/library/postgres:16`; base de jOOQ en 5433)

| Corrida | Resultado | Evidencia |
|---|---|---|
| Mis ataques `CU28Rev10R10Test` (14 casos: los 6 de la 9.ª re-ejecutados + 8 nuevos P1–P8) | **rc=0**, BUILD SUCCESSFUL (1.ª corrida falló P1 por un nombre de columna mío — `TEST_BUG` propio, corregido a `cancelacion_proveedor_ref`) | `evidencia/r10-ataques-salida.txt` |
| entregas `test webTest integrationTest contractTest --rerun-tasks` + `testBarrido` | **PASS** rc=0 · 62 / 102 / **212** / 4 / 2, 0 fallas, 0 omitidas | `evidencia/regresion-entregas-087dc958.txt` |
| núcleo `test webTest integrationTest testBarrido --rerun-tasks` | **PASS** rc=0 · 112 / 120 / 544 / 4, 0 fallas | `evidencia/regresion-nucleo-087dc958.txt` |
| `ci_pasos.sh` (árbol commiteado) | **15/15** · `FALLOS: ninguno` | `evidencia/ci_pasos-087dc958.txt` |
| Esquema ×2: `generar_ddl.py` ×2 + `aplicar.sql` ×2 en base limpia + ×2 en la de jOOQ | **PASS** · diff `sql/` = 0 ×2; rc=0 ×4, 0 `ERROR`; `BENEFICIARIO_NO_RECIBIO` en el CHECK de tipo | `evidencia/esquema-x2-087dc958.txt` |
| `git merge-tree` contra `origin/claude/nice-mayer-29szbv` (`0709782d`) | **limpio**, rc=0 (falta 1 commit de nice-mayer, solo docs) → **R10-41 cerrado** | `evidencia/merge-tree-y-conteos-087dc958.txt` |
| Partición: conteo de `@Test` `3231ac99 → 087dc958` | entregas 336 → 349 (+13 = los de `CU28PagoDuranteAnulacionTest`/`CU28PagoSobreOrdenCerradaTest`; integración 199 → 212); núcleo 764 → 764 (`CU14ContraAsientoTest` 11 = 4 + `Bordes` 3 + `Duplicado` 4, los tres corrieron). Único test viejo tocado: 1 aserción de `CU28AnulacionProveedorTest` (`ANULACION_PENDIENTE` → `RETENIDA`, cuenta no apta), coherente con R10-40, no debilita | ídem |

## R10-40 y estados intermedios — veredicto: **PASS**

| Escenario (mío) | Observado en `087dc958` |
|---|---|
| **P1 · R10-40**: `RETENIDA` → anular con proveedor que no sabe → `ANULACION_PENDIENTE` → pago `PAGO-R10-P1` | `ACREDITADA nuevo=true`; repetido (sin y con monto exacto) `nuevo=false`; otra ref → `ENTREGA_DUPLICADA/CRITICA`, nada se mueve; intentos `1..4:TIMEOUT` intactos + `5:EXITOSO`; **1** `desembolso_acreditado`; asiento `POZO_GRUPO debe 6000.00 / DESEMBOLSO_CONFIRMADO haber 6000.00 BOB`, `MayorDeDoble` 1 asiento, suma 0.00; datos de anulación limpiados; incidencia de desenlace RESUELTA; entrega `ENTREGADA`; siguiente orden FRENADA. Anular después (×2) → `AP-CU28-15` (ver Info). |
| **J / J-bis de la 9.ª** (mismo guion) | ahora `pagoEnPendiente=ACREDITADA`, reenvío `nuevo=false`, 1 asiento. Antes: `RETENIDA` sin acreditar. |
| **P8 · carrera real**: el pago entra MIENTRAS se le pregunta al proveedor y luego éste "confirma" la cancelación | `AP-CU28-16` + `BENEFICIARIO_NO_RECIBIO/CRITICA` (una; la 2.ª anulación no la duplica); `ACREDITADA`, 1 asiento, sin `cancelacion_proveedor_ref`. Es el caso que H19 llama "cancelación confirmada después". |
| **P3 · concurrencia** ×3: 2 pagos + 1 anulación confirmada a la vez sobre `ANULACION_PENDIENTE` | las 3 rondas: una sola `nuevo=true`, 1 acreditación, anulación rechazada, entrega `ENTREGADA`. |
| **P2a**: pago con monto distinto en `ANULACION_PENDIENTE` | `RETENIDA` + `MONTO_NO_COINCIDE/CRITICA`, 0 acreditaciones; anular → `AP-CU28-16`; segunda orden FRENADA. Falla cerrado. |
| **P2b**: cuenta no apta + pago en `ANULACION_PENDIENTE`; cancelación confirmada; cuenta apta y reenvío | `RETENIDA`; cancelación → `AP-CU28-16` (sigue `RETENIDA`); reenvío → `ACREDITADA`, 1 asiento, incidencia de cuenta **RESUELTA** (R10-42). |
| **P6**: respuesta `CUENTA_CERRADA` y `TIMEOUT` sobre `ANULACION_PENDIENTE`; proveedor rechaza la cancelación y luego paga | no se mueve (sigue viva, entrega bloqueada); rechazo → `RETENIDA` + CRITICA; pago → `ACREDITADA`, 1 asiento, CRITICA RESUELTA. |
| **P4 · RECHAZADA + pago** | sigue `RECHAZADA`, 0 acreditaciones, `ENTREGA_DUPLICADA/CRITICA` (una, repetido `nuevo=false`), orden siguiente **FRENADA `PagoSinConciliar` (AP-CU28-22)**. |
| **P5 / J2 · CANCELADA + pago** (R10-43) | sigue `CANCELADA`, CRITICA, orden siguiente **FRENADA AP-CU28-22** → **R10-43 cerrado**. |
| **P7**: orden viva con monto distinto; viva pagada y después rechazo | `RETENIDA` + `MONTO_NO_COINCIDE`; `ACREDITADA` no retrocede ante el rechazo, 1 asiento. |
| **E, G1, G2, H, I, J3, K de la 9.ª** | iguales a la 9.ª (E: 1 asiento, md5 intactos; H: 4 concurrentes → 1 `nuevo=true`, 1 asiento; G2 falla cerrado). **I**: la incidencia de recupero ahora queda RESUELTA → **R10-42 cerrado en su parte principal**; la parte G2 (2.ª referencia con monto exacto bajo un `MONTO_NO_COINCIDE` abre `CUENTA_DESTINO_NO_VERIFICADA` «recupero» sobre cuenta apta) sigue igual. K: R-DES-02 sigue rechazando `→ACREDITADA` con cuenta no apta; R10-38 igual. |

## Hallazgos nuevos (10.ª pasada)

### R10-44 · BAJA · RECHAZADA con la segunda orden ya en vuelo: el pago tardío de la primera no frena la segunda
- Caso **P4b**: orden A `RECHAZADA` (`CUENTA_CERRADA`, definitivo) → entrega liberada → orden B emitida (`ENVIADA_A_PROVEEDOR`)
  → el proveedor informa `PAGO-R10-P4A` sobre A → `ENTREGA_DUPLICADA/CRITICA` abierta, pero B sigue viva y su pago se
  acredita (`ordenB=ACREDITADA`, entrega `ENTREGADA`). AP-CU28-22 solo frena la *emisión*. El doble pago queda registrado
  por la incidencia, no evitado. Exige que el proveedor pague una orden que rechazó como definitiva → Baja (misma clase
  que R10-43). Sugerencia: al anotar pago sobre una RECHAZADA, retener la orden viva hermana (`VIVAS` → `RETENIDA`).

### Siguen abiertos / Info
- **R10-42 parte G2** (Baja): sin cambios (ver fila G2); la orden queda `RETENIDA` sin acreditar, así que no hay plata registrada que recuperar por error, pero el texto de la incidencia sigue diciendo «recupero» con cuenta apta.
- **R10-38** (Baja): sin cambios — `svc_entregas` conserva `UPDATE` sobre `intento_desembolso` (caso K `n=4`).
- **R10-35, R10-10**: no re-verificadas en esta pasada.
- Info: con la orden ya `ACREDITADA`, anular devuelve **`AP-CU28-15`** («solo se anula una RETENIDA») sin preguntar al
  proveedor ni abrir la CRITICA; el `AP-CU28-16` + `BENEFICIARIO_NO_RECIBIO` que declara H19 solo ocurre en la carrera (P8).
  El comportamiento es seguro; la descripción de H19 es más fuerte que lo observado en el caso secuencial.
- Info: la observación de la 9.ª sobre el booleano de `desembolsos.acreditar` quedó atendida (lanza y hace rollback).

## Estado consolidado (10.ª pasada)
- Cerrados: **R10-40**, **R10-41**, **R10-42** (parte principal), **R10-43**; antes R10-37, R10-34, R10-33, R10-26..R10-31, R10-21/22/23/25, B6.
- Abiertos: R10-44 (Baja, nueva), R10-42 parte G2 (Baja), R10-38 (Baja); R10-35, R10-10 (Baja, no re-verificadas).

## No cubierto (10.ª pasada)
- Webhook real del proveedor y reintento automático: no existen; todo contra el proveedor doble.
- Núcleo consumiendo `desembolso_acreditado` con dos servicios levantados: asiento verificado con `MayorDeDoble`.
- Contrato entregas 2.11.0: no hice análisis de compatibilidad campo por campo (solo `contractTest` 4/4 y `ci_pasos`).
- Migración en caliente desde `3231ac99`; UI (portal/backoffice) y `dart analyze`; el merge efectivo con nice-mayer (solo `merge-tree`).

---

## 9.ª pasada

**Veredicto de la 9.ª pasada:** FAIL — 0 altas · 1 media (R10-40, nueva) · 6 bajas (R10-41, R10-42, R10-43 nuevas; R10-38, R10-35, R10-10 de antes) — REV10 9.ª pasada sobre `3231ac99`

> **9.ª PASADA (cerrada) sobre `origin/claude/mvp-ejec10-entregas-stepup` @ `3231ac99`** (H17 merge de nice-mayer `b9548c46`,
> H18 R10-37, contrato entregas 2.10.0). Revisora independiente: no escribí el código. Mis ataques corrieron en un worktree
> local de `3231ac99` y se borraron; su fuente queda en `evidencia/r9-ataques.java.txt` y su salida en
> `evidencia/r9-ataques-salida.txt`. No toqué ramas revisadas ni código de producción. Proveedor de pagos = **doble
> declarado** (regla 65, P-14); el mayor de núcleo, el doble `MayorDeDoble` de las pruebas de entregas.
>
> **R10-37 queda cerrado en lo que pedí** (caso E, repetición, monto y referencia distintas, cuenta que deja de ser apta).
> El FAIL es por un hallazgo **nuevo** del mismo camino (R10-40): si el pago se informa mientras la anulación está
> `ANULACION_PENDIENTE`, la orden vuelve a `RETENIDA` con un pago real sin acreditar y sin salida, igual que R10-37.

## 9.ª pasada — pruebas que corrí yo (dockerd en la nube; imágenes vía `mirror.gcr.io`; Testcontainers; base de jOOQ en 5433)

| Corrida | Resultado | Evidencia |
|---|---|---|
| Mis ataques (`CU28Rev10R9Test`, 6 casos) + `CU28PagoTardioRetenidaTest` 8 + `CU28DesconocidoAgotadoTest` 5 + `CU28AnulacionProveedorTest` 6 + `CU28AnulacionTimeoutTest` 3 + `CU18RevisionPorSegundoOperadorTest` 7 | **rc=0**, BUILD SUCCESSFUL; los hallazgos salen de la salida observada | `evidencia/r9-ataques-salida.txt` |
| entregas `test webTest integrationTest contractTest --rerun-tasks` | **PASS** rc=0 · 62 / 102 / **199** / 4, 0 fallas, 0 omitidas (1.ª corrida, sin intermitentes esta vez) | `evidencia/regresion-entregas-3231ac99.txt` |
| núcleo `test webTest integrationTest --rerun-tasks` | **PASS** rc=0 · 112 / 120 / 544, 0 fallas (el `testBarrido` CU-14 que EJEC-10 reporta rojo pasó en mi corrida) | `evidencia/regresion-nucleo-3231ac99.txt` |
| `ci_pasos.sh` (árbol commiteado) | **15/15** · `FALLOS: ninguno` (R10-34 ya no reproduce: el catálogo de operaciones sale del generador) | `evidencia/ci_pasos-3231ac99.txt` |
| Esquema ×2: `generar_ddl.py` ×2 + `aplicar.sql` ×2 sobre base limpia + 2.ª vez sobre la de jOOQ | **PASS** · diff `sql/` = 0 líneas ×2; `aplicar.sql` rc=0 ×3, 0 `ERROR`; CHECK de `incidencia_entrega.tipo` con `MONTO_NO_COINCIDE`/`ENTREGA_DUPLICADA`; `uq_deduccion_entrega_clave` (R-DES-09) presente | `evidencia/esquema-x2-3231ac99.txt` |
| Merge H17 re-hecho con `git merge-tree` + líneas perdidas por lado + generadores | ver abajo | `evidencia/merge-h17-3231ac99.txt` |
| `git merge-tree` contra `origin/claude/nice-mayer-29szbv` actual (`b5d216f8`) | **NO entra limpia**: rc=1, 2 conflictos (R10-41) | ídem |

## R10-37 — veredicto: **PASS** (cerrado)

| Escenario (mío) | Observado en `3231ac99` |
|---|---|
| **E · caso del informe**: cuatro `TIMEOUT` → `RETENIDA`; el proveedor confirma `PAGO-R9-E` | `ACREDITADA`, `nuevo=true`; intentos `1..4:TIMEOUT` **intactos** (md5 antes = después) + `5:EXITOSO`; eventos `desembolso_ordenado, desembolso_acreditado` (**uno**); entrega `ENTREGADA`; incidencia `DESEMBOLSO_RECHAZADO/ALTA/RESUELTA` y **ninguna** de «recupero»; asiento `POZO_GRUPO debe 6000.00 / DESEMBOLSO_CONFIRMADO haber 6000.00 BOB` → `MayorDeDoble`: 1 asiento, suma de saldos 0.00. Anular después → `AP-CU28-15` («solo se anula una RETENIDA»); segunda orden FRENADA (entrega ENTREGADA). |
| **Confirmación repetida** (misma ref, sin y con `montoAcreditado` exacto) | `ACREDITADA nuevo=false` ×2, sigue 1 evento y 1 asiento. |
| **Concurrencia**: 4 confirmaciones a la vez (3× `PAGO-R9-H`, 1× `PAGO-R9-H2`) | una sola `nuevo=true`; 1 evento, 1 asiento, ref `PAGO-R9-H`; la otra referencia abre `ENTREGA_DUPLICADA/CRITICA`. |
| **Otra referencia** sobre la ya acreditada (repetida, y con monto distinto) | nada se mueve, ref sigue `PAGO-R9-G1`; `ENTREGA_DUPLICADA/CRITICA/ABIERTA` una por referencia (G2 y G3 → 2), 1 asiento. |
| **Monto distinto** sobre `RETENIDA` (`1.00`), luego misma ref con monto exacto, otra ref con monto exacto, y `USD` | todo `RETENIDA`, 0 acreditaciones, entrega `AUTORIZADA`, `MONTO_NO_COINCIDE/CRITICA` ×2 (ref M y ref USD), segunda orden FRENADA. Falla cerrado. Ver R10-42 por la incidencia de «recupero» que abre la 3.ª. |
| **Cuenta que deja de estar apta** y pago | `RETENIDA` + `CUENTA_DESTINO_NO_VERIFICADA/CRITICA`; la base además rechaza `RETENIDA→ACREDITADA` hecho a mano (`R-DES-02 ... no está verificada`). Ver R10-42 por lo que pasa cuando la cuenta vuelve a ser apta. |
| **R10-33** (cuatro desconocidos no liberan) | `RETENIDA`, sin `desembolso_rechazado`, segunda orden FRENADA (`OrdenVivaExistente`). |
| **R10-23** (anulación confirmada, repetida) | `CANCELADA` ×2 (idempotente), incidencia de desenlace RESUELTA, recién ahí la orden siguiente se emite. |
| **P-25b / R10-27** | `CU18RevisionPorSegundoOperadorTest` 7/7; `CU18VerificacionPorOperadorTest` verde en la regresión. |

## Merge de H17 — veredicto: **PASS** (no se perdió nada)
- Re-hice el merge `fcdf80a8 + d89dcaed1` con `git merge-tree`: los mismos **10 conflictos** que declara EJEC-10. Para cada
  archivo en conflicto comparé las líneas que agregó cada lado contra el resultado: lo único "perdido" son cifras
  reemplazadas por la unida (196/202 → **204** restricciones, `nucleo-financiero` 1.6.0/1.7.0 → **1.8.0**, columnas) y la
  colisión de IDs: las dos ramas definían `R-DES-07`; el de nice-mayer («una deducción por entrega y clave») pasó a
  **`R-DES-09`** en `Restricciones.md`, `restricciones.sql`, `generar_ddl.py` y en la prueba (`CU22PozoYMercadoRechazosTest.rechazaRDES09`,
  única línea del merge que no está en ningún padre fuera de cifras). Ningún ID de restricción de un lado falta en el resultado.
- `nucleo-financiero.yaml` 1.8.0 conserva el `1.6.0` de EJEC-7 (moneda en `CierreDiarioEnLista`/`ReversoEnLista`, presente en
  el esquema), el `1.6.0` B-20 y el `1.7.0` de EJEC-10. Subir a 1.8.0 sin cambio de forma es correcto.
- Generados: los 5 que vigila `ci_pasos` salen del generador (diff vacío) y `generar_gateway`/`generar_semillas` no dejan diff.
  `generar_boveda.py` sí deja diff en `docs/Modelos` (44 archivos), pero es **preexistente en los dos padres** (nice-mayer
  40, entregas 27) y en nice-mayer sola (41): Info, no del merge.

## Contrato entregas 2.10.0 — **compatible** (regla 98.1.3)
- Único cambio de forma: `EntradaRespuestaDesembolso.montoAcreditado` **opcional** (`Dinero | null`): un emisor viejo no lo
  manda y obtiene lo mismo que antes. Los tipos de incidencia nuevos en uso ya estaban en el catálogo y en el `CHECK`. El
  evento `desembolso_acreditado` no cambia de forma. La operación HTTP sigue 410. La transición nueva `RETENIDA→ACREDITADA`
  está declarada en el changelog (14). Postman y catálogo regenerados (ci_pasos).

## Hallazgos nuevos (9.ª pasada)

### R10-40 · MEDIA (latente, misma clase que R10-37) · El pago confirmado durante `ANULACION_PENDIENTE` no se acredita nunca
- Reproducción (caso **J**, `evidencia/r9-ataques-salida.txt`): orden `RETENIDA` por desenlace; un operador pide anularla y
  el proveedor no sabe → `ANULACION_PENDIENTE` (lo esperable si el pago estaba en vuelo); llega el aviso de pago `PAGO-R9-J`
  sobre cuenta **apta** → la orden sigue `ANULACION_PENDIENTE`, `nuevo=true` (el proveedor recibe éxito y no reenvía), se
  anota el pago y se abre `CUENTA_DESTINO_NO_VERIFICADA/CRITICA` («No se acreditó: confirmar con el proveedor y **gestionar
  el recupero**», `RetencionEnVuelo.sobreDetenida` l.209-229). El operador vuelve a anular con la cancelación confirmada →
  `AP-CU28-16` y la orden vuelve a **`RETENIDA`**: entrega `AUTORIZADA`, ningún `desembolso_acreditado`, incidencia de
  desenlace ABIERTA. Desde ahí `anular` devuelve `AP-CU28-16` para siempre y no hay camino de operador a `ACREDITADA`.
- Solo sale si el proveedor **reenvía** la misma confirmación (J-bis: entonces sí `ACREDITADA`, 1 asiento), cosa que un
  webhook no hace tras recibir éxito. Es exactamente el impacto de R10-37 en el estado hermano: pago real sin registrar,
  mayor sin la salida (91.1.5), entrega abierta y una incidencia que ordena recuperar plata bien pagada.
- Corrección sugerida: tratar el pago confirmado sobre `ANULACION_PENDIENTE` (desenlace, cuenta apta, misma ref o primera)
  como en `conciliable` — acreditar por `AcreditacionDePago` desde `ANULACION_PENDIENTE` y cerrar la anulación — o, como
  mínimo, que al volver de `ANULACION_PENDIENTE` a `RETENIDA` con pago informado y cuenta apta se concilie. Prueba roja→verde.

### R10-41 · BAJA · La rama ya no entra limpia en nice-mayer actual
- `git merge-tree origin/claude/nice-mayer-29szbv (b5d216f8) 3231ac99` → rc=1, conflictos en `sql/50_verificacion/prueba_humo.sql`
  (nice-mayer corrigió a **57** tablas selladas en `d467b12a5`; la rama cuenta **61** con las cuatro de entregas) y
  `scripts/metadata_enriquecida.json` (`columnas_explicadas`, cifra generada). nice-mayer avanzó 46 commits después de H17.
  Resolución mecánica esperada: 61 en la humo y regenerar la metadata; no la ejercité.

### R10-42 · BAJA · La incidencia de «recupero» queda ABIERTA sobre una orden ACREDITADA o en disputa de monto
- Caso **I**: `RETENIDA` por desenlace, la cuenta deja de estar apta, llega `PAGO-R9-I` → `RETENIDA` + `CUENTA_DESTINO_NO_VERIFICADA/CRITICA`
  («gestionar el recupero»); la cuenta vuelve a `VERIFICADA` y el proveedor reenvía la misma ref → **`ACREDITADA`**, entrega
  `ENTREGADA`, pero la incidencia de recupero sigue ABIERTA (solo se resuelve la de desenlace). Un operador que la atienda
  recupera plata ya registrada como entregada. Igual en J-bis. Además la acreditación ocurre sin la persona que, según el
  comentario de `conciliable`, decide la retenida por cuenta.
- Caso **G2**: con un `MONTO_NO_COINCIDE` abierto, una 2.ª referencia con el monto exacto también abre la incidencia de
  «recupero» sobre cuenta apta (la sugerencia de R10-37 pedía que no diga recupero con cuenta apta).

### R10-43 · BAJA (preexistente, de R10-23) · Pago informado sobre una orden CANCELADA no frena la orden siguiente
- Caso **J2**: cancelación confirmada (`CANC-R9-2`) → `CANCELADA`; luego el proveedor informa `PAGO-R9-J2` → sigue
  `CANCELADA` con `CUENTA_DESTINO_NO_VERIFICADA/CRITICA`, y **la orden siguiente se emite** (`EMITIDA`). Si la confirmación
  de cancelación del proveedor era falsa, es un doble pago con la evidencia ya en el sistema. Exige que el proveedor se
  contradiga, por eso Baja; sugerencia: que una incidencia CRITICA de pago informado abierta frene la emisión.

### Siguen abiertos / Info
- **R10-38** (Baja): sin cambios — `svc_entregas` conserva `UPDATE` sobre `intento_desembolso`, 0 triggers; reescribir los
  cuatro `TIMEOUT` como `FALLIDO` pasó (caso K, `n=4`).
- **R10-34**: ya no reproduce (`ci_pasos` 15/15). **R10-35** (otros carriles) y **R10-10**: no los revisé en esta pasada.
- Info: `AcreditacionDePago.acreditar` ignora el booleano de `desembolsos.acreditar(...)` (la orden está bloqueada, pero si
  el `UPDATE` no aplica igual cambia la entrega y emite el evento); deriva preexistente de `generar_boveda.py`.

## Estado consolidado (9.ª pasada)
- Cerrados: **R10-37**, R10-34; antes R10-33, R10-26..R10-31, R10-21/22/23/25, B6.
- Abiertos: **R10-40 (Media, latente)**; R10-41, R10-42, R10-43, R10-38 (Baja); R10-35, R10-10 (Baja, de antes).

## No cubierto (9.ª pasada)
- Webhook real del proveedor y reintento automático: no existen; todo contra el proveedor doble anotando respuestas por el caso de uso.
- Núcleo consumiendo `desembolso_acreditado` con dos servicios levantados: el asiento se verificó con `MayorDeDoble`, no con núcleo.
- La resolución de los 2 conflictos de R10-41: no la ejecuté ni corrí la humo con nice-mayer actual.
- Migración en caliente desde `fcdf80a8` (órdenes ya RETENIDA con pago informado): solo base limpia ×2 y jOOQ.
- UI (portal/backoffice) y `dart analyze`: no corridos. R10-35/R10-10 no re-verificados.

---

## 8.ª pasada

**Veredicto de la 8.ª pasada:** FAIL — 0 altas · 1 media (R10-37, nueva) · 4 bajas (R10-38 nueva, R10-34, R10-35, R10-10) — REV10 8.ª pasada sobre `fcdf80a8`

> **8.ª PASADA (cerrada) sobre `origin/claude/mvp-ejec10-entregas-stepup` @ `fcdf80a8`** (H16, diff `d555a895..fcdf80a8`).
> Revisora independiente: no escribí el código. Mis pruebas de ataque corrieron en un worktree local de `fcdf80a8` y se
> borraron; su fuente queda en `evidencia/r8-ataques.java.txt` y su salida en `evidencia/r8-ataques-salida.txt`. No toqué
> ramas revisadas ni código de producción. El proveedor de pagos es un **doble declarado** (regla 65, P-14).
>
> **R10-33 queda cerrado** en lo que pedí: cuatro «no sé si pagué» ya no son un «no pagué», no se libera la entrega y no
> hay segunda orden; la base lo repite. El FAIL es por un hallazgo **nuevo** del mismo camino: cuando el desenlace
> desconocido se resuelve como **pagado** (lo más probable tras un timeout), la orden no tiene salida (R10-37).

## Pruebas que corrí yo (dockerd en la nube; Docker Hub dio 429 → `mirror.gcr.io/library/postgres:16`; Testcontainers)

| Corrida | Resultado | Evidencia |
|---|---|---|
| Mis ataques R10-33 (`CU28Rev10R8Test`, 7 casos) + `CU28DesconocidoAgotadoTest` de EJEC-10 (5) | **12/12 corrieron, rc=0**; los hallazgos salen de la salida observada, no de una aserción roja (ver abajo) | `evidencia/r8-ataques-salida.txt` |
| entregas `test webTest integrationTest --rerun-tasks` | Corrida 1: **1 falla** `CU18VerificacionPorOperadorTest.operadorVerifica:85` (`LIKE '%6677%'` sobre un payload de 3 UUID + timestamp: coincide por azar ~0,15 %; prueba sin cambios desde `0471dd5a`) → `TEST_BUG` intermitente preexistente. Corrida 2 sin cambios: **PASS** rc=0 · 62 / 102 / **190**, 0 fallas, 0 omitidas | `evidencia/regresion-entregas-fcdf80a8.txt` |
| entregas `contractTest` | **PASS** rc=0 · 4/4 (`StepUpVerificarCuentaDestinoContratoTest`) | ídem |
| núcleo `test webTest integrationTest --rerun-tasks` | Corrida 1: **1 falla** `CU51Test` (duplicado `uq_saldo_diario_cuenta_fecha` 2026-08-23): la corrida cruzó las 00:00 UTC y `diaDe(102)` después = `diaDe(101)` antes → `TEST_BUG` de borde de fecha, preexistente; H16 no toca núcleo. Corrida 2: **PASS** rc=0 · 112 / 119 / 528 | `evidencia/regresion-nucleo-fcdf80a8.txt` |
| `ci_pasos.sh` (árbol commiteado) | **14/15** · `FALLOS: [contratos · Catalogo de operaciones sin divergencia]` — igual a la 7.ª (R10-34) | `evidencia/ci_pasos-fcdf80a8.txt` |
| Esquema ×2: `generar_ddl.py` ×2 + `aplicar.sql` ×2 sobre base limpia (y ×2 sobre la base de jOOQ) | **PASS** · diff `sql/` = 0 líneas las dos veces; `aplicar.sql` rc=0 ×4; `fn_des_validar_cuenta_destino` con la regla R10-33 presente | `evidencia/esquema-x2-fcdf80a8.txt` |

## R10-33 — veredicto: **PASS** (cerrado)

| Escenario (mío salvo indicación) | Observado en `fcdf80a8` |
|---|---|
| **A · r7-desconocido-agotado**: cuatro `exitoso=false` con código `null`/`SIN_RESPUESTA` | `EN_PROCESO, EN_PROCESO, EN_PROCESO, RETENIDA`; intentos `1..4:TIMEOUT`; eventos solo `desembolso_ordenado` (**sin** `desembolso_rechazado`); incidencia `DESEMBOLSO_RECHAZADO/ALTA/ABIERTA`; entrega `AUTORIZADA`; **segunda orden FRENADA** (`OrdenVivaExistente`). Una 5.ª respuesta desconocida se anota (intento 5 `TIMEOUT`) y la orden sigue `RETENIDA`. |
| **B1 · mezcla** `TIMEOUT` → `CUENTA_CERRADA` (definitivo) | `RETENIDA`, sin evento de rechazo, segunda orden FRENADA. |
| **B2 · mezcla** `CUENTA_INACTIVA`, `GATEWAY_TIMEOUT`, `CUENTA_INACTIVA` ×2 (el desconocido en el medio) | `RETENIDA`, sin evento de rechazo, segunda orden FRENADA. |
| **B3 · código mal escrito** `cuenta_cerrada` → `CUENTA_CERRADA` | el primero se graba `TIMEOUT` (comparación exacta, falla cerrado) → `RETENIDA`. |
| **C · todos «no ejecutada»**: `CUENTA_INACTIVA` ×4; y `TITULAR_NO_COINCIDE` único | `RECHAZADA` + `desembolso_rechazado`, segunda orden `EMITIDA` (correcto: ahí sí se sabe que no se pagó). |
| **D · salida por cancelación confirmada** | emisor anula → `AP-CU28-17` (cuatro ojos); otro operador con proveedor que no sabe → `ANULACION_PENDIENTE` (segunda orden FRENADA); proveedor rechaza la cancelación → vuelve a `RETENIDA` con incidencia; proveedor confirma → `CANCELADA`, `cancelacion_proveedor_ref=CANC-R8-1`, `anulada_por` y motivo grabados; repetir → `CANCELADA` (idempotente); **filas de `intento_desembolso` idénticas** (`md5` antes = después: nada se reescribe); incidencias `RESUELTA`; recién ahí la tercera orden se emite. Bitácora `CU-28 · R10-23 ...` en log; sin UPDATE/DELETE sobre el mayor (entregas no lo toca: invariante 12). |
| **F · la base** (dueño, sin pasar por la app): `UPDATE orden_desembolso SET estado='RECHAZADA'` con un intento `TIMEOUT` | `ERROR: R-DES-07: ... tiene un intento con desenlace desconocido: no se rechaza sin conciliar`. **Pero** ver R10-38. |

## No se rompió nada de R10-26..R10-30 ni P-25b
- H16 no toca CU-18, step-up ni el verificador: el diff `d555a895..fcdf80a8` solo cambia `CU28AnularOrden`, `CU28EmitirDesembolso`,
  `RetencionEnVuelo`, `RetencionDeOrdenRepositorio`, `entregas.yaml` (2.9.1, compatible), `restricciones.sql` (rama nueva en
  `fn_des_validar_cuenta_destino`), docs y una prueba nueva.
- Corren verdes en mi regresión: `CU18RevisionPorSegundoOperadorTest` 7/7 (P-25b, R10-27), `CU18VerificacionPorOperadorTest` 6/6
  (corrida 2), `CU28DesenlaceDesconocidoTest` (R10-28), `CU28AnulacionProveedorTest` 6/6 y `CU28AnulacionTimeoutTest`
  (R10-23/25), y `StepUpVerificarCuentaDestinoContratoTest` 4/4 (R10-26) — esta última en `contractTest`, no en las tres
  tareas de regresión (corrijo lo que escribí en la 7.ª). Índices `uq_verificacion_cuenta_destino_{inicial,revisa_a_id,jti}`
  siguen en el esquema aplicado.

## Hallazgos nuevos

### R10-37 · MEDIA (latente, como R10-33; bloqueante para habilitar el webhook del proveedor) · El desenlace desconocido que se resuelve como PAGADO no tiene salida: la plata salió y nunca se acredita
- H16 eligió `RETENIDA` para la orden sin intentos con desenlace desconocido y documenta una sola salida: la anulación con
  cancelación confirmada (R10-23). Falta la otra mitad de la conciliación: que el proveedor confirme que **sí pagó**.
- Reproducción (caso **E**, `evidencia/r8-ataques-salida.txt`): orden con cuatro `TIMEOUT` → `RETENIDA`; el proveedor informa
  el pago (`exitoso=true`, ref. `PAGO-R8-1`) → intento 5 `EXITOSO`, **orden sigue `RETENIDA`**, entrega `AUTORIZADA`, **ningún
  `desembolso_acreditado`**, y se abre una incidencia `CUENTA_DESTINO_NO_VERIFICADA/CRITICA` («No se acreditó: confirmar con el
  proveedor y **gestionar el recupero**», `RetencionEnVuelo.sobreDetenida`, l.111-133) aunque la cuenta destino está apta y
  verificada. Anular → `AP-CU28-16` («se resuelve por la incidencia abierta»), pero resolver la incidencia no mueve la orden:
  no existe ningún camino de código de `RETENIDA` a `ACREDITADA` (`DesembolsoRepositorio.java:100` es el único que escribe
  `ACREDITADA`, desde el flujo de `anotarRespuesta` sobre una orden viva no retenida).
- Control: el **mismo** pago tardío con tres `TIMEOUT` (orden todavía `EN_PROCESO`) → `ACREDITADA` + `desembolso_acreditado`,
  entrega `ENTREGADA`. El desenlace depende de si el pago llega antes o después de la 4.ª respuesta.
- Impacto: un pago real al beneficiario correcto queda sin registrar para siempre — núcleo no recibe el evento, el mayor no
  refleja la salida (regla 91.1.5), la entrega queda abierta, y la incidencia ordena recuperar plata bien pagada. Salir de
  ahí exige editar la base a mano (prohibido, regla 97.1.5). No hay doble pago (falla cerrado), por eso no es Alta.
- Corrección sugerida: distinguir la retención por desenlace desconocido de la retención por cuenta no apta (motivo o
  estado propio) y, para la primera, que un pago informado por el proveedor sobre una cuenta **apta** la lleve a `ACREDITADA`
  con su evento (la misma transición del control), cerrando la incidencia; y que la incidencia del pago tardío no diga
  «recupero» cuando la cuenta está apta. Con su prueba roja→verde en los tres niveles (pago tardío sobre cuenta apta,
  pago tardío sobre cuenta que dejó de estar apta → sigue retenida, pago repetido → idempotente).

### R10-38 · BAJA · La regla R10-33 en la base se esquiva reescribiendo el intento
- `fn_des_validar_cuenta_destino` decide mirando `intento_desembolso.resultado`, pero esa tabla no tiene trigger y
  `svc_entregas` conserva `UPDATE` (`has_table_privilege = true|false` UPDATE|DELETE, `evidencia/esquema-x2-fcdf80a8.txt`).
- Reproducción (caso **F**, una sola transacción con `SET LOCAL ROLE svc_entregas`): `UPDATE intento_desembolso SET
  resultado='FALLIDO', codigo_error='CUENTA_CERRADA' WHERE resultado='TIMEOUT'` → 1 fila; luego `UPDATE orden_desembolso SET
  estado='RECHAZADA'` → 1 fila. `current_user = svc_entregas`. El historial del proveedor quedó reescrito y la orden rechazada.
- Hoy la app solo actualiza intentos `PENDIENTE` (`cerrarIntentoPendiente`), así que exige un defecto o un script con el rol
  de la app; pero es exactamente el caso que la regla 91.2 manda cubrir en la base. Corrección sugerida: trigger en
  `intento_desembolso` que solo admita `PENDIENTE → {EXITOSO, FALLIDO, TIMEOUT}` y prohíba cambiar un resultado ya cerrado.

### Info (R10-39)
- La incidencia de desenlace desconocido usa el tipo `DESEMBOLSO_RECHAZADO` (catálogo existente) para algo que precisamente
  **no** es un rechazo; la descripción lo aclara, pero un filtro por tipo en backoffice lo va a mostrar como rechazo.
- `agotadaSinDesenlace` ignora el booleano de `retener(...)`: si la orden cambió de estado entre el `bloquear` y el `UPDATE`
  (no debería, está bloqueada), igual devuelve `RETENIDA` y abre la incidencia.
- `fn_des_validar_cuenta_destino` vive en el esquema `aportes` (con `search_path = entregas`), no en `entregas`: inerte, pero
  confunde al buscarla (preexistente).
- Pruebas intermitentes de otros: `CU18VerificacionPorOperadorTest.operadorVerifica` (`LIKE '%6677%'` sobre UUID aleatorios;
  conviene comparar contra los valores sintéticos completos) y `CU51Test` (fechas relativas a `now()` que chocan si la corrida
  cruza medianoche UTC). Ambas `TEST_BUG`, preexistentes, sin dueño en este carril.

## R10-34 / R10-35 (otros carriles) — siguen abiertos
- **R10-34**: `ci_pasos` 14/15, mismo paso; el diff del espejo `apps/backoffice/.../operaciones.json` es de 2 líneas
  (`EN_REVISION` y el texto de P-25b). Restauré el archivo en mi worktree tras la corrida.
- **R10-35**: `git grep -E "VERIFICAR_CUENTA_DESTINO|verificacion-operador|pedirRevision"` sobre `apps/` y `clientes/` de
  `mvp-ejec15-portal-stepup-v2` (@`1f41d47e`), `mvp-ejec13-stepup-v2` (@`90d0c019`), `main` y las ramas de backoffice: solo
  aparece en el catálogo `operaciones.json` de EJEC-13; ninguna pantalla pide la evidencia de P-25/P-25b.

## Estado consolidado (8.ª pasada)
- Cerrados: **R10-33**; antes R10-26 (contrato), R10-27, R10-28, R10-29, R10-30, R10-31, R10-21/22/23/25, B6.
- Abiertos: **R10-37 (Media, latente)**; R10-38 (Baja); R10-34, R10-35 (Baja, otros carriles); R10-10 (Baja, de antes).
  Info: R10-39, R10-36, R10-32, R10-12, R10-13, R10-19.

## No cubierto
- Webhook real del proveedor y trabajo de reintento automático: no existen; todo se ejercitó anotando respuestas con el caso
  de uso contra un proveedor doble. El pago tardío de R10-37 se observó con ese mismo doble.
- Núcleo consumiendo `desembolso_rechazado`/`desembolso_acreditado` en runtime (dos servicios levantados): no lo levanté.
- Migración en caliente desde el esquema de `d555a895` con órdenes ya `RECHAZADA` que tenían intentos `TIMEOUT` (el trigger
  nuevo solo mira transiciones, no corrige datos previos): solo apliqué sobre base limpia ×2 y sobre la de jOOQ ×2.
- UI (portal/backoffice) y `dart analyze`: no corridos.

---

## 7.ª pasada (histórico)

**Veredicto de la 7.ª pasada:** FAIL — 0 altas · 1 media (R10-33, nueva) · 3 bajas (R10-34, R10-35, R10-10) — REV10 7.ª pasada sobre `d555a895`

> **7.ª PASADA (cerrada) sobre `origin/claude/mvp-ejec10-entregas-stepup` @ `d555a895`** (H15, diff `f72f4580..d555a895`), y
> `origin/claude/mvp-ejec13-stepup-v2` @ `3dfa5aac` (H7) para el lado productor de R10-26. Revisora independiente: no escribí
> el código. Mis pruebas de ataque corrieron en un worktree local de `d555a895` y se borraron; su fuente queda en
> `evidencia/r7-*.java.txt` y su salida en `evidencia/r7-ataques-salida.txt`. No toqué ramas revisadas ni código de producción.
>
> Los seis hallazgos de la 6.ª quedan **cerrados** (R10-26 en el contrato entre servicios, con residual de UI → R10-35).
> El FAIL es por un hallazgo **nuevo**: el camino «se agotaron los intentos» sigue tratando el desenlace desconocido como
> rechazo y permite una segunda orden (R10-33).

## Pruebas que corrí yo (dockerd en la nube; `postgres:16` de Docker Hub sin 429; Testcontainers)

| Corrida | Resultado | Evidencia |
|---|---|---|
| `ci_pasos.sh` sobre `d555a895` (árbol commiteado) | **14/15** · `FALLOS: [contratos · Catalogo de operaciones sin divergencia]` — `apps/backoffice/.../operaciones.json` desactualizado (EN_REVISION, texto P-25b); igual al declarado por EJEC-10 → R10-34 | `evidencia/ci_pasos-d555a895.txt` |
| entregas `test webTest integrationTest --rerun-tasks` | **PASS** · rc=0 · 62 / 102 / 185, 0 fallas, 0 omitidas (coincide con el REPORTE de EJEC-10) | `evidencia/regresion-entregas-d555a895.txt` |
| núcleo `test webTest integrationTest --rerun-tasks` | **PASS** · rc=0 · 112 / 119 / 528, 0 fallas, 0 omitidas | `evidencia/regresion-nucleo-d555a895.txt` |
| Esquema ×2: `generar_ddl.py` dos veces + `aplicar.sql` dos veces sobre base limpia | **PASS** · diff de `sql/` = 0 líneas las dos veces; `aplicar.sql` rc=0 ×2 (y rc=0 ×2 sobre la base de jOOQ); índices `uq_..._inicial` (parcial) y `uq_..._revisa_a_id` presentes; `svc_entregas` sin UPDATE/DELETE (`f|f`) | `evidencia/esquema-x2-d555a895.txt` |
| Ataques P-25b (`CU18Rev10P25bAtaqueTest`, mía, 7 casos) | **7/7 PASS** | `evidencia/r7-ataques-salida.txt` |
| R10-28 null / desconocido / vacío + agotar intentos (`CU28Rev10DesconocidoAgotadoTest`, mía) | 3 PASS; **agotar intentos FAIL → R10-33** | `evidencia/r7-ataques-salida.txt` |

## Veredicto por hallazgo de la 6.ª pasada

| Hallazgo | Veredicto | Base |
|---|---|---|
| **R10-26** (Media) · nadie emitía la evidencia de P-25 | **PASS en el contrato** (residual de UI → R10-35). Campo por campo: identidad H7 (`StepUpV2ContratoVerificarCuentaTest.payloadDeVerificarCuenta`) emite exactamente `iss, aud, sub, iat, exp, jti, proposito, desafio_id, acr, amr, acto, recurso` — sin `monto` ni `moneda`; `aud=[aportaya-entregas]`, `proposito=ADMIN`, `acr=mfa`, `acto=VERIFICAR_CUENTA_DESTINO`, `recurso`=la cuenta, `exp-iat ≤ 5 min`. Entregas (`EvidenciaDeStepUpJwt.java:70-76,98-101`; pacto `contratos/pactos/identidad-entregas-step-up-verificar-cuenta-destino.json`) exige `iss, aud∋aportaya-entregas, sub=actor, jti uuid, exp, proposito, acr, acto, recurso` y rechaza `monto`/`moneda`. Los 9 exigidos ⊂ los 12 emitidos; los 2 rechazados no se emiten. Identidad rechaza el acto con monto y los otros actos de entregas sin monto (`verificarCuentaInvalidaNoSeEmite`, `AtaduraDeEvidencia.java:90-93,123-131`). | lectura de ambos lados + `StepUpVerificarCuentaDestinoContratoTest` en la regresión de entregas |
| **R10-27** (Media) · RECHAZADA bloqueaba para siempre | **PASS** (P-25b). Re-registrar la misma cuenta → `EN_REVISION`; revisa un segundo operador; ver tabla de ataques. | regresión (`CU18RevisionPorSegundoOperadorTest`) + `r7` |
| **R10-28** (Media) · desenlace desconocido fallaba abierto | **PASS en lo pedido**: lista invertida (`ReintentoDeDesembolso.java:44-52`). Mis casos de la 6.ª, ahora: `codigo=null` → intento `TIMEOUT`, anular → `ANULACION_PENDIENTE`, 1 pregunta al proveedor; `SIN_RESPUESTA` → ídem; `""` → ídem. **Residual nuevo → R10-33.** | `r7` |
| **R10-29** (Baja) · misma clave concurrente → 409 | **PASS**: re-lectura de `porClave` tras `bloquear` (`CU18VerificarPorOperador.java:104-108`). Con carrera forzada en una revisión: `[OK:VERIFICADA:false, OK:VERIFICADA:true]`, 1 evento. | `r7` |
| **R10-30** (Baja) · replay sin atar a actor ni cuerpo | **PASS**: misma clave con otro operador → `AP-CU18-16`; misma clave con otra decisión → `AP-CU18-16` (`:205-214`). | `r7` |
| **R10-31** (Baja, EJEC-13) · `recurso = la entrega` en ANULAR | **PASS**: `identidad.yaml` (EJEC-13 @`3dfa5aac`, l.2552-2563) dice «ANULAR_DESEMBOLSO (recurso = la orden, monto = el de la orden; R10-31)». | lectura |

## Ataques a P-25b (todos PASS)

| Ataque | Resultado observado |
|---|---|
| El mismo operador que rechazó revisa | `403 AP-CU18-15`, cuenta sigue `EN_REVISION`, 1 decisión (suite de EJEC-10 + mi ping-pong: `bOtraVez=ERR:AP-CU18-15`). En la base, R-DES-08 lo repite para cualquier rol (`laBaseRechazaAlMismoRevisor`). |
| Doble revisión concurrente (dos operadores, carrera forzada con el lock retenido) | 1 gana, el otro `409 AP-CU18-12`; `revisa_a_id` único (`uq_verificacion_cuenta_destino_revisa_a_id`) → 1 sola revisión por decisión. |
| Revisión sin step-up | `AP-CU18-08`, sigue `EN_REVISION`. |
| Step-up de otro recurso / de otro acto (`EMITIR_DESEMBOLSO`) / del acto con monto / de otro operador | `AP-CU18-09` los cuatro; 0 decisiones nuevas. |
| jti de la decisión revisada reusado (INSERT directo con rol `svc_entregas`) | `uq_verificacion_cuenta_destino_jti` lo rechaza. |
| Revisión de una cuenta no rechazada (VERIFICADA) o RECHAZADA sin pedido | `409 AP-CU18-12`; re-registrar una VERIFICADA no la cambia. |
| Titular con sesión BACKOFFICE revisa su propia cuenta | `AP-CU18-10` (y R-DES-08 en la base). |
| Nada se actualiza ni se borra | Rol `svc_entregas`: UPDATE y DELETE → `permission denied`; como dueño: `R-AUD-01 ... es append-only`. `md5(row_to_json)` de la decisión RECHAZADA idéntico antes y después de la revisión; la revisión es otra fila con `revisa_a_id`. |
| Cambio de cuenta + desembolso inmediato | `EN_REVISION` → `fn_des_cuenta_no_apta = NO_VERIFICADA`; revisada y VERIFICADA → `EN_ENFRIAMIENTO`, `bloqueada_hasta > now()+23h`. Una cuenta nueva nace PENDIENTE (6.ª). |

## Hallazgos nuevos

### R10-33 · MEDIA (latente; bloqueante para habilitar el webhook del proveedor) · Agotar intentos con desenlace desconocido = «rechazada»: libera la entrega y deja emitir una segunda orden
- `CU28EmitirDesembolso.java:208-254`: cuando `ReintentoDeDesembolso.siguiente` devuelve vacío por **tope de intentos**
  (`intentosHechos >= intentosMaximos`, `ReintentoDeDesembolso.java:67`) la orden pasa a `RECHAZADA` y se emite
  `entregas.desembolso_rechazado` («el saldo se libera»), **sin mirar** si los intentos fueron `TIMEOUT` (desenlace desconocido).
  R10-28 corrigió cómo se **graba** el intento, pero no esta rama: cuatro «no sé si pagué» suman un «no pagué».
- Reproducción (`r7-desconocido-agotado.java.txt`, base real, proveedor doble): orden emitida; cuatro respuestas
  `exitoso=false` con `codigoError` null / `SIN_RESPUESTA` → `intentos=1:TIMEOUT,2:TIMEOUT,3:TIMEOUT,4:TIMEOUT`,
  **orden=RECHAZADA**, evento `desembolso_rechazado {"monto":"6000.00","definitivo":"false"}`, entrega `AUTORIZADA`, y una
  **segunda orden** para la misma entrega se emite: `OK:ENVIADA_A_PROVEEDOR:nueva=true`. Si cualquiera de los cuatro intentos
  se pagó, son dos pagos de Bs 6.000 (regla 91.3, 91.1.4). Con tres respuestas la orden queda `EN_PROCESO` (correcto).
- Ningún control de la base lo frena: `fn_des_validar_cuenta_destino` (R-DES-07) solo cubre CANCELADA/ANULACION_PENDIENTE, y
  «una orden viva por entrega» no cuenta una RECHAZADA.
- Hoy no mueve plata (anotar a mano → 410; no hay webhook ni trabajo que reintente). Corrección sugerida: si algún intento
  quedó `TIMEOUT`/`PENDIENTE`, agotar intentos lleva a un estado de conciliación (p. ej. `ANULACION_PENDIENTE` o equivalente)
  que exige la confirmación del proveedor antes de liberar; y la misma regla en la base (no `RECHAZADA` con un intento
  `TIMEOUT` abierto). Con su prueba roja→verde en los tres niveles.

### R10-34 · BAJA (otro carril) · CI rojo en «Catálogo de operaciones sin divergencia»
- `ci_pasos` 14/15: el espejo `apps/backoffice/src/app/rutas/sistemas/operaciones/dominio/operaciones.json` no tiene
  `EN_REVISION` ni el texto de P-25b (2 líneas). EJEC-10 lo declara fuera de su lote y deja el parche
  (`h15-apps-backoffice-operaciones.patch`). Mientras no lo aplique el dueño de `apps/backoffice`, la rama no pasa CI.

### R10-35 · BAJA (otro carril) · R10-26 residual: ninguna interfaz pide la evidencia de P-25/P-25b
- Ni `origin/claude/mvp-ejec15-portal-stepup-v2` ni ninguna rama de backoffice referencia `VERIFICAR_CUENTA_DESTINO`,
  `verificacion-operador` ni `EN_REVISION` (`git grep` sobre `apps/` y `clientes/`). Servidor y contrato están listos; en
  la práctica nadie puede verificar ni revisar una cuenta hasta que exista la pantalla. Además, EJEC-13 H7 quedó `A MEDIAS`
  (`ci_pasos` 14/15 en su rama) y ninguna de las dos ramas está integrada.

### R10-36 · INFO
- El pacto `identidad-entregas-step-up-verificar-cuenta-destino.json` sigue en «PROPUESTA DEL CONSUMIDOR … identidad todavía
  no emite» y su `garantias` nombra `ContratoVerificarCuentaDestinoTest.java` (la prueba real es
  `StepUpVerificarCuentaDestinoContratoTest.java`); la prueba del productor no lee el pacto sino una copia del verificador
  (`VerificadoresDeReferencia.Entregas`). Hoy coinciden; si uno cambia, nada lo detecta en CI cruzado.
- Ping-pong: A rechaza → B (revisión) rechaza → el titular vuelve a pedir → **A** puede revisar la de B y verificar
  (`aRevisaLaDeB=OK:VERIFICADA:true`, 3 decisiones). Cumple P-25b literal («distinto del que rechazó» la decisión revisada) y
  verificar con un solo operador ya era P-25; queda anotado por si Pablo quiere excluir a todo operador que rechazó antes.
  Los pedidos de revisión no tienen tope (cada uno deja bitácora y evento).
- `fk_verificacion_cuenta_destino_revisa_a_id ... ON DELETE SET NULL ON UPDATE CASCADE` sobre una tabla append-only: inerte
  (UPDATE/DELETE revocados y con trigger), pero contradictorio.

## Estado consolidado (7.ª pasada)
- Cerrados: R10-26 (contrato), R10-27, R10-28 (lo pedido), R10-29, R10-30, R10-31; antes R10-21/22/23/25, B6.
- Abiertos: **R10-33 (Media, latente)**; R10-34, R10-35 (Baja, otros carriles); R10-10 (Baja, de antes). Info: R10-36, R10-32, R10-12, R10-13, R10-19.

## No cubierto
- P-25/P-25b de punta a punta con identidad real emitiendo y entregas real consumiendo en runtime (dos servicios levantados):
  no lo levanté; el contrato se comparó por lectura y por las pruebas de cada lado (productor contra copia del verificador,
  consumidor contra emisor doble).
- Migración en caliente desde el esquema de `f72f4580` (retiro de `uq_verificacion_cuenta_destino_cuenta_destino_id` con
  datos existentes): solo apliqué sobre base limpia ×2.
- Reintento automático real tras un `TIMEOUT` (no existe trabajo que reenvíe al proveedor); R10-33 se ejercitó anotando
  respuestas con el caso de uso, no con un webhook.
- UI (portal/backoffice) y `dart analyze`: no corridos.

---

## 6.ª pasada (histórico)

**Veredicto de la 6.ª pasada:** FAIL — 0 altas · 3 medias (R10-26, R10-27, R10-28) · 3 bajas · 1 info — REV10 6.ª pasada sobre `f72f4580`

> **6.ª PASADA (cerrada) sobre `origin/claude/mvp-ejec10-entregas-stepup` @ `f72f4580`** (diff `5d022fee..f72f4580`),
> contra `origin/claude/nice-mayer-29szbv`. Pasadas 1–5: `docs/trabajo/2026-12-01-rev10-entregas/INFORME.md`.
> Revisora independiente: no escribí el código. Mis pruebas de ataque corrieron en un worktree local de `f72f4580` y se
> borraron después; su fuente queda en `evidencia/*.java.txt`. No toqué la rama de EJEC-10 ni código de producción.

## Pruebas que corrí yo (entorno: dockerd en la nube, Postgres 16 por Testcontainers, `sql/aplicar.sql` rc=0 en 127.0.0.1:5433 para jOOQ)

| Corrida | Resultado | Evidencia |
|---|---|---|
| `ci_pasos.sh` sobre `f72f4580` (árbol commiteado) | **PASS** · «FALLOS: ninguno», 15/15 `exit=0` | `evidencia/ci_pasos-f72f4580.txt` |
| entregas `test webTest integrationTest --rerun-tasks` | **PASS** · 62 / 100 / 169, 0 fallas, 0 omitidas (coincide con el REPORTE) | `evidencia/regresion-entregas-f72f4580.txt` |
| núcleo `test webTest integrationTest --rerun-tasks` | **PASS** · 112 / 119 / 528, 0 fallas, 0 omitidas | `evidencia/regresion-nucleo-f72f4580.txt` |
| Ataques a P-25 (`CU18Rev10P25AtaqueTest`, mía) | 3 PASS, 1 FAIL esperado → R10-29 | `evidencia/r26-ataque-p25*.txt` |
| Desenlace desconocido fuera de la lista (`CU28Rev10DesconocidoTest`, mía) | 2 FAIL → R10-28 | `evidencia/r28-desenlace-desconocido*.txt` |

## Veredicto por ítem pedido

| Ítem | Veredicto | Base |
|---|---|---|
| R10-21 (anular con evidencia v2 real) | **PASS** (cerrado en la 5.ª; sigue verde en la regresión) | regresión entregas |
| R10-23 · TIMEOUT / GATEWAY_TIMEOUT | **PASS** en lo pedido: el intento se graba `TIMEOUT` y la anulación queda `ANULACION_PENDIENTE` (`CU28AnulacionTimeoutTest` en la regresión) | regresión |
| R10-23 · residual | **FAIL → R10-28**: cualquier otro código (o ninguno) sigue valiendo como «el proveedor contestó que no pagó» | `r28` |
| R10-25 (otro operador retoma ANULACION_PENDIENTE) | **PASS**: cuatro ojos + evidencia propia atada a la orden (`CU28AnularOrden.java:119-126`); verde en la regresión | lectura + regresión |
| B6 (evidencia atada a la ORDEN) | **PASS** en entregas (`CU28AnularOrden.java:164-180`, `CU28AnulacionStepUpTest` verde). Residual de documentación en identidad → R10-31 | lectura + regresión |
| P-25 · operador sin permiso / participante | **PASS**: 403 AP-CU18-11 antes de la base; `@Permiso("VERIFICACION_RESOLVER")` en el método (la guardia usa la del método antes que la de la clase, `GuardiaDePermiso.java:97-104`) | regresión |
| P-25 · autoverificación del titular | **PASS**: AP-CU18-10 y R-DES-08 en la base (trigger `fn_des_verificacion_por_operador`) | regresión |
| P-25 · step-up de otro acto / recurso / con monto / vencido / de otro / reusado | **PASS**: AP-CU18-08/09 (`CU18VerificacionPorOperadorRechazosTest`, `jtiReusado`) | regresión |
| P-25 · doble verificación concurrente (dos operadores) | **PASS**: 1 decisión, 1 bitácora, 1 evento; el otro recibe 409 AP-CU18-12 (carrera forzada con el lock retenido y 2 pedidos esperando) | `r26` |
| P-25 · misma clave concurrente | **FAIL → R10-29 (Baja)** | `r26` |
| P-25 · replay de la clave | PASS en efecto (no escribe) · **R10-30 (Baja)** en semántica | `r26` |
| P-25 · cambio de cuenta + desembolso inmediato | **PASS**: recién verificada, `fn_des_cuenta_no_apta` = `EN_ENFRIAMIENTO` (24 h); una cuenta nueva nace PENDIENTE | `r26` |
| P-25 · PII en logs | **PASS**: el log de CU-18 lleva solo ids; 0 apariciones de número, nombre, documento, motivo o JWT en los system-out | `r26` |
| P-25 · uso real con identidad | **FAIL → R10-26** | lectura de EJEC-13 |

## Hallazgos

### R10-26 · MEDIA · P-25 no tiene quién emita su evidencia: hoy nadie puede verificar una cuenta (y sin eso nadie cobra)
- `CU18VerificarPorOperador.java:102-103` exige `VERIFICAR_CUENTA_DESTINO` sin monto; `EvidenciaDeStepUpJwt.java:98-102` rechaza si trae monto.
- Identidad (`origin/claude/mvp-ejec13-stepup-v2` @`7d01687a`, `AtaduraDeEvidencia.java:37-44` y `:67-72`): el acto no está en
  `AUDIENCIA_DEL_ACTO`, y para toda audiencia que no sea la de gobierno **exige** recurso, monto y moneda (invariante del
  constructor, REV-13 B1). El portal (`origin/claude/mvp-ejec15-portal-stepup-v2`, `paso-de-seguridad-v2.ts`) tampoco lo conoce,
  y su `AtaduraDeDinero` exige monto.
- Reproducción (lectura): pedir a identidad un desafío `ADMIN, aportaya-entregas, VERIFICAR_CUENTA_DESTINO, recurso=<cuenta>`
  sin monto → AP-CU04-12; con monto → entregas lo rechaza (AP-CU18-09). No hay combinación válida.
- Está **declarado** en el REPORTE (doble del emisor, regla 65), pero es el mismo hueco que R10-22 (Media), y P-25 era la
  condición para que «alguien pueda cobrar» (REPORTE de `nice-mayer`, l.95/123). No se puede habilitar hasta que EJEC-13 cambie
  una invariante endurecida y el portal agregue la pantalla. Corrección: coordinar con EJEC-13 (acto sin monto para
  `aportaya-entregas`) + prueba de contrato productor/consumidor (regla 98.1.4).

### R10-27 · MEDIA · Una RECHAZADA bloquea para siempre esa cuenta bancaria real, por decisión de un solo operador y sin revisión
- `uq_verificacion_cuenta_destino_cuenta_destino_id` + `CU18VerificarPorOperador.java:99-101` (409 AP-CU18-12): no se vuelve a decidir.
- El escape declarado («el titular registra otra cuenta», en las «Decisiones» del REPORTE y en el mensaje de `YaDecidida`) **no
  funciona** para la misma cuenta real: `CU18RegistrarCuentaDestino.java:96-99` devuelve la fila existente por `uq_cuenta_benef_hash`.
- Reproducción (`r26`, `verificadaNoCobraYRechazadaBloqueaLaCuentaReal`): un operador rechaza → el titular re-registra el mismo
  número → `cuentaId igual=true estado=RECHAZADA`; un segundo operador intenta revisar → `AP-CU18-12`.
- Impacto: un rechazo erróneo o malicioso de UN operador deja al beneficiario sin poder cobrar en su cuenta (tiene que abrir otra
  en el banco). Rechazar no tiene cuatro ojos ni apelación (regla 91.4.3; regla 00 §1.7: la ambigüedad se resolvió con una
  premisa falsa). Corrección: una ruta de revisión (segundo operador / apelación) que permita una nueva decisión append-only, o
  una decisión explícita de Pablo registrada como P-25b.

### R10-28 · MEDIA (latente; bloqueante para habilitar el webhook del proveedor) · R10-23 residual: el «desenlace desconocido» es una lista blanca que falla abierto
- `ReintentoDeDesembolso.java:38` y `:44`: solo `TIMEOUT`/`GATEWAY_TIMEOUT` → `TIMEOUT`; **cualquier otro código, o `null`** → `FALLIDO`,
  es decir «el proveedor dijo que no pagó». `codigoError` es texto libre y nulable en el contrato (`entregas.yaml`,
  `EntradaRespuestaDesembolso`), y no hay contrato del proveedor (P-14).
- Reproducción (`r28`): orden emitida, respuesta `exitoso=false` con `codigoError=null` o `SIN_RESPUESTA`, cuenta degradada →
  RETENIDA/FALLIDO; proveedor «no sabe»; anular → **CANCELADA**, `claves al proveedor=[]`. Es el doble pago de R10-23 por otra puerta.
- Hoy no mueve plata (la anotación manual devuelve 410; no hay webhook). Corrección: invertir la lista — `FALLIDO` solo para
  los códigos que el proveedor documenta como «no ejecutada» (p. ej. `DEFINITIVOS`); todo lo demás, `TIMEOUT`.

### R10-29 · BAJA · La misma Idempotency-Key concurrente devuelve 409 en vez de la decisión
- `CU18VerificarPorOperador.java:90-101`: `porClave` se lee ANTES del `FOR UPDATE`; el segundo pedido espera el lock, ve la cuenta
  decidida y lanza `YaDecidida`. Reproducción (`r26`, `mismaClaveConcurrente`): `[ERR:AP-CU18-12, OK:VERIFICADA:true]`.
- No duplica nada (1 decisión, 1 bitácora, 1 evento), pero el cliente que reintentó su propio pedido recibe un error.
  Corrección: volver a mirar `porClave` después de `bloquear`.

### R10-30 · BAJA · El replay de la clave no está atado al actor ni al cuerpo
- `CU18VerificarPorOperador.java:90-93` y `:162-167`: otro operador (o el titular con sesión BACKOFFICE), con la misma clave,
  **otra** decisión y **sin evidencia**, recibe 200 con la decisión guardada (`r26`: `OK:VERIFICADA:false` en los dos casos). No
  escribe ni gasta, pero contradice la convención (misma clave con otro cuerpo = 409/422) y le devuelve «200 VERIFICADA» a
  quien pidió RECHAZADA. Corrección: comparar `verificada_por` y `decision` en el reintento.

### R10-31 · BAJA (otro carril) · B6: identidad sigue documentando `recurso = la entrega` para ANULAR_DESEMBOLSO
- `identidad.yaml` l.2549 y el comentario de `AtaduraDeEvidencia.java:40` en EJEC-13 @`7d01687a`. Entregas 2.8.0 lo declara
  incompatible y `step-up-jwt.md` está al día; un cliente que siga a identidad recibe AP-CU28-20. Se corrige en EJEC-13.

### R10-32 · INFO
- `motivo` es texto libre (10–300) y va a `comun.bitacora_evento.motivo` y a `verificacion_cuenta_destino`; el mensaje pide «sin el
  número de la cuenta», pero nada lo impide (no llega a los logs).
- La retoma de R10-25 por otro operador queda solo en el log de aplicación y en el consumo del `jti`; `anulada_por` sigue siendo
  quien la pidió. Es aceptable; queda anotado para auditoría.

## Estado consolidado (6.ª pasada)
- Cerrados: R10-21, R10-22 (en la 5.ª), R10-23 en lo pedido (TIMEOUT), R10-25, B6 en entregas.
- Abiertos: **R10-26 (Media)**, **R10-27 (Media)**, **R10-28 (Media, latente)**, R10-29/R10-30 (Baja), R10-31 (Baja, EJEC-13),
  R10-10 (Baja, de antes). Info: R10-32, R10-12, R10-13, R10-19.

## No cubierto
- P-25 con identidad y portal reales en runtime: BLOCKED (identidad no emite el acto; R10-26). No levanté gateway ni backoffice.
- No reproduje R10-25 con una prueba propia: se apoya en la regresión verde y en la lectura del código.
- Reintento automático tras un intento `TIMEOUT` (¿se reenvía al proveedor con la misma clave?): no ejercitado; es preexistente.
- `dart analyze` del cliente: no corrido (sin SDK), igual que en EJEC-10.
