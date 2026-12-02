> **VEREDICTO: FAIL — 0 Altas · 1 Media · 4 Bajas.** Gates de la CI de la app en verde en la rama y en la base; los 69 fallos de `flutter test` son **exactamente los mismos** en ambas (0 nuevos). Falla por una Media: en «mi estado», con `aportes` caído, ni «Volver a intentar» ni deslizar para recargar vuelven a pedir la cuota, y «Pagar mi cuota» queda apagado (sonda ejecutada).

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
