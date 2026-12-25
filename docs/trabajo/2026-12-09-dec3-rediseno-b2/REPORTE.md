> **AVANCE: 6 / 9 — 66,7 %.** (filas de esta sesión: H5.S2.M3, H5.S2.M6, H6.S1.M1, H6.S1.M2, H6.S1.M4, H6.S2.M1 en HECHO; H5.S3.M1, H6.S1.M3, H6.S2.M9 en A MEDIAS. El plan completo `2026-10-21-rediseno-bancario` queda en 92 / 126.)

# Reporte — Rediseño bancario, tanda B2 (dec3)

- Fecha: 2026-12-09 · Plan: [`../2026-10-21-rediseno-bancario/PLAN.md`](../2026-10-21-rediseno-bancario/PLAN.md) (solo las 9 filas asignadas) · Rama: `claude/dec3-rediseno-b2-20261209` (desde `origin/dev`, merge de `origin/dev` hecho sin rebase)
- Peldaño de evidencia alcanzado: **TESTED** (pruebas dirigidas y suite completa de `apps/movil` y `packages/diseno_flutter` en verde, con capturas miradas en 3 anchos × 2 temas). **No** llega a `VERIFIED`: no se ejercitó contra el stack vivo ni contra un dispositivo; los datos de las cuotas y de la cuenta de retiro vienen de dobles de proveedor/puerto. Es trabajo visual: hay prueba visual (capturas inspeccionadas), por eso no es «solo funcional».
- Decisiones de Pablo citadas: ninguna de D1–D32 gobierna estas filas (se revisaron: D12/D13/D25/D28 no tocan pantallas de billetera ni de aporte). A11 (pagar desde Mi estado) ya la había resuelto dev con `listarMisObligacionesAbiertas` + `proximaCuotaProvider`; se reutilizó en lugar de crear algo nuevo.

## Completado
| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H5.S2.M3 | MP4 normal/reducido (claro/oscuro) del héroe tarjeta de grupo → detalle; cuadros extraídos y mirados | `flutter test test/capturas/movimiento/videos_de_piezas_test.dart --update-goldens --plain-name "heroe del grupo"` (con `AY_VIDEOS`) | PASS · `evidencia/h5-s2-m3-videos-heroe.txt` (MP4 no versionados) |
| H5.S2.M6 | Las 4 pantallas restantes (Inicio, Mi estado, Mensajes, Recargable) con la marca; `RefreshIndicator` ya no existe en `lib` | `git grep RefreshIndicator apps/movil/lib` · `flutter test` | PASS · `evidencia/pruebas.txt` |
| H6.S1.M1 | «Tu próximo aporte» en Inicio y carrusel de grupos que piden atención | `flutter test test/billetera` | PASS |
| H6.S1.M2 | Monto con teclado propio en Recargar; QR en tarjeta (ya estaba) | `flutter test test/widget/campo_monto_grande_test.dart` (diseno) · `test/widget/pantalla_recargar_test.dart` | PASS |
| H6.S1.M4 | Transferir con contacto/avatar y hoja de confirmación con resumen | `flutter test test/widget/pantalla_transferir_test.dart` | PASS (3 niveles) |
| H6.S2.M1 | Restricción como alerta con acción de pago; resumen de compromisos de todos los grupos | `flutter test test/pasanaku/restriccion_con_accion_test.dart test/billetera/tarjeta_de_proximo_aporte_test.dart` | PASS |

## A medias
### H5.S3.M1 — Perfil de rendimiento de Inicio
- Qué anda: `RepaintBoundary` en héroe y barra (de antes) + un medidor de costo de UI por cuadro en el arnés (Linux, debug, sin GPU) validado con un cuadro lento a propósito. Inicio: entrada p95 8–13 ms (2 de 40 cuadros > 16 ms, los de arranque en frío); desplazar con 40 movimientos p95 4 ms, 0 > 16 ms (`evidencia/h5-s3-m1-costo-por-cuadro.txt`, tres corridas).
- Qué no anda: nada roto. No se midió el rasterizado ni un dispositivo real.
- Qué falta exactamente: `flutter run --profile` en un teléfono (o DevTools en web) sobre Inicio: sin cuadros > 16 ms. Lo hace Pablo en la Mac; el doble no lo sustituye (regla 65).
- Dónde quedó: `apps/movil/test/rendimiento/`, rama arriba, compila, pruebas en verde.

### H6.S1.M3 — Retirar: cuenta destino enmascarada y enfriamiento
- Qué anda: teclado propio; `TarjetaDeCuentaDestino` (entidad, `•••• 4321`, estado, aviso de enfriamiento, botón bloqueado si no está verificada) contra el doble del contrato `PuertoCuentaDeRetiro`, tres niveles (`pantalla_retirar_test.dart`, mutante probado), y capturas.
- Qué no anda: en producción el puerto devuelve `null`: la tarjeta no aparece y la pantalla sigue pidiendo el identificador del instrumento. `nucleo-financiero` busca el destino en `instrumento_fondeo` y ninguna ruta lo lista para un participante; la cuenta CU-18 de `entregas` tiene otro identificador y no se mezcla (regla 97.5.2).
- Qué falta exactamente: ruta en `nucleo-financiero` que devuelva el instrumento propio enmascarado (+ `bloqueadoHasta`) y el puerto real; confirmar con Pablo si el destino de retiro es la cuenta de cobro de CU-18.
- Dónde quedó: `apps/movil/lib/dominio/cu11_cuenta_de_retiro.dart`, `lib/pantallas/billetera/tarjeta_de_cuenta_destino.dart`; compila.

### H6.S2.M9 — Aportar: desglose del cobro y espera honesta
- Qué anda: espera honesta (todo lo que no sea `PAGADO` se dice «en proceso» o «parcial, falta X», con pasos y sin celebrar; 3 pruebas nuevas, captura mirada). Desglose (`SeccionDeDesglose`) verificado contra el doble de `PuertoDelDesglose` en tres niveles (incluye: líneas que no suman el total no se muestran).
- Qué no anda: en producción el desglose no se dibuja: `SalidaCobro`/`ObligacionDelParticipante` no traen líneas de cobro.
- Qué falta exactamente: que `aportes` exponga las líneas del cobro y el puerto real; el webhook de la pasarela no se ejercitó (el pago de esta pantalla es contra saldo).
- Dónde quedó: `lib/pantallas/pasanaku/aporte/dominio/desglose_de_la_cuota.dart`, `aporte_registrado.dart`; compila.

## Pendiente
Ninguna fila de esta sesión sin empezar. Las demás filas del plan son de otras sesiones y no se tocaron.

## Evidencia
Índice en `evidencia/`: `pruebas.txt` (suite completa de movil: 2149 pruebas, 0 fallos, 1 salto preexistente de `e2e_local`; tras el merge con dev 1143 de goldens/pasanaku/billetera/widget; diseno 413 + 56 goldens), `gates.txt`, `h5-s3-m1-costo-por-cuadro.txt`, `h5-s2-m3-videos-heroe.txt`. Las capturas PNG (30: recargar con teclado, retirar con enfriamiento, transferir con hoja, mis grupos con compromisos, aporte en proceso; 360/412/768 × claro/oscuro) y los MP4 quedan en el contenedor, no se versionan (`scripts/ci/sin_capturas.sh`); se regeneran con `yarn workspace @aportaya/movil test:capturas` (`test/capturas/rediseno/h6_b2_capturas_test.dart`). Los goldens existentes que cambiaron (Inicio, Mi estado, láminas ASO, activación) se regeneraron en Linux y se miraron (`aso_1_inicio.png`, Mi estado con deuda 412).
```text
$ flutter test --timeout 60s            (apps/movil)
05:53 +2148 ~1: ... pantalla_transferir_test.dart: inválido: sin destino el botón no abre la hoja
05:53 +2149 ~1: All tests passed!
$ dart analyze --fatal-infos lib test   -> No issues found!
$ python3 scripts/verificar_frontend.py movil -> TODO OK
```

## No cubierto
- Ningún recorrido contra el stack local completo ni contra TEST: las filas no son «en test/en vivo», pero las cuotas se leyeron de dobles de proveedor, no del servicio `aportes`. El recorrido lo hace el orquestador.
- Dispositivo real: hápticos, 60/120 Hz, teclado del sistema vs. teclado propio en lector de pantalla (TalkBack/VoiceOver), rasterizado. La accesibilidad se probó con las guías automáticas (`test/a11y`) y semántica de las teclas, no con lector de pantalla.
- `./gradlew testBarrido`: SKIP (solo recorre `*.java`, no hay cambio de Java y exige Postgres `:5433`).
- El teclado propio no se probó con letra al 200 % más allá de los goldens existentes de Inicio; sí quedó la prueba de 320 px/200 % de `CampoMontoGrande`.

## Desvíos del plan
- Se partieron dos archivos > 200 líneas que mi cambio dejó pasados del límite (`PantallaMiEstadoDeLaSesion` y `SinPasanakus` a archivos propios).
- Se tocaron pruebas que apuntaban a la estructura del DOM (`SingleChildScrollView`/`ListView` → `CustomScrollView`) y una que contaba pedidos HTTP exactos (`pantalla_mis_grupos_test`: ahora «más de uno» y el grupo nuevo aparece). No se borró ni debilitó ninguna aserción de comportamiento; la clasificación fue `TEST_BUG` (acoplamiento a estructura) salvo `pantalla_extracto_test`, que fue `PRODUCT_BUG` mío (`SliverFillRemaining` + `LayoutBuilder`) y se corrigió en el producto.

## Riesgos residuales
- Dos puertos con doble de producción en `null` (`PuertoCuentaDeRetiro`, `PuertoDelDesglose`): código sin efecto visible hasta que exista el contrato real; documentado en cada archivo.
- Inicio y Mis grupos hacen una lectura más (`listarMisParticipaciones` + obligaciones por grupo) por apertura; con el tope del piloto (D31: 10 grupos) es acotado, pero es N+1 por participación.
- El carrusel solo lista grupos que piden atención: un grupo al día no aparece en Inicio (requisito de R3-13 mantenido).

## Decisiones y ambigüedades
- **Carrusel de grupos (H6.S1.M1):** la anatomía pide «carrusel de grupos»; las pruebas de R3-13 exigen que un grupo al día no se liste en Inicio. Supuesto: gana el requisito probado; el carrusel es de los grupos que piden atención. A confirmar con Pablo si Inicio debe listar todos.
- **Destino del retiro (H6.S1.M3):** ¿el instrumento de retiro del participante es la cuenta de cobro de CU-18 (`entregas`) o un `instrumento_fondeo` de `nucleo-financiero`? Hoy son entidades distintas. A confirmar con el dueño de `nucleo-financiero`.
- **Desglose del cobro (H6.S2.M9):** qué líneas componen una cuota (¿hay cargos sobre el aporte? D21 habla de comisiones en el mayor) no está en ningún contrato; no se inventaron conceptos. A confirmar con el dueño de `aportes`.
