# Revisión REV-C — PR #588 (CORR-C: mercado de turnos + pestaña Tienda)

> **VEREDICTO VIGENTE (pasada 3, `008e19bcc`): PASS** — 0 Bloqueantes · 0 Altas · 0 Medias · 2 Bajas abiertas (R-C-13 anotada, R-C-14). **Condición de merge**: el PR está `CONFLICTING` con `dev`; resolver como dice [Pasada 3](#pasada-3--008e19bcc).
>
> Pasada 2 (`113c263bd`): FAIL — 0 Bloqueantes · 1 Alta · 2 Medias · 3 Bajas.
>
> Pasada 1 (`315454052`): FAIL — 0 Bloqueantes · 0 Altas · 4 Medias · 3 Bajas.

- Fecha: 2026-12-03 (Mac) · Revisora: REV-C (no escribió el código) · Objeto: `origin/claude/corr-c-marketplace` @ `315454052` contra `origin/dev`
- Insumos: `PLAN.md` / `INVENTARIO.md` (BR-04, BR-05, BR-06) / `PREGUNTAS.md` de `origin/claude/correcciones-pre-build`; `PLAN.md`, `REPORTE.md` y `evidencia/` de la ejecutora.
- Entorno: `tokens.dart` generado con `node packages/tokens/scripts/a-dart.mjs`; clientes Dart con `./gradlew generateOpenApiClients` + `apps/movil/scripts/generar-clientes.sh`. Nada de eso se commitea (la regeneración dejó una deriva **previa y ajena al PR** en `clientes/dart/{nucleo-financiero,organizador}/lib/*.dart`, que se revirtió). Todo Flutter/Dart pasó por el candado `/tmp/pasanaku-flutter.lock`. Sin navegador. Las pruebas adversariales se escribieron en `apps/movil/test/rev_c/`, se corrieron y se borraron; copia literal en `evidencia-rev/rev_c_test.dart.txt`.

## Lo que se reprodujo y está bien

| Qué | Evidencia | Resultado |
|---|---|---|
| Causa del BR-04: `94b25c7a9` reemplazó `AccesoAlTraspaso` por `AccesoALaSubasta` en `VistaDelGrupo`; `d445f620e` borró la subasta sin reponer el traspaso | `git show 94b25c7a9 -- …/seccion_del_grupo.dart`, `git show --stat d445f620e` | confirmado |
| La subasta no reaparece: `grep -rni "subasta\|puja" apps/movil/lib` solo encuentra el comentario de `seccion_del_grupo.dart:130` | grep | PASS |
| Ninguna regla de CU-64 cambió: el PR no toca `servicios/`, `pantalla_traspaso*`, ni `acceso_al_traspaso.dart` | `git diff --stat origin/dev...` | PASS |
| La puerta navega al traspaso de **su** cupo (no al de otro integrante) y no aparece sin cupo propio ni si el detalle falla | `traspaso_desde_el_grupo_test.dart` dentro de la regresión | PASS |
| Índices de la barra: `/identidad/perfil` y `/soporte/ayuda` → Perfil (4); `/billetera/extracto` → Movimientos (3); `/alianzas/tienda` → Tienda (2); `/pasanaku/mi-estado` → Grupos (1). No quedan `goBranch` ni índices fijos a la rama vieja; `enlaces_profundos.dart` no tiene clave de tienda | `evidencia-rev/r1-r4-adversariales.txt` (IDX) | PASS |
| Tienda con sesión en 320 px y letra ×2, claro y oscuro: sin excepción de layout; pestaña con nombre accesible «Tienda», `isButton` + `isSelected`; guías de contraste, área táctil 48/44 y etiqueta de tocables en PASS | `evidencia-rev/r1-r4-adversariales.txt` (SEM, GUIDE) | PASS |
| La tienda no llama a red (sin proveedor ni cliente) y no promete precio, pago ni saldo | lectura de `pantalla_tienda.dart` + test de la ejecutora corrido | PASS |
| Regresión de navegación, shell, deep links, tienda y grupo (28 archivos) | `evidencia-rev/regresion-navegacion.txt` | 196 verdes; 8 rojos son **capturas que escriben PNG de evidencia** («Could not be compared against non-existent file»): `ENVIRONMENT`, no regresión |
| `dart analyze --fatal-infos` (movil y diseno_flutter) y `verificar_frontend.py movil` | `evidencia-rev/gates.txt` | PASS |

## Hallazgos

### R-C-01 — Media — La puerta «Traspasar mi cupo» aparece donde CU-64 no aplica
- **Regla de CU-64** (servidor): solo se traspasa un cupo `OCUPADO` cuyo turno **no** se cobró (`servicios/grupos/.../dominio/TraspasoAdmisible.java:27`, revalidado en `CU64TraspasarCupo.java:157`). `debeFirmar` = cupo `RESERVADO` (`grupos.yaml:1536-1546`).
- **Lo que hace la app**: `acceso_al_traspaso.dart:19-27` solo mira `soyYo && cupoId != null && estado != LIBRE`; `seccion_del_grupo.dart:132` la monta sin mirar el estado del grupo.
- **Reproducción** (`evidencia-rev/r1-r4-adversariales.txt`, grupo R1): la puerta se ve con integrante `PENDIENTE_FIRMA` + `debeFirmar` (cupo RESERVADO) y con grupo `FINALIZADO`, `CANCELADO` y `DISUELTO_ANTICIPADAMENTE`. Cuatro rojos: `Expected: no matching candidates / Actual: Found 1 widget with key 'traspasar-mi-cupo'`. La persona recorre los tres pasos del traspaso y recién al confirmar recibe AP-CU64-01.
- **Corrección**: ocultar la puerta cuando el propio integrante no está `FIRMADO` y cuando el grupo está en un estado terminal (FINALIZADO, CANCELADO, DISUELTO_ANTICIPADAMENTE; SUSPENDIDO a confirmar), con un test por caso. Si se decide que la puerta se muestre igual y el servidor explique, registrarlo como decisión y que la pantalla del traspaso lo diga **antes** del primer paso. El «turno ya cobrado» no viene en el detalle: dejarlo declarado como no cubierto.

### R-C-02 — Media — El botón del QR deja de estar en el centro
- `barra_pestanas.dart:132` parte con `mitad = ceil(destinos/2)`: con 5 destinos quedan 3 a la izquierda y 2 a la derecha. `shell.dart:49-55` agrega «Tienda» como tercer destino.
- **Reproducción** (`r1-r4-adversariales.txt`, grupo R2, misma barra con 4 y 5 destinos): desvío del centro del QR respecto del centro de la barra **0,0 px con 4 destinos → 24,7 px (320), 28,0 px (360), 32,3 px (412) con 5**. ADR-053/A6 y el propio doc de la barra (`barra_pestanas.dart:21-22`) piden el círculo «en el medio». A-C2 del plan lo registra como supuesto, pero el PR lo deja roto.
- **Corrección**: con 4 destinos la simetría es 2+QR+2. O la Tienda reemplaza a otro destino, o la barra pasa a 6 destinos simétricos (3+QR+3, lo que hoy rechaza el `assert` de `barra_pestanas.dart:112`), o se decide con Pablo y se registra. Agregar un test geométrico «centro del QR = centro de la barra».

### R-C-03 — Media — Cambio visual de la barra marcado HECHO sin prueba visual ni medición de etiquetas
- `PLAN.md:41` y `:46` marcan H2 / H2.S1.M2 `HECHO` y el CA de H2 promete «claro y oscuro», pero el `REPORTE.md` reconoce «Sin capturas por viewport». La regla 95.7.1 / 80.6 exige capturas en tres viewports y ambos temas para declarar terminado un cambio visual; el test «en oscuro también se dibuja» solo comprueba que no explote.
- **Riesgo concreto medido**: el ancho por columna de la barra baja de 59,2 a 49,3 px a 320 px (−17 %) y de 77,6 a 64,7 a 412 (`r1-r4-adversariales.txt`, `anchoMovimientos`). Como la etiqueta no puede crecer más que su columna (`barra_pestanas_escala.dart`) y `FittedBox` la achica (`barra_pestanas_destino.dart:107`), con 6 casilleros «Movimientos» se dibuja más chica que en `dev` en todos los anchos, y la letra grande del sistema no la agranda. Las medidas de alto en `flutter test` usan la fuente de pruebas y **no** representan la fuente real: hace falta la captura real para decidir si queda legible.
- **Corrección**: capturas reales (320/360/412, claro y oscuro, letra 1× y 2×) de la barra con Tienda seleccionada, mirarlas, y bajar H2 a `A MEDIAS` hasta tenerlas.

### R-C-04 — Media (diseño, regla 91) — La propuesta de contrato deja dinero sin dueño en la carrera entrega/vencimiento y operaciones de dinero sin clave de idempotencia
- `evidencia/propuesta-contrato-tienda.md:114-115`: «vence y confirma a la vez: gana el primer `UPDATE`». Si gana el vencimiento, el aliado **ya entregó** el producto y no cobra: no hay compensación, ni estado en `publicidad` que lo refleje, ni a quién se le reclama. `:76-77` devuelve `PAGADA` sin decir qué pasa si `pagarAlAliado` falla después (saga sin compensación declarada, regla 98.3.2).
- `:22` dice que la liberación por vencimiento es «sin código nuevo», pero `:91` exige devolver el stock y pasar la compra a `LIBERADA` en `publicidad`: eso necesita un evento de núcleo → publicidad (outbox + consumidor idempotente) que no está diseñado.
- `:74-79`: `confirmarEntregaDeCompra` y `cancelarCompra` no declaran `Idempotency-Key`/`clave_idempotencia` (regla 91.1.4: toda operación de dinero la lleva). `pagarAlAliado` (`:82-84`) es idempotente por `retencionId`, lo que es defendible si se escribe como `UNIQUE` en base.
- Lo demás cumple: importes como cadena con `moneda`, retención sin asiento (coherente con CU-13, `nucleo-financiero.yaml:310-312`), asiento de ejecución cuadrado, reversa por contra-asiento, `UNIQUE(clave_idempotencia)`, redondeo `HALF_EVEN` con residuo asignado, saldo desde el mayor, organizador fuera del flujo.
- **Corrección**: en el diseño, (a) la confirmación de entrega **cierra** la retención en la misma operación (o la extiende) antes de responder `PAGADA`, de modo que el vencimiento no pueda ganarle a una entrega confirmada; (b) evento `retencion.liberada` → `publicidad` para stock y estado; (c) clave de idempotencia en confirmar y cancelar.

### R-C-05 — Baja — El tutorial sigue describiendo la barra vieja
- `apps/movil/lib/pantallas/soporte/catalogo/primeros_pasos.dart:41`: «Inicio, Grupos, Movimientos, Perfil y Ayuda», anclado a `shell.pestanas`. No nombra Tienda (y Ayuda ya no está en la barra: deuda previa). Fuera del alcance declarado; anotarlo o agregarlo al plan.

### R-C-06 — Baja — La tienda afirma un hecho que no consulta
- `textos_de_la_tienda.dart:10-11`: «Todavía no hay ningún aliado publicado». La pantalla no pregunta nada al servidor; `publicidad.socio_comercial` puede tener aliados ACTIVOS en TEST. Más honesto: «Todavía no podés ver a los aliados desde la app».

### R-C-07 — Baja — El nombre del test promete más de lo que verifica
- `traspaso_desde_el_grupo_test.dart:144`: «el detalle falla: hay error accionable y no hay puerta» solo afirma que no hay puerta. Agregar la aserción del error accionable o renombrar.

## Alcance y reglas

- Diff limitado a `apps/movil/lib/{navegacion,pantallas/alianzas,pantallas/pasanaku/seccion_del_grupo.dart}`, tests, `packages/diseno_flutter/lib/atomos/iconos_de_marca.dart` y `docs/`: coincide con el IN del plan. Sin `TODO`, sin tests borrados ni debilitados (el cambio de `pestanas_test.dart` sube la aserción y agrega una), datos de test declarados sintéticos.
- Peldaños de la ejecutora: TESTED declarado con honestidad; la sobreafirmación está solo en el `HECHO` visual (R-C-03).

## Qué tiene que corregir la ejecutora para el PASS

1. R-C-01: filtrar la puerta por estado del integrante y del grupo, con tests.
2. R-C-02: QR centrado (o decisión registrada con Pablo) con test geométrico.
3. R-C-03: capturas reales 320/360/412 × claro/oscuro × letra 1×/2×, inspeccionadas; hasta entonces H2 `A MEDIAS`.
4. R-C-04: corregir el diseño (carrera, evento de liberación, idempotencia).
5. Las Bajas: corregir o anotar en el reporte.

## No cubierto por esta revisión

- Sin dispositivo ni navegador: no hay capturas propias; la legibilidad real de las etiquetas queda sin observar (R-C-03).
- Lector de pantalla real (VoiceOver/TalkBack): solo el árbol semántico de `flutter test`.
- Goldens de Linux (`transiciones_golden_test`, `pautas_publicas_golden_test`): no se corren en Mac.
- El flujo de traspaso contra el servidor real de `grupos` (TEST) no se ejercitó.

---

## Pasada 2 — `113c263bd` (correcciones + catálogo de aliados)

> **VEREDICTO: FAIL** — 0 Bloqueantes · **1 Alta** (R-C-08) · **2 Medias** (R-C-09, R-C-10) · 3 Bajas (R-C-11..13).

- Fecha: 2026-12-03 (Mac) · Objeto: `origin/claude/corr-c-marketplace` @ `113c263bd`, mergeado a esta rama sin tocar el código.
- Entorno: Postgres efímero propio (`postgres:16`, `revc-pg`, puerto 55491) bajo `/tmp/pasanaku-docker.lock`, borrado al terminar; Flutter y Dart bajo `flock.py`; clientes con `generateOpenApiClients` + `generar-clientes.sh`, sin commitear. Se revirtieron la deriva previa de `clientes/dart/{nucleo-financiero,organizador}` y el catálogo de datos que regeneró el gate. Evidencia en `evidencia-rev/pasada-2/`.

### Re-verificación de R-C-01..07

| ID | Estado | Evidencia |
|---|---|---|
| R-C-01 | **CERRADO**. `acceso_al_traspaso.dart` exige `FIRMADO` y excluye FINALIZADO, CANCELADO y DISUELTO_ANTICIPADAMENTE. Mis 5 pruebas R1 ya no fallan, y la ejecutora sumó 3 casos propios | `p2-app.txt` (rev_c R1 sin rojos) |
| R-C-02 | **CERRADO**. QR centrado: desvío 0,0 px a 320, 360 y 412 (`pesosDeCasilleros`). **Pero abre R-C-09** | `p2-app.txt` (MEDIDA) |
| R-C-03 | **CERRADO**. Saqué yo las 16 capturas con fuentes reales y miré 4: tienda 320 claro ×2, tienda 320 oscuro ×1, detalle 360 oscuro ×2 y detalle 360 claro ×1. Son legibles, no hay desbordes y el botón apagado muestra su motivo | `p2-app.txt` |
| R-C-04 | **CERRADO** en el diseño: la carrera se resuelve con la marca `ejecucion_pendiente` y `COMPRA_VENCIDA`, la liberación publica `retencion_liberada` por outbox, y confirmar y cancelar llevan `Idempotency-Key`. Queda la Baja R-C-13 | `evidencia/propuesta-contrato-tienda.md` |
| R-C-05 | CERRADO. `primeros_pasos.dart:41` ya nombra la Tienda | diff |
| R-C-06 | CERRADO. El texto ya no afirma que no haya aliados | `textos_de_la_tienda.dart` |
| R-C-07 | CERRADO. `traspaso_desde_el_grupo_test.dart:156` ahora afirma `EstadoError` | diff |

### Lo nuevo que se reprodujo y está bien

- **Esquema (97.1–97.3).** `python3 scripts/generar_ddl.py` y después `git diff -- sql/`: vacío, así que el DDL sale de la bóveda (`docs/entidades/14_publicidad_campanas.puml` + `docs/Restricciones.md`). `aplicar.sql` aplica sobre la base vacía (exit 0). Todos los índices y restricciones tienen nombre (`ix_publicacion_comercial_{catalogo,estado,pieza_creativa_id,socio_comercial_id}`, `ck_*`, `fk_*`). `precio NUMERIC(14,2) NOT NULL CHECK > 0` y `moneda CHAR(3) NOT NULL`. El plan de consulta del listado usa `ix_publicacion_comercial_catalogo`. jOOQ se regeneró contra esa base y los tests compilaron y corrieron: no hay deriva base ↔ ORM.
- **Semilla (97.4/97.6).** Corrí `sembrar_dev.sql` dos veces: 3 socios, 5 piezas y 5 publicaciones, y el `xmin` máximo no cambia en la segunda corrida (no escribió nada). Es sintética y declarada (`"sintetico": true`, `apto_produccion: false`, procedencia con fuente, fecha y licencia, prefijo `DEMO-ALIADO-`, dominio `.invalid`) y solo corre en dev (exige `app.entorno='dev'`).
- **Consultas.** 0 huérfanas, 0 ids duplicados, 5 publicadas en BOB. Grants: `svc_publicidad` I/S/U, `rol_auditor` solo S; ningún otro servicio tiene acceso.
- **API (96).** Paginación con cursor `(vigente_desde, id)` descendente, desempate por id y `limite` de 1 a 50. Cursor a medias → 400; sin sesión → 401; otro rol → 403; lo que no está a la venta → 404 sin decir por qué. No expone documento ni contacto del socio. El contrato 1.1.0 es aditivo, y el servidor implementa la interfaz generada desde el OpenAPI (el patrón del repo). webTest + integrationTest de publicidad: **29/29** en verde (Catalogo 5+6, Seguridad 6, Listados 5, CU-113/114 y segregación 10). El gateway enruta `/api/v1/publicidad/**` → `publicidad` (`rutas.yml:148-151`) y `generar_gateway.py --verificar` da exit 0.
- **App.** `test/alianzas/tienda_test.dart` cubre los cuatro estados más sin permiso, inválido, paginación con fallo parcial, el detalle y el 404. La regresión de navegación y tienda da 134 en verde. `dart analyze --fatal-infos` (movil y diseno_flutter) y `verificar_frontend.py` pasan, y las pruebas de la barra en diseno_flutter dan 21/21.
- **Dinero escondido: ninguno.** El diff no agrega operaciones `post|put|patch|delete` a `publicidad.yaml` ni llamadas a billetera, retención o núcleo. El botón `tienda-comprar` tiene `onPressed: null` (`pantalla_publicacion.dart:114`).

### Hallazgos de la pasada 2

#### R-C-08 — Alta — El CI del PR está en rojo por gates de la bóveda que rompe el propio PR
- `gh pr checks 588` marca **fail** en «La boveda y el esquema no divergen» y en «Bóveda, seguridad, carriles y despliegue coherentes». Lo reproduje local (`p2-gates-boveda.txt`):
  - `verificar_boveda.py` → **2 FALLAS**: (a) ningún caso de uso cita `R-PUB-07`; (b) cifras desfasadas: README.md y `planes/00`, `01`, `02` y `05` todavía dicen 366 tablas y 206 restricciones, y ahora son 367 y 207.
  - `verificar_seguridad.py` → 1 FALLA: `docs/Seguridad.md` dice 206 restricciones y son 207 (log del CI, job 144780733503).
  - `catalogo_de_datos.py --escribir` deja diff en `docs/catalogo-de-datos.md` y en `catalogo-datos.json`, porque no se regeneraron con la tabla nueva. Eso hace fallar el paso 6i del CI.
- Causa raíz común: el catálogo no tiene caso de uso en la bóveda. Las dos operaciones nuevas (`publicidad.yaml:74,106`) no llevan código CU, y el propio contrato dice «un caso de uso = una operacion, con el codigo CU en el operationId».
- **Corrección**: crear el CU del catálogo en la bóveda (o citar R-PUB-07 desde uno existente) y poner su código en los dos `operationId`; actualizar las cifras; regenerar el catálogo de datos; `gh pr checks 588` en verde.

#### R-C-09 — Media — El arreglo del QR dejó los tres destinos de la izquierda por debajo del área táctil mínima
- `barra_pestanas_pildora.dart:11-19` reparte el ancho con pesos 10·10·10 | 12 | 15·15 (sobre 72). Cada destino de la izquierda (Inicio, Grupos, Tienda) mide **41,1 px** a 320 px. Por cálculo da 46,7 a 360 y 53,9 a 412. El token de la casa es `Tactil.minimo = 48` (`tokens.dart:244`).
- **Reproducción**: R3 sobre el shell real a 320 px (`p2-app.txt`): `androidTapTargetGuideline` da FAIL `label: "Inicio" … found Size(41.1, 72.0)`, y también falla el mínimo de 44 de iOS. En la pasada 1, con columnas iguales de 49,3 px, las dos guías daban PASS: **es una regresión que mete este PR**.
- **Corrección**: centrar el QR sin achicar ningún destino por debajo de 48 px: columnas iguales con el QR superpuesto en el centro, 3+QR+3, o 4 destinos. Sumar `androidTapTargetGuideline` a 320 px en `barra_pestanas_centro_test.dart`.

#### R-C-10 — Media — La base acepta monedas que el contrato no puede serializar: una sola fila tira la página entera
- `sql/40_reglas/restricciones.sql:4172` deja pasar cualquier `^[A-Z]{3}$`, pero el contrato `Dinero.moneda` es `enum [BOB, USD]` (`publicidad.yaml:576`) y `CatalogoDeAliadosWeb.java:57` hace `Dinero.MonedaEnum.fromValue(...)`, que lanza con cualquier otra moneda.
- **Reproducción**: la base aceptó `INSERT … moneda 'EUR'` en `publicacion_comercial` (`p2-esquema-semilla-consultas.txt`, «la_base_acepta_moneda_fuera_del_enum_del_contrato = EUR»). Con esa fila PUBLICADA, `listarCatalogoDeAliados` le da 500 a todos (regla 96.2.4) en vez de dejar afuera solo esa oferta. Además la tabla, la ficha y la app dicen «precio en bolivianos» (`textos_de_la_tienda.dart`, `intro`) mientras el contrato admite USD.
- **Corrección**: que la base y la bóveda tengan la misma invariante que el contrato (`CHECK (moneda IN ('BOB','USD'))`, o solo `'BOB'` si el catálogo es en bolivianos), con un test que intente insertar `EUR`, y que el texto de la app diga lo mismo que el contrato.

#### R-C-11 — Baja — El «nombre comercial» es en realidad la razón social
- `CatalogoDeAliadosRepositorio.java:26` devuelve `s.razon_social` como `aliado.nombre`, y el contrato lo describe como «nombre comercial». En un comercio unipersonal la razón social suele ser el nombre de una persona (respuesta mínima, 96.5.3). Corregir la descripción del contrato o modelar `nombre_comercial` en la bóveda.

#### R-C-12 — Baja — El texto de la compra futura
- `textos_de_la_tienda.dart` `compraProxima`: «Muy pronto podrás comprar con tu saldo». Es el texto literal de Pablo y no rompe nada, pero promete una función sin fecha y no está en voseo («vas a poder», como el resto de la app). Confirmarlo con Pablo.

#### R-C-13 — Baja (diseño) — Plazos de entrega que no entran en la retención de 7 días
- La retención dura 7 días fijos (propuesta §0), pero `entrega_estimada_dias` solo tiene `CHECK > 0`, y la semilla ya trae una oferta de 7 días (`seeders/dev/20-catalogo-aliados-demo.json`). Una oferta con plazo ≥ 7 días termina casi siempre en `COMPRA_VENCIDA`. Antes de H5: acotar el plazo (`< 7`) o atar el vencimiento a la oferta, y decidirlo con Pablo.

### CI del PR al cierre de esta pasada

| Check | Estado | ¿Del PR? |
|---|---|---|
| La boveda y el esquema no divergen | **fail** | **Sí** (R-C-08, reproducido local) |
| Bóveda, seguridad, carriles y despliegue coherentes | **fail** | **Sí** (`Seguridad.md` 206 vs 207) |
| Formato, reglas propias y compilación · Frontend Flutter y Angular | pending | sin resultado todavía |
| Base efímera · Esquema/semillas/humo · Contratos y clientes · Dependencias · OSV | pass | — |

### Qué tiene que corregir la ejecutora para el PASS
1. R-C-08: CU del catálogo en la bóveda, cifras y catálogo de datos regenerados, CI en verde.
2. R-C-09: QR centrado sin destinos por debajo de 48 px, con test de área táctil a 320.
3. R-C-10: la moneda en la base igual que en el contrato, con test.
4. Las Bajas: corregir o anotar.

### No cubierto (pasada 2)
- Los checks pendientes del CI («Formato, reglas propias y compilación» y «Frontend»).
- Sin prueba contra TEST: el catálogo solo se ejercitó contra mi base efímera y con dobles en la app.
- No corrieron `spotlessCheck`, `testBarrido` ni la suite completa de publicidad: solo los tests dirigidos.
- Lector de pantalla real: solo el árbol semántico.

---

## Pasada 3 — `008e19bcc`

> **VEREDICTO: PASS** — 0 Bloqueantes · 0 Altas · 0 Medias · 2 Bajas abiertas (R-C-13 anotada en el diseño, R-C-14 nueva).
> **Condición para mergear:** `gh pr view 588` → `mergeable: CONFLICTING` (`mergeStateStatus: DIRTY`), así que el CI no corre sobre `008e19bcc`. La resolución está abajo; la apliqué localmente y la verifiqué.

- Fecha: 2026-12-04 · Objeto: `origin/claude/corr-c-marketplace` @ `008e19bcc` (`02ab29f3e` con el código, `008e19bcc` solo docs), mergeado a esta rama sin tocar el código. Hice una prueba de merge con `origin/dev` sin commitearla (`git merge --no-commit`) y la descarté con `reset --hard` a mi HEAD. Base efímera `revc-pg`, ya borrada. Evidencia en `evidencia-rev/pasada-3/`.

### Cierre de los hallazgos de la pasada 2

| ID | Estado | Evidencia |
|---|---|---|
| R-C-08 | **CERRADO**. Hay ficha CU-138 en la bóveda, los dos `operationId` la citan (`publicidad.yaml`, `# CU-138`), cifras al día (117 CU · 342 entidades · 207 restricciones) y catálogo de datos regenerado. En la cabeza del PR, `generar_ddl.py` y `catalogo_de_datos.py --escribir` no dejan diff, y verificar_boveda, verificar_seguridad, criterios, narrativas, pruebas_web, flujos, carriles y `generar_gateway --verificar` dan exit 0. CI de `02ab29f3e`: el único rojo es «Release iOS» (BR-22, previo; no lo cuento) | `p3-boveda-cabeza-del-pr.txt`, `evidencia/rev-r-c-08-ci.txt` |
| R-C-09 | **CERRADO**. Barra Inicio · Grupos · [QR] · Tienda · Perfil con columnas iguales (se revirtieron los pesos, y `barra_pestanas*.dart` queda igual que `dev`). En el shell real a 320 px con letra 2×, cada destino mide **59,2 px**, las guías de área táctil de 48 y 44 dan **PASS** y el QR queda en el centro exacto (desvío 0,0 a 320, 360 y 412). El extracto sigue alcanzable: `/billetera/extracto` enciende Inicio (IDX), «Ver extracto» en Inicio (`cuerpo_de_saldo.dart:85`), el tutorial `billetera-movimientos`, el menú de escritorio de `dev` (Tu plata → Movimientos) y `pantalla_extracto_test`. La decisión de producto la confirma Pablo | `p3-app-arbol-mergeado.txt` (MEDIDA, SEM, GUIDE, IDX) |
| R-C-10 | **CERRADO**. `ck_publicacion_comercial_moneda CHECK (moneda = 'BOB')` y contrato `PrecioDelCatalogo.moneda enum [BOB]`. El mismo `INSERT … 'EUR'` de la pasada 2 ahora da `violates check constraint "ck_publicacion_comercial_moneda"` | `p3-base-y-backend-arbol-mergeado.txt` |
| R-C-11 | CERRADO. El contrato y el repositorio ya dicen «razón social del socio verificado (CU-110)» | diff `publicidad.yaml` |
| R-C-12 | CERRADO. «Muy pronto vas a poder comprar con tu saldo» | `textos_de_la_tienda.dart` |
| R-C-13 | **ANOTADA** (Baja abierta). La propuesta registra las dos opciones para Pablo antes de H5; no hay compra en este PR | `evidencia/propuesta-contrato-tienda.md` |

### Regresión (árbol mergeado con `dev`)
- `flutter test`: rev_c, alianzas/, tienda_en_la_barra, pestanas, deep_link, tour, **menu_lateral, shell_por_ancho** (escritorio #589), pantalla_extracto, pantalla_de_saldo, tutoriales, enchufe, destinos, enlaces, acceso_a_rutas, url_refleja_push, navegacion/, traspaso y detalle del grupo. Resultado: **193 de 193**. `verificar_frontend.py` TODO OK. `dart analyze --fatal-infos` solo marcó 2 avisos de mi prueba temporal, que no queda en el repo.
- Backend sobre el `sql/` mergeado: `aplicar.sql` exit 0; semilla de dev dos veces sin escribir nada la segunda (`xmin` igual); webTest + integrationTest de publicidad **29 de 29** (`CU138CatalogoDeAliadosTest` 5, web 6, seguridad 6, listados 5, CU-113/114/segregación 10). jOOQ regenerado contra esa base.
- Kong (#574): `generar_gateway.py --verificar` exit 0, y `kong.test.yml:1281` enruta `/api/v1/publicidad/**` (incluido `/publicidad/catalogo`) con `jwt`.

### Qué hay que resolver al mergear con `dev` (exacto)
`git merge origin/dev` da 3 conflictos de contenido, más una entrada que hay que agregar a mano. Lo resuelto está en `p3-resolucion-del-merge.diff`:
1. **`apps/movil/lib/navegacion/rutas.dart`**: tomar la versión de `dev` (`conEmergentes(...)` con `observers: [emergentes.observador()]` en cada rama) y agregar **después** de la rama de soporte:
   `StatefulShellBranch(observers: [emergentes.observador()], initialLocation: rutaDeLaTienda, routes: rutasAlianzas)`, y **borrar** `...rutasAlianzas,` del nivel superior. Si no, `/alianzas/tienda` queda declarada dos veces o fuera del shell. El índice 4 de rama tiene que coincidir con `shell.dart` (`rama: 4`, `4 => 2`).
2. **`apps/movil/lib/pantallas/pasanaku/seccion_del_grupo.dart`**: tomar la versión de `dev` (listas `principal` y `lateral` + `ColumnasDelGrupo`), sumar `import 'acceso_al_traspaso.dart';` y poner `AccesoAlTraspaso(detalle: d),` como **último elemento de `principal`**, después de `TarjetaMiCalificacion`. Es una acción del titular: en escritorio va en la columna de acciones, no en la de integrantes. En el celular queda arriba del orden de cobro.
3. **`planes/00 Plan maestro.md`**: combinar las dos cifras. Línea 48: «117 casos de uso, 342 entidades, 665 relaciones, 207 restricciones, **62 ADR**» (el PR pone 117/342/207 y `dev` pone 62 ADR). Línea 567: «**207** restricciones definidas». Tomar el archivo entero de cualquiera de los dos lados rompe `verificar_boveda` (lo comprobé: «dice 206 restricciones, son 207»).
4. **`apps/movil/lib/navegacion/escritorio/destinos_de_escritorio.dart`** (no da conflicto, pero lo pide su comentario en `dev`, líneas 18-22): agregar en «Tu plata» `(texto: 'Tienda', icono: IconosDeMarca.tienda, ruta: '/alianzas/tienda'),` en **una línea** (`dart format` la deja así; en tres líneas falla el formato) y conservar «Movimientos» en el menú de escritorio.
5. `shell.dart` se mergea solo y queda bien (4 destinos del PR + `esEscritorio` de `dev`). Después del merge hay que actualizar el comentario de `rutas.dart:27`, que en `dev` dice que `alianzas` no es una rama del shell.

Con esa resolución: verificar_boveda TODO OK, sin diff de `sql/` ni del catálogo de datos, Kong al día y los 193 tests de arriba en verde (`p3-boveda-arbol-mergeado.txt`, `p3-app-arbol-mergeado.txt`).

### Hallazgos nuevos
#### R-C-14 — Baja — Sin movimientos, el extracto no tiene entrada en el celular
- Ahora que «Movimientos» dejó la barra, la única puerta al extracto en el celular es «Ver extracto», y aparece solo `if (conMovimientos)` (`cuerpo_de_saldo.dart:81-89`). Una cuenta nueva no lo ve. Le quedan el tutorial y el deep link. Si «Generar extracto» tiene que poder usarse sin movimientos (por ejemplo, un certificado en cero), conviene mostrar la acción igual. Hay que confirmarlo junto con la decisión de producto de R-C-09.

### No cubierto (pasada 3)
- El CI sobre `008e19bcc` no corrió porque el PR tiene conflictos. La verificación del merge es local y no está commiteada; la tiene que repetir quien mergee, con CI.
- «Release iOS» (BR-22): no lo evalué; la orquestadora lo clasificó como previo al PR.
- No probé contra TEST ni con lector de pantalla real. No corrieron `spotlessCheck` ni `testBarrido`.
