# Reporte — dec11 lote8: el retiro de la app móvil manda la evidencia, no el código

> **AVANCE: 0 / 0 — sin filas propias en ningún plan (es un defecto de producto); los 6 puntos del encargo están hechos, el peldaño de evidencia es `TESTED` + prueba visual (no `VERIFIED`: ver «No cubierto»).**

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) (una línea, sin microtareas) · Rama: `claude/dec11-lote8-20261210` (sobre `pablo/tren8-20261210`)
- Peldaño de evidencia alcanzado (regla 30), por área: **servidor (nucleo-financiero, identidad) `TESTED`** contra base real · **app móvil `TESTED` + prueba visual** (24 capturas inspeccionadas) · **simulador `TESTED`**. Ninguna área llega a `VERIFIED`: no se ejercitó el camino con identidad y nucleo-financiero levantados a la vez, ni la app contra el servidor real.

## El defecto, demostrado antes de arreglar

La app mandaba en `factorMfa` de `POST /billetera/retiros` el código de 6 dígitos que escribe la persona; `nucleo-financiero` (`SegundoFactorStepUp`) exige el JWT de step-up de `identidad`, ligado al retiro (claim `ligadura`, F1.L4.M17). Ningún retiro de la app podía pasar.

- **App, código original** (`evidencia/app-defecto-antes-del-arreglo.txt`): prueba de widget que pide un retiro y mira el cuerpo → `Expected: null  Actual: '123456'` (`factorMfa` = el código crudo).
- **Servidor** (`evidencia/nucleo-retiro-step-up-ligado.xml`, test `conElCodigoCrudo`): con `SegundoFactorStepUp` real y base real, el código crudo `123456` se rechaza y **no se crea la orden** (0 filas en `orden_retiro`).
- La prueba de la app se reemplazó por las del flujo nuevo (la de «defecto» solo tenía sentido contra la UI vieja; su salida queda como evidencia).

## Completado

| Punto del encargo | Qué quedó | Comando | Resultado |
|---|---|---|---|
| 1 · App: desafío ligado → código → verificación → retiro | `cu11_segundo_factor_de_retiro.dart` abre `POST /sesiones/desafios` (`RETIRO` + `ligadura`: cuenta, destino, monto con dos decimales, `BOB`, **la misma `Idempotency-Key` del retiro**), pide el código después, verifica y recién con la evidencia pide el retiro (`evidenciaMfa`, nunca `factorMfa`). Otro monto/destino → otro desafío. Timeout al pedir el retiro → reintento con la MISMA evidencia y clave, sin otro código. | `flutter test test/widget/pantalla_retirar_segundo_factor_test.dart test/widget/pantalla_retirar_test.dart test/contrato` | 29 tests PASS (`evidencia/app-flutter-tests.txt`) |
| 2 · Estados y textos es-BO | Código equivocado, vencido (cuenta regresiva visible), agotado/ya usado, sin conexión a mitad (reintenta el mismo código), sin segundo factor (CTA «Activar mi segundo factor» → pantalla nueva `/identidad/segundo-factor`), factor recién reinscripto, demasiados intentos, doble toque, reenvío con espera de 30 s solo si el factor es un mensaje. `CampoOTP` y `Boton` existentes. Ni el código ni la evidencia a log (el diagnóstico de la app solo imprime método, estado y código de error). | ídem + `test/widget/pantalla_segundo_factor_test.dart` | 4 tests PASS (inscripción TOTP) |
| 3 · Otros consumidores de step-up | Revisados `apps/portal-socios`, `apps/backoffice`, `apps/web` y el resto de `apps/movil`: **ninguno manda código crudo**. Portal del socio: `flujo-de-retiro.ts` hace desafío `RETIRO` → verificación → `retirar(…, evidenciaMfa)` (sin ligadura: la ruta del socio fija cuenta y destino). Backoffice: todos los actos (cuentas destino, roles, usuarios, cuentas de servicio, cumplimiento) obtienen la evidencia con `DialogoDeActo`/`firma-atada` y la mandan como `evidenciaMfa`. `apps/web` no tiene step-up. En `apps/movil` el retiro de la billetera era el único. | `grep -rn "factorMfa" apps` (solo queda el texto de la etiqueta del campo OTP y comentarios) | sin hallazgos que arreglar fuera de `movil` |
| 4 · Simulador y pacto | `packages/simulado/scripts/guardias.mjs` (conectado en `servidor-mock.mjs`): `factorMfa` sin evidencia → 422 `AP-CU11-07`; sin evidencia → `AP-CU11-02`; `evidenciaMfa` que no es JWT (cualquier ruta) → `AP-CU11-07`. Prueba de contrato Dart `test/contrato/contrato_del_retiro_test.dart`: lee `contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json`, comprueba que la huella SHA-256 (vector del pacto) coincide, que la ligadura del desafío y el retiro que la app manda dan la misma huella, y ejecuta el **mismo código del simulador** (`guardia-cli.mjs`): acepta el cuerpo nuevo y rechaza el de antes. | `yarn workspace @aportaya/simulado test:front` · `flutter test test/contrato` | 576 PASS (9 nuevos de la guardia) · 2 PASS |
| 5 · Pruebas | Unidad/dominio y widget (arriba); goldens Linux de la pantalla: 4 estados × 2 temas × 3 anchos (360/412/600) con letra al 130 % = 24 PNG en `evidencia/visual/`, **mirados** (se corrigieron dos defectos que solo se veían en la captura: una tarjeta vacía y el panel del código bajo el pliegue → ahora se desplaza a la vista, sin animación con movimiento reducido). Servidor: `RetiroConStepUpLigadoDeExtremoAExtremoTest` recorre `SegundoFactorStepUp` real → `CU11RetirarSaldo` real sobre PostgreSQL: misma ligadura **pasa**, otro monto **rechaza**, código crudo **rechaza**, evidencia reutilizada **rechaza**. | `./gradlew :servicios:nucleo-financiero:test --tests '*RetiroConStepUpLigadoDeExtremoAExtremoTest'` | 4/4 PASS (`evidencia/nucleo-retiro-step-up-ligado.xml`) |
| 6 · `GRUPOS_SERVICIO_CLAVE` | Ya estaba declarada en `docker-compose.coolify.yml:500` (y en `generar_compose.py`) como `${GRUPOS_SERVICIO_CLAVE:-}`, sin valor por omisión. Faltaba en `despliegue/TEST.md`: se documentó cómo se carga (las tres variables, de dónde sale cada valor, qué pasa si falta) y una prueba (`test_generar_compose.py`) vigila las tres declaraciones y el runbook. | `python3 -I scripts/test_generar_compose.py` | 10 tests OK |

Cambio de contrato (aditivo, regla 96.4): **identidad 2.2.0** — `SalidaDesafioDeStepUp.tipoDeFactor` opcional (TOTP/CORREO/SMS/WHATSAPP/RESPALDO). La app lo usa para decir de dónde sale el código y ofrecer reenvío solo si hay un mensaje que reenviar; un cliente que lo ignora sigue funcionando. Prueba: `SesionesStepUpWebTest.elDesafioDiceSuFactor` (webTest de identidad completo: 212 PASS, `evidencia/identidad-sesiones-step-up-web.xml`). Catálogos regenerados (`catalogo-operaciones.json`, `operaciones.json`), clientes y `simulado` regenerados sin diff.

Gates (serial, en este orden, sobre la rama ya mezclada con `origin/pablo/tren8-20261210` y `origin/dev`): `testBarrido` BUILD SUCCESSFUL · `verificar_criterios.py` «Sin divergencias» · `verificar_matriz_negativa.py` `TOTAL con=310 huecos=0` (sin tocar EXCEPCIONES) · `spotlessApply` sin diff · `catalogo_de_datos.py --escribir`, `generar_catalogo_operaciones.py`, `generar_postman.py`, `generar_gateway.py --verificar` (exit 0) sin diff. `flutter test --timeout 60s --dart-define=PAGOS_DE_PRUEBA=true` (el comando de `test:suite`) completo de `apps/movil`, ya mezclada la rama: **2413 PASS, 0 fallos, 1 skip previo** (sin el define, 20 tests de recarga/cobro fallan porque «Simular pago» pasó a ser constante de compilación en dec11 lote5: no es de este trabajo).

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Camino real con ambos servicios levantados (app → gateway → identidad → nucleo-financiero) | `BLOQUEADO` (entorno, no hay TEST ni stack completo en esta sesión) | Levantar identidad + nucleo-financiero + gateway y correr el retiro de la app (o `retiro-con-segundo-factor.e2e.ts` del portal) con una cuenta con TOTP; apagar identidad a propósito (regla 98.8.4). Mientras tanto el pacto está cerrado contra un doble en tres niveles (regla 65): correcto / límite / inválido, declarado. |
| App en dispositivo / iPhone | pendiente de Pablo | la prueba en el teléfono (fuera del alcance de esta sesión) |

## Evidencia

`docs/trabajo/2026-12-10-dec11-lote8/evidencia/`: `app-defecto-antes-del-arreglo.txt` · `nucleo-retiro-step-up-ligado.xml` · `identidad-sesiones-step-up-web.xml` · `app-flutter-tests.txt` · `simulado-compose.txt` · `visual/` (24 capturas).

## No cubierto

- **Nada se ejercitó contra identidad real emitiendo y nucleo-financiero real verificando en el mismo entorno.** El emisor de evidencia es el doble de identidad de `EmisorDeEvidenciaDePrueba` (claims del pacto; identidad prueba su lado en `CU04StepUpLigadoTest`/`CU04DesafiosEntreReplicasTest`).
- La app no se corrió contra el servidor real ni en un teléfono; el transporte es `http_mock_adapter`. «Abrir mi app de autenticación» (`url_launcher` con `otpauth://`) no se ejercitó.
- La cuenta regresiva y el reenvío se probaron con reloj inyectado, no esperando 5 minutos.
- La inscripción del segundo factor (`/identidad/segundo-factor`) tiene 4 pruebas de widget y entra al inventario de capturas, pero **no tiene goldens propios** (solo la pantalla de retiro los tiene).
- No se probó con lector de pantalla; los nombres accesibles y la jerarquía de encabezados están en el código y la inspección fue visual.

## Desvíos del plan

- Se agregó la pantalla de inscripción TOTP y `tipoDeFactor` en identidad: no estaban en el encargo literal, pero sin ellas «CTA para inscribirlo» llevaba a una ruta inexistente y «SMS o TOTP según diga el desafío» no era decidible. Ambas son aditivas.
- Se borró la prueba temporal `retiro_defecto_codigo_crudo_test.dart` (era mía, creada para demostrar el defecto; su salida quedó como evidencia).
- Se tocó `apps/movil/test/capturas/rediseno/inventario.dart` para (a) registrar la ruta nueva y (b) declarar `/pasanaku/unirse/pendiente` (trampolín de dec10 lote6 que dejaba el inventario en rojo en la rama base). Es la única edición fuera del defecto; si otra sesión ya lo arregló, el merge lo dirá.

## Riesgos residuales y deuda

- `verificar_boveda.py` falla con `FALLA · ninguna cifra desfasada en los planes` (docs/planes dicen 226 restricciones / 375 tablas; son 228 / 377). **Es previo**: falla igual en `pablo/tren8-20261210` sin mis cambios (lo comprobé con `git stash`) y no toca nada de esto. Clasificación: `PRODUCT_BUG` de documentación de otra sesión; registrado, no corregido (regla 00 §3).
- Un retiro que fallara en la red **después** de que nucleo-financiero consumió la evidencia y respondiera 201 se reintenta con la misma clave: depende de que `CU11RetirarSaldo` devuelva el recibo de la misma `Idempotency-Key` antes de volver a exigir MFA. Hay prueba de idempotencia del caso de uso (`CU11IdempotenciaTest`), pero no de la secuencia completa con evidencia ya consumida.
- Cambios de dinero: esta tarea no calcula ni mueve importes; solo cambia cómo se autoriza el retiro. No genera asientos nuevos (91.6 no aplica; la idempotencia y el rechazo sin orden están en las pruebas de arriba).

## Decisiones y ambigüedades

- **Supuesto a confirmar con Pablo:** el reenvío del código = abrir otro desafío (no hay endpoint de reenvío en identidad), con 30 s de espera visibles y solo para factores por mensaje. El vencimiento mostrado es el `expiraEn` que dice el desafío (5 min).
- **Supuesto a confirmar con Pablo:** la inscripción del segundo factor desde la app se limita a TOTP (los endpoints que existen en identidad); cambiar un factor ya inscripto se deriva a soporte (AP-CU04-09), como dice el contrato.
- `factorMfa` sigue en el contrato de nucleo-financiero como `deprecated` hasta 2026-12-31; el simulador ya lo rechaza. Retirarlo del contrato es decisión de coordinación con quien consuma (fuera de esta tanda).

> Nota (orquestador, 2026-12-10): `RetiroConStepUpLigadoDeExtremoAExtremoTest` se llama ahora `CU11RetiroConStepUpLigadoTest`, para correr en `integrationTest` (PostgreSQL real) y no en el corredor de 5 s. La evidencia conserva el nombre con el que se ejecutó.
