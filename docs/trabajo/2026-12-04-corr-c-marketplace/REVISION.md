# Revisión REV-C — PR #588 (CORR-C: mercado de turnos + pestaña Tienda)

> **VEREDICTO: FAIL** — 0 Bloqueantes · 0 Altas · **4 Medias** · 3 Bajas.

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
