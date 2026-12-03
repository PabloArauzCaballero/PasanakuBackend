> **VEREDICTO (vuelta 3): PASS — 0 Altas · 0 Medias · 2 Bajas nuevas.** R3-27 cerrada en `b471a2a61`: con `aportes` caído y vuelto, «Volver a intentar» y deslizar vuelven a pedir la cuota y «Pagar mi cuota» se habilita (4 sondas). Gates de la CI de la app en verde. `flutter test`: 73 fallos = los 69 de la base + 4 de `ejec3_capturas_test.dart` que dependen del reloj (no de H11; R3-33). Merge con EJEC-11: 16 conflictos, ya presentes antes de H11.

## Vuelta 3 — H11 de EJEC-3 (R3-27)

- Fecha: 2026-12-03 · Revisora: REV-3, sesión de nube independiente (no escribió el código). Sin cambios en la rama de EJEC-3 ni en código de producción.
- Revisada: `origin/claude/mvp-ejec3-movil-ciclo` @ `b471a2a61c7919fde440749129633cefa18ecfdd` (diff contra `a2edfe87b`: `acceso_al_aporte.dart`, `textos_del_aporte.dart`, `pantalla_del_grupo.dart`, `pantalla_mi_estado.dart`, test `r3_27_reintento_cuotas_test.dart`, 6 PNG «cargando»).
- Entorno: Flutter 3.44.8 (`git clone -b 3.44.8 --depth 1`), preparación igual a la CI: [v3/prep.txt](evidencia/v3/prep.txt) (gradle, yarn, 4 builds, rc=0).
- Peldaño: `TESTED` para gates y suite; `VERIFIED_FUNCTIONAL_ONLY` contra doble declarado (proveedores sobreescritos, datos sintéticos) para R3-27. Sin backend real.

### Veredicto por ítem

| # | Ítem | Veredicto | Evidencia |
|---|---|---|---|
| 1 | R3-27: sonda de la vuelta 2, repetida sin cambios | **PASS** | `SONDA estado=3 cuotas: inicial=1 trasBoton=2 trasDeslizar=3 · aviso «No pudimos leer tu cuota»: antes=1 trasBoton=0 final=0 · boton Aportar visible=1` (vuelta 2: `trasBoton=1 trasDeslizar=1 … visible=0`) |
| 2 | R3-27: sondas nuevas ([v3/rev3_sonda_v3_test.dart](evidencia/v3/rev3_sonda_v3_test.dart)) | **PASS** | A, solo deslizar: `estado=2 cuotas=2 noLeyo=0 aportar=1`. B, estado bien y cuotas caídas: aparece el reintento propio (`keyAntes=1`) y recarga (`cuotas=2 aportar=1`). C, mientras se pide: `buscandoDurante=1 noLeyoDurante=0` (el botón refleja el estado, no el error viejo). D, estado caído: `reintentarVisiblesConEstadoCaido=1` (sin botón duplicado). `00:03 +11: All tests passed!` junto con el test de EJEC-3 |
| 3 | Diff de H11 | **PASS** | Invalida `obligacionesAbiertasProvider` en reintento y deslizar de «mi estado» y en deslizar de «el grupo»; `isLoading` primero; reintento propio solo ante caída (no ante 404/regla, R3-12); sin literales (usa `Espacio.s2`, `Boton`, texto en `TextosDelAporte`); sin importes nuevos |
| 4 | 6 goldens «cargando» | **PASS** | Los 6 con la misma bbox de diferencia `(16, 280, ancho-16, 599)`, mismo tamaño. Mirados 2 lado a lado ([claro 360](evidencia/v3/goldens/h10-grupos-mi-estado-cargando-claro-360-130-sbs.png), [oscuro 600](evidencia/v3/goldens/h10-grupos-mi-estado-cargando-oscuro-600-130-sbs.png)): solo se agrega «Pagar mi cuota» apagado + «Buscando tu cuota» y lo de abajo baja. Nada más cambia |
| 5 | `flutter analyze`, `dart analyze --fatal-infos`, `dart format`, `verificar_frontend.py movil`, `test:front`, `test:a11y`, `test:goldens` (movil y diseno_flutter) | **PASS** | [v3/gates-rama-v3.txt](evidencia/v3/gates-rama-v3.txt): `No issues found!` ×2, 712 (0 changed), `TODO OK`, `+1075`, `+6`, `+274`, `+20`, todos EXIT=0 |
| 6 | `flutter test` completo sin fallos nuevos frente a la base | **PASS con nota (R3-33)** | success 2718 · error 72 · failure 1 · skip 1 → 73. `comm` contra [fallos-base-f398b8eb7.tsv](evidencia/fallos-base-f398b8eb7.tsv): desaparecidos 0, nuevos 4 = `test/capturas/ejec3_capturas_test.dart: crear grupo {360,1280} {light,dark}`. Causa demostrada abajo: reloj de pared, no H11. Lista: [v3/fallos-rama-b471a2a61.tsv](evidencia/v3/fallos-rama-b471a2a61.tsv) |
| 7 | `git merge-tree` con `mvp-ejec11-orden-por-calificacion` @ `b7a5dae1a` | **16 conflictos** (no los agrega H11) | Ver lista. Con `a2edfe87b` también salen 16; ninguno toca archivos de H11 |
| 8 | `git merge-tree` con `nice-mayer-29szbv` @ `b760d536f` | **Sin conflictos** | `rc=0` (la base avanzó 87 commits desde el último merge de EJEC-3) |

### Conflictos con EJEC-11 (`git merge-tree --write-tree --name-only b471a2a61 b7a5dae1a`)
```text
CONFLICT (content): apps/movil/lib/navegacion/acceso_a_rutas.dart
CONFLICT (content): apps/movil/lib/pantallas/pasanaku/dominio/detalle_del_grupo.dart
CONFLICT (content): apps/movil/lib/pantallas/pasanaku/opciones_de_grupo.dart
CONFLICT (content): apps/movil/lib/pantallas/pasanaku/organismos_crear_grupo.dart
CONFLICT (content): apps/movil/lib/pantallas/pasanaku/pantalla_crear_grupo.dart
CONFLICT (modify/delete): apps/movil/lib/pantallas/pasanaku/pantalla_turno.dart  (borrado en EJEC-3, modificado en EJEC-11)
CONFLICT (content): apps/movil/lib/pantallas/pasanaku/rutas.dart
CONFLICT (content): apps/movil/lib/pantallas/pasanaku/rutas_operacion.dart
CONFLICT (content): apps/movil/lib/pantallas/pasanaku/seccion_del_grupo.dart
CONFLICT (content): apps/movil/lib/pantallas/pasanaku/textos_detalle_del_grupo.dart
CONFLICT (content): apps/movil/test/capturas/rediseno/inventario.dart
CONFLICT (content): apps/movil/test/navegacion/exige_identidad_test.dart
CONFLICT (content): apps/movil/test/pasanaku/detalle_del_grupo_test.dart
CONFLICT (content): apps/movil/test/unidad/acceso_a_rutas_test.dart
CONFLICT (content): apps/movil/test/widget/crear_grupo_etapa_test.dart
CONFLICT (content): servicios/grupos/src/main/resources/openapi/grupos.yaml
```
Las dos ramas retiraron sorteo/permuta por caminos distintos; quien integre tiene que resolverlos a mano (y `grupos.yaml` define el texto P-19, ver R3-28). No es defecto de H11: es orden de merge.

### Hallazgos nuevos

#### R3-27 — CERRADA en `b471a2a61`.

#### R3-32 — Baja — salto de layout al cargar
- Mientras se pide la cuota, «mi estado» muestra «Pagar mi cuota» apagado + «Buscando tu cuota»; si después no hay cuota, el bloque desaparece y el contenido sube (~80 px). Es lo que pidió la vuelta 2 (que el botón refleje el estado) y no bloquea, pero mueve la pantalla en el caso más común (al día). Sugerencia: reservar el alto o mostrar el estado de carga solo al reintentar.

#### R3-33 — Baja — capturas de «crear grupo» dependen del reloj de pared
- `apps/movil/lib/pantallas/pasanaku/crear_grupo_plan.dart:15` (`hoy ?? DateTime.now()`) y `:44` (`final hoy = DateTime.now()`) calculan el inicio sugerido (hoy + 7) sin el `relojDeSesionProvider` que el test sí sobreescribe (`ejec3_capturas_test.dart:31,126`). La captura se generó el 2-dic: hoy muestra «10» donde la referencia dice «9» ([v3/crear-grupo-diff.png](evidencia/v3/crear-grupo-diff.png), `Pixel test failed, 0.02%, 174px`). Reproducido aislado: `flutter test test/capturas/ejec3_capturas_test.dart` → 4 fallos. Clase `TEST_BUG` (y menor de producto: la fecha sugerida sale del reloj del dispositivo). Archivo sin cambios desde `90a393469`; no es de H11 y no está en los gates de la CI (`test/capturas` no se corre allí). Va a fallar distinto cada día hasta que se inyecte el reloj.

### Completado (vuelta 3)
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| V3.1 | Preparación igual a la CI | prep (gradle, yarn, 4 builds) | rc=0 ×6 |
| V3.2 | Sondas de R3-27 (vieja + 4 nuevas) | `flutter test test/rev3 test/pasanaku/r3_27_reintento_cuotas_test.dart` | `+11: All tests passed!`, salidas arriba |
| V3.3 | Goldens: bbox de los 6, 2 mirados | `sbs.py` | solo el estado «cargando» |
| V3.4 | Gates de la app | ver ítem 5 | PASS |
| V3.5 | Suite completa y comparación | `flutter test --reporter json` + `comm` | 73 = 69 + 4 (R3-33) |
| V3.6 | merge-tree ×2 | `git merge-tree --write-tree --name-only` | 16 / 0 conflictos |

### A medias
Ninguna.

### Pendiente
Para EJEC-3 (no bloquean): R3-32, R3-33. Para la orquestadora: resolver los 16 conflictos con EJEC-11 al integrar y respetar el orden EJEC-11 → EJEC-3 (R3-28).

### No cubierto
- Sin backend real: R3-27 verificada contra doble (proveedores sobreescritos), no contra `aportes` apagado de verdad.
- 4 de los 6 PNG solo por bbox (2 mirados).
- No se re-corrió la suite de la base hoy: la comparación es contra la lista de la vuelta 2 (`f398b8eb7`, 2-dic). Los 4 de R3-33 no existen en la base (archivo propio de EJEC-3).
- No se resolvieron los conflictos ni se compiló el merge con EJEC-11.
- Corridas en este contenedor Linux, no en GitHub Actions.

### Decisiones y ambigüedades
- Los 4 fallos nuevos no se cuentan contra el veredicto: causa demostrada (reloj de pared, archivo intocado por H11, fuera de los gates de CI). Se registran como Baja R3-33. A confirmar por la orquestadora si prefiere tratarlos como bloqueantes.

---

# Vuelta 2 (histórico)

> VEREDICTO (vuelta 2, histórico): FAIL — 0 Altas · 1 Media · 4 Bajas. Ver abajo.

# Informe REV-3 (vuelta 2) — EJEC-3 vueltas 4 a 6, app móvil

- Fecha: 2026-12-02 · Revisora: REV-3, sesión de nube independiente (no escribió el código). Sin cambios en la rama de EJEC-3 ni en código de producción.
- Revisada: `origin/claude/mvp-ejec3-movil-ciclo` @ `a2edfe87b7ec1fb72ec28ae44b1a1e6c351c65db`
- Base: `origin/claude/nice-mayer-29szbv` @ `f398b8eb7741a3067c48a7c78f47a99562da4308` (la rama comparó contra `bde5d0fe7`; entre ambos SHAs `git log bde5d0fe7..f398b8eb7 -- apps/movil` está vacío: misma app).
- Alcance nuevo revisado: `d77952805` (merge de integración) → `a2edfe87b`: 11 ítems UX, P-19, P-22, 52 PNG regenerados (21 vuelta 5 + 25 + 6 vuelta 6), 32 fallos corregidos.
- Entorno: Flutter 3.44.8 / Dart 3.12.2 (`git clone -b 3.44.8 --depth 1`), Linux. Preparación igual a la CI (`ci.yml` f0, f0c, f0d): `./gradlew generateOpenApiClients`, `yarn install --immutable` (yarn 4.18.0 vía `COREPACK_NPM_REGISTRY`, repo.yarnpkg.com no resuelve detrás del proxy), `yarn workspace … build` de tokens, simulado, diseno-flutter y movil — todo rc=0 en las dos ramas.
- Peldaño de esta revisión: `TESTED` para gates y suite; `VERIFIED_FUNCTIONAL_ONLY` (contra doble declarado) para el hallazgo R3-27. Sin backend real.

## Veredicto por ítem del encargo

| # | Ítem | Veredicto | Evidencia |
|---|---|---|---|
| 1 | `flutter analyze` | **PASS** rama y base | `No issues found!` EXIT=0 — [gates-rama.txt](evidencia/gates-rama.txt), [gates-base.txt](evidencia/gates-base.txt) |
| 2 | Gates CI de la app: `dart format`, `dart analyze --fatal-infos`, `verificar_frontend.py movil`, `test:front`, `test:a11y`, `test:goldens` (movil y diseno_flutter) | **PASS** rama y base | rama: format 711 (0 changed), `TODO OK`, `+1068`, `+6`, `+274`, `+20`, todos EXIT=0. base: 672 (0 changed), `+964`, `+6`, `+274`, `+20`, EXIT=0 |
| 3 | `flutter test` completo | **FAIL en ambas, igual** | rama: success 2715 · error 68 · failure 1 · skip 1 → 69. base: success 2623 · error 68 · failure 1 · skip 3 → 69. EXIT=1 en las dos |
| 4 | Los 69 ya fallan en la base y la rama no agrega | **PASS** | `comm -23 rama base` = 0, `comm -13` = 0 sobre (archivo, nombre del test) — [fallos-rama-a2edfe87b.tsv](evidencia/fallos-rama-a2edfe87b.tsv), [fallos-base-f398b8eb7.tsv](evidencia/fallos-base-f398b8eb7.tsv). Todos en `test/capturas/**`: rediseno/capturas 30, h17_capturas 24, h17_billetera_acciones 6, continuar_alta 4, movimiento/barra_de_pestanas 4, rediseno/inventario 1 — coincide con la tabla del REPORTE de EJEC-3 |
| 5 | Goldens regenerados = cambios visuales intencionales | **PASS** | Los 52 PNG: diferencia acotada (bbox) a la zona que el cambio declarado toca. Mirados 9 lado a lado (antes \| después) en [evidencia/goldens/](evidencia/goldens/): retenido explicado (UX-M-22), ejemplo de clave quitado (UX-M-23), textos P-19 en orden de cobro / mi calificación / lámina 3 del tour, «Aportar» principal e «Invitar» secundario y «al día» sin «Bs 0,00» (UX-M-01/M-10/R3-14), cuota vencida P-22. Ninguno muestra un cambio no declarado |
| 6 | Sin literales fuera de tokens | **PASS** | `git diff d77952805..a2edfe87b -- apps/movil/lib packages/diseno_flutter/lib` filtrado por `Color(0x`, `fontSize: n`, `EdgeInsets(…n)`, `circular(n)`, `SizedBox(n)`: solo `Colors.transparent` y `tamano * 0.4` (ambos preexistentes, movidos) y el umbral de escala `> 1.3` (R3-30, Baja) |
| 7 | Cuatro estados en pantallas con red | **FAIL (1 Media)** | Ver R3-27. Lo nuevo sin red (explicación del retenido, estado de grupo, vencida) no aplica |
| 8 | Accesibilidad básica | **PASS** | `test:a11y` +6; anillo de foco con `Borde.foco`/`t.accent` (tests `anillo_de_foco_test`), selector apilado al 130 % (test), avatar con iniciales debajo de la foto. Botón apagado con motivo visible en texto, no solo color |
| 9 | Ningún importe sin moneda | **PASS** (con nota R3-29 heredada) | Importes nuevos vía `formatearMonto(monto:, moneda:)` (`acceso_al_aporte.dart`); `ExplicacionDelRetenido` no muestra el importe, solo compara la cadena sin `double`. 0 usos de `double/toDouble/num.parse` agregados |

## Hallazgos (numeración continúa la del informe anterior)

### R3-27 — Media — «mi estado»: el reintento no vuelve a pedir la cuota; «Pagar mi cuota» queda apagado
- Dónde: `apps/movil/lib/pantallas/pasanaku/pantalla_mi_estado.dart:67-71` (deslizar) y `:86-88` (`reintentar`) invalidan `estadoDelParticipanteProvider` y `restriccionVigenteProvider`, nunca `obligacionesAbiertasProvider`; `aporte/acceso_al_aporte.dart:29-33` pinta `_Apagado` sin acción propia.
- Regla: 95.2.3 (error accionable). La acción que la pantalla ofrece no arregla el error que muestra, y es el camino a pagar.
- Reproducción (doble declarado, datos sintéticos): [rev3_sonda_reintento_cuotas_test.dart](evidencia/rev3_sonda_reintento_cuotas_test.dart), corrida en la rama y borrada después:
  ```text
  $ flutter test test/rev3/rev3_sonda_reintento_cuotas_test.dart
  SONDA estado=3 cuotas: inicial=1 trasBoton=1 trasDeslizar=1 · aviso «No pudimos leer tu cuota»: antes=1 trasBoton=1 final=1 · boton Aportar visible=0
  00:00 +1: All tests passed!
  ```
  El estado se pidió 3 veces (inicial, botón, deslizar); las cuotas 1 sola, aunque la segunda lectura habría devuelto una cuota en mora.
- Salida para la persona hoy: salir de la pantalla y volver (el proveedor es `autoDispose`). El REPORTE de EJEC-3 lo anota como «Observación de UX, sin cambio»; para esta revisión es un defecto, no una observación.
- Arreglo esperado: invalidar `obligacionesAbiertasProvider(participanteId)` en los dos reintentos (o darle a `_Apagado` su propio «Volver a intentar») y un test que lo fije.

### R3-28 — Baja — P-19: la app afirma una regla que el contrato con el que se construyó no dice
- `textos_del_orden_de_cobro.dart` y `identidad/textos.dart` (tour 3) dicen que sin historial el lugar sale de «un sorteo verificable». `grupos.yaml` de la rama (l.352) sigue diciendo «sin historial al final; empate por fecha de ingreso»; la regla P-19 solo está en `claude/mvp-ejec11-orden-por-calificacion`, no integrada en la base. EJEC-3 lo declara (REPORTE l.323, A-H8-1). Condición de merge: no publicar la app antes que EJEC-11, o los textos mienten sobre el orden de cobro (área 90.5). Además «verificable» sin un enlace para verificar (el contrato no trae el id).

### R3-29 — Baja (heredada) — restricción sin moneda en el contrato
- `pantalla_mi_estado.dart:106` fija `'BOB'` porque `RestriccionVigente` no trae moneda (91.1.2). Se muestra con moneda; el hueco es del contrato de `garantia`. Sin cambio desde la revisión anterior.

### R3-30 — Baja — umbral de escala literal
- `packages/diseno_flutter/lib/atomos/selector_segmentado.dart`: `scale(1) > 1.3` como número suelto. No es color/espacio/radio/tipografía, pero conviene un token o constante con nombre compartida con los otros cortes de texto grande.

### R3-31 — Baja — el build deja árbol sucio
- Tras `yarn workspace @aportaya/movil build` + suite, en la rama quedan modificados 7 ejemplos commiteados de `packages/simulado/ejemplos/grupos|identidad` y 8 sin seguir (`aportes/*`, `entregas/*`); en la base, 1 modificado y 4 sin seguir. Los ejemplos commiteados de la rama ya no son la salida del generador. No hay gate de CI que lo detecte (f0e solo mira `postman/`). También `clientes/dart/aportes/lib/aportaya_cliente_aportes.dart` y `docs/trabajo/2026-10-21-rediseno-bancario/evidencia/antes/registro.tsv`, ya anotados por EJEC-3.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| V1 | Flutter 3.44.8 + preparación igual a la CI en las dos ramas | `prep.sh` (gradle, yarn, builds) | rc=0 ×6 en cada una |
| V2 | Gates de la app en rama y base | ver tabla, ítems 1–2 | PASS ambas |
| V3 | Suite completa en las dos y comparación por test | `flutter test --reporter json` ×2 + `comm` | 69 = 69, diferencia 0 |
| V4 | Goldens: bbox de los 52 y 9 mirados | `sbs.py` (antes\|después) | cambios intencionales |
| V5 | Sonda R3-27 | test de widget de arriba | defecto reproducido |

## A medias
Ninguna.

## Pendiente
Ninguno de esta revisión. Para EJEC-3: R3-27 (Media). Para la orquestadora: orden de merge EJEC-11 → EJEC-3 (R3-28).

## No cubierto
- Hallazgos R3-01..R3-26 del informe anterior: no se re-auditaron uno por uno; esta pasada cubre lo nuevo de las vueltas 4–6.
- Se miraron 9 de los 52 PNG; los otros 43 solo por bbox de diferencia.
- Sin stack real ni app web recorrida; sin lector de pantalla real.
- Runner de la CI: las corridas son en este contenedor Linux, no en GitHub Actions.

## Decisiones y ambigüedades
- Base efectiva `f398b8eb7` (tip actual) en vez de `bde5d0fe7`: misma app (diff vacío en `apps/movil`). 
- R3-27 como Media y no Baja: bloquea pagar desde esa pantalla hasta salir y volver, y el botón ofrecido no hace lo que promete.
