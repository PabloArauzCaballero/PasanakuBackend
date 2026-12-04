# Reporte — CORR-C: marketplace visible y usable en el celular

> **AVANCE: 7 / 16 — 43,8 %.**

- Fecha: 2026-12-04 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/corr-c-marketplace` (desde `origin/dev`) · PR a `dev` (sin merge)
- Peldaño de evidencia por área:
  - Mercado de turnos en el grupo (app): **TESTED** (rojo con `dev`, verde con el cambio). Falta verlo en TestFlight.
  - Pestaña «Tienda» (app, navegación): **TESTED**. Sin capturas por viewport (sin navegador ni dispositivo en esta pasada).
  - Catálogo real y compra con retención: **UNKNOWN**: solo diseño (`evidencia/propuesta-contrato-tienda.md`).
  - Backend: no se tocó.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Inventario y causa de por qué no se veía el mercado de turnos | `git log -G "AccesoAlTraspaso\(detalle"` y lecturas citadas | PASS · `evidencia/h3-inventario.md` |
| H1.S1.M2 | «Traspasar mi cupo» vuelve a la pantalla del grupo para el titular de un cupo y abre el traspaso de SU cupo; quien no tiene cupo no lo ve | `flutter test test/pasanaku/traspaso_desde_el_grupo_test.dart …` (con `seccion_del_grupo.dart` de `dev` y con el cambio) | rojo con `dev` (0 puertas), verde 34/34 con el cambio · `evidencia/h1-traspaso-rojo-verde.txt` |
| H2.S1.M1 | Pestaña «Tienda» en la barra principal, rama propia `/alianzas/tienda`; Perfil sigue encendido con Ayuda | `flutter test test/widget/tienda_en_la_barra_test.dart test/widget/pestanas_test.dart test/unidad/enchufe_de_rutas_test.dart test/unidad/destinos_de_enlaces_test.dart test/widget/deep_link_test.dart …` | PASS 62/62 · `evidencia/h2-tienda-tests.txt` |
| H2.S1.M2 | La tienda muestra «Próximamente» con un vacío que orienta, sin precios, sin «pagar» ni «saldo»; claro y oscuro; sin sesión no entra | ídem | PASS · `evidencia/h2-tienda-tests.txt` |
| H2.S1.M3 | Diseño del contrato de catálogo y compra con la decisión de Pablo, reusando la retención CU-13 | revisión del documento | `evidencia/propuesta-contrato-tienda.md` |
| H3.S1.M1 | Gates estáticos | `dart analyze --fatal-infos` (movil y diseno_flutter), `dart format --set-exit-if-changed`, `verificar_frontend.py movil` | PASS · `evidencia/gates-dart.txt`, `evidencia/gate-frontend.txt` |
| H3.S1.M2 | PR a `dev` abierto, sin merge | `gh pr view 588` | PASS · #588 OPEN base=dev · `evidencia/pr.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M1–M5 | TODO | Catálogo real: tabla `publicidad.publicacion_comercial`, aliados sintéticos de TEST, `listarCatalogoDeAliados`/`verPublicacionDeAliado` (publicidad 1.1.0), cliente Dart y pantallas con cuatro estados. Siguiente PR. El negocio ya está decidido; falta ejecución |
| H5.S1.M1–M4 | TODO | Compra con retención (saga publicidad → núcleo), según el diseño. PR posterior; depende de H4. Quedan tres preguntas a Pablo (§4 del diseño) que no bloquean H4 |

## Evidencia
```text
$ (con seccion_del_grupo.dart de origin/dev) flutter test test/pasanaku/traspaso_desde_el_grupo_test.dart
Expected: exactly one matching candidate
  Actual: _KeyWidgetFinder:<Found 0 widgets with key [<'traspasar-mi-cupo'>]: []>
00:01 +2 -1: Some tests failed.
$ (con el cambio) flutter test traspaso_desde_el_grupo + acceso_al_traspaso + detalle_del_grupo + detalle_ux_del_grupo
00:05 +34: All tests passed!

$ flutter test (tienda, pestañas, enchufe, destinos de enlaces, deep link y los cuatro del grupo)
00:06 +62: All tests passed!
$ (apps/movil) dart analyze --fatal-infos               → No issues found!
$ (packages/diseno_flutter) dart analyze --fatal-infos  → No issues found!
$ dart format --output=none --set-exit-if-changed lib test → 0 changed
$ python3 scripts/verificar_frontend.py movil → TODO OK
```
Índice de `evidencia/`: `h3-inventario.md`, `h1-traspaso-rojo-verde.txt`, `h2-tienda-tests.txt`,
`gates-dart.txt`, `gate-frontend.txt`, `propuesta-contrato-tienda.md`.

## No cubierto
- **Prueba en TestFlight / TEST real**: ninguna. El acceso al traspaso usa contratos reales ya vigentes (`obtenerDetalleDelGrupo`, `traspasarCupo`), pero en esta pasada se ejercitó contra un doble HTTP del contrato.
- **Capturas** (360/412/600 dp, claro y oscuro) de la pestaña Tienda y del grupo: no se tomaron (sin navegador ni dispositivo en esta corrida). El oscuro solo se probó como «se dibuja sin excepción».
- **Regresión completa** de `apps/movil` y `yarn lint` de la raíz: no se corrieron (pedido: solo tests dirigidos; la raíz no tiene `node_modules` en el worktree). Se corrió lo que `yarn lint` ejecuta para `@aportaya/movil` (`dart format` + `verificar_frontend.py`). La memoria del equipo pide la suite entera antes del PR: queda para CI o para quien integre.
- Goldens: ninguno dibuja la barra con sesión (`transiciones_golden_test` usa sesión anónima), así que no se regeneraron. Docker no respondía (`docker images` → 500 del daemon): si CI encontrara un golden roto, no se pudo regenerar acá.
- El traspaso en sí (votación APROBADA, rechazos AP-CU64-xx) no se volvió a probar: no se tocó; lo cubren `pantalla_traspaso_test.dart` y `CU64TraspasoConcurrenteTest.java`.

## Desvíos del plan
- Ruta `/alianzas/tienda` y no `/tienda`: se usó el enchufe ya existente `pantallas/alianzas/rutas.dart`; el único cambio al router es mover `rutasAlianzas` del nivel superior a una rama propia del shell (índice 4).
- La orquestadora trajo la decisión de Pablo sobre A5 a mitad de la pasada. Se aplicó el corte que autorizó: este PR es visibilidad; catálogo (H4) y compra (H5) en PRs siguientes. Se agregaron H4 y H5 al plan como TODO.
- No hay `flock(1)` en la Mac: se usó un envoltorio con `fcntl.flock` sobre los mismos `/tmp/pasanaku-flutter.lock` y `/tmp/pasanaku-gradle.lock`.
- Para compilar en el worktree hubo que generar lo no versionado: `tokens.dart` (`node packages/tokens/scripts/a-dart.mjs`), clientes Dart (`./gradlew --no-daemon generateOpenApiClients`, BUILD SUCCESSFUL) y sus `.g.dart` (`apps/movil/scripts/generar-clientes.sh`). Nada de eso entra al commit.
- `pestanas_test.dart`: el índice esperado de «Perfil» pasa de 3 a 4 porque «Tienda» entra antes; se agregó la aserción de que el destino encendido es «Perfil». El requisito no se debilitó.

## Riesgos residuales
- **Choque con CORR-D**: `navegacion/shell.dart` y `navegacion/rutas.dart` cambiaron (5.º destino y 5.ª rama). Cambio mínimo y declarado en el PR; CORR-D lo integra en el shell de escritorio.
- La barra queda asimétrica: 3 destinos a la izquierda del QR y 2 a la derecha (`BarraPestanas` admite 3–5). En teléfonos angostos las etiquetas pueden apretarse: no se verificó con captura.
- Una pestaña que hoy dice «Próximamente» puede leerse como algo sin terminar. Es deliberado: mostrar comercios o precios sin backend sería inventar datos (reglas 00 §2 y 97.4).
- El texto de billetera `valesNoDisponible` («Los vales de alianzas todavía no están disponibles») es de CORR-A y habla de vales, un modelo que Pablo descartó. No se tocó; anotado para quien lleve billetera.

## Decisiones y ambigüedades
- **A5 / A-C1: RESUELTA por Pablo (2026-12-04, vía orquestadora):** retención y pago contra entrega, liberación automática si no entrega, sin comisión por ahora (parámetro con fuente), siempre desde la billetera personal y nunca del pozo. El diseño reusa CU-13 (`retenerSaldo`, `cerrarRetencion`, `vencerLasCaducadas`) y el molde del `pagarAlTercero` retirado.
- **DECISION_REQUIRED (Pablo), no bloquea H4:** (1) margen de la retención sobre `entregaEstimadaDias`; (2) plazo de liquidación al aliado (T+N) y quién responde por una devolución después de pagar; (3) consulta a cumplimiento: si pagarle a comercios exige reporte a la UIF o alta del aliado.
- **A-C2 (confirmar con Pablo y CORR-D):** la Tienda como 5.º destino de la barra móvil.
- Por qué no se veía el mercado de turnos: no dependía de estado ni de rol. La puerta `AccesoAlTraspaso` existía, con su test, pero no estaba en el árbol: la subasta la reemplazó (`94b25c7a9`, 2026-10-30) y al retirar la subasta (`d445f620e`, 2026-11-21) se borró su puerta sin reponer la del traspaso.

Procesos en background al cerrar: ninguno.
