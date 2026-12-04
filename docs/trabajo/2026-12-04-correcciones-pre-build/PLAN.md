# Plan — Correcciones antes del próximo build (TestFlight 4)

- Fecha: 2026-12-04 · Repos afectados: PasanakuBackend (monorepo) · Predecesor: `2026-12-03-alta-retomar` (TestFlight 3, build 202612032136)
- Resultado observable: Pablo instala TestFlight 4 y puede, contra TEST, recargar saldo con «Simular pago», registrar su cuenta de cobro (validada y mostrada enmascarada, fijada en el perfil), encontrar el marketplace desde el celular, completar el alta sin quedar trabado por «Tu sesión se cerró», sacar las fotos con una cámara cómoda y confirmar su contraseña. Además, la versión web deja de ser una copia estirada del celular.
- Kill-test: instalar el build y repetir los seis reportes de Pablo. Si uno se reproduce, no está hecho.
- Regla del lanzamiento: **no se compila TestFlight 4 hasta que H1–H6 estén en HECHO o declarados explícitamente fuera del build**. H7 (web) puede ir en un build posterior si Pablo lo decide (A2).

## Alcance
- IN: los seis reportes de Pablo del 2026-12-04 (H1–H6), la adaptación web (H7) y el build y promoción (H8).
- OUT: cambios de reglas de dinero fuera de lo pedido; pasarela real; rediseño de pantallas no mencionadas.
- **Decisiones de Pablo (2026-12-04, AskUserQuestion):**
  - D1 (A1): el «marketplace» son **dos** cosas: (a) el **mercado de turnos dentro del grupo** (traspaso o subasta del cupo, que ya existe en `pantalla_traspaso*.dart`, tiene que verse desde el grupo); (b) la **tienda de aliados**: socios comerciales que ofrecen productos con precio dentro de la app, que se pagan con el **saldo digital** del pozo. Backend existente a reusar: servicio `publicidad` (`socio_comercial`, campañas, publicaciones; `openapi/publicidad.yaml`).
  - D2 (A2): en este build, **ciclo central** de la web en escritorio (inicio, grupos, aporte, cobro, billetera y perfil); el resto en el build siguiente.
  - D3 (A3): **una cuenta de cobro, cambio con espera** (enfriamiento de la regla 91.3.3), enmascarada en el perfil.
  - D4: ejecución en **sesiones de nube con la cuenta actual**.
- Ambigüedades abiertas:
  - A5 — pagar en la tienda de aliados con el saldo: si `publicidad` o `nucleo-financiero` no tienen contrato de compra/canje con débito de saldo, el flujo de dinero (asiento, idempotencia, reversa, qué recibe el aliado y cuándo) es una decisión de negocio. Se implementa catálogo y detalle contra el backend real, y el pago solo si el contrato existe; si no, se registra DECISION_REQUIRED con propuesta de contrato.
- Ambigüedades registradas originalmente (resueltas por D1–D4 salvo A4):
  - **A1 — «marketplace».** En el repo hay dos cosas que encajan: (a) la *postulación de emparejamiento* RF-19 (`docs/entidades/02_grupos_turnos.md` §Conformación Automática: «quiero aportar entre Bs 300 y 500…»), y (b) el *mercado de turnos / traspaso de cupos* (`TurnMarketplaceOffer` en `planes/21 …`, pantallas `apps/movil/lib/pantallas/pasanaku/pantalla_traspaso*.dart`). Supuesto provisorio: (a), porque es la que se llama «marketplace» en la documentación de entidades.
  - **A2 — «versión web».** Supuesto: la app web (`app.aportaya…`, Flutter web de `apps/movil`), no el sitio público `apps/web`. Falta confirmar el alcance: layout de escritorio de verdad (navegación lateral, columnas, tablas) en todas las pantallas, o primero las del ciclo central.
  - **A3 — cuenta de cobro.** «Fijada en el perfil»: una sola cuenta por persona, editable desde el perfil. La regla 91.3.3 exige que el desembolso vaya a una cuenta verificada y que haya un periodo de enfriamiento después de cambiarla. Supuesto: la validación es simulada **solo en TEST** (mismo patrón que «Simular pago»), y en el perfil se muestra enmascarada (`•••• 1234`). El enfriamiento se respeta.
  - **A4 — «Tu sesión se cerró» en el alta.** Puede ser un caso no cubierto por el #586 (este arreglaba el candado al volver de segundo plano). Hay que reproducirlo en TestFlight 3 antes de tocar código.

## H1 — Recarga con «Simular pago» funciona
**CA:** Dado un participante con sesión en TEST, cuando pide una recarga, ve el QR de prueba y toca «Simular pago», entonces el saldo se acredita una sola vez y la pantalla lo muestra.
**DoD:** test de integración de `nucleo-financiero` y test de widget de la app en verde, más la prueba contra TEST real con la salida pegada (pedido y respuesta, sin PII).
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir contra TEST: orden de recarga + `POST /recargas-de-prueba/{ordenId}/pago` | causa identificada (app, gateway, servicio o configuración) | salida de `curl` (sin PII) en `evidencia/h1-repro.txt` | TODO |
| H1.S1.M2 | Corregir la causa con su test en rojo antes | el test reproduce y luego pasa | `flutter test` o `./gradlew :servicios:nucleo-financiero:test --tests <Test>` en verde | TODO |
| H1.S1.M3 | Idempotencia: el doble toque no acredita dos veces | una sola acreditación | test de doble envío en verde | TODO |

## H2 — Cuenta de cobro validada, enmascarada y fijada en el perfil
**CA:** Dado un participante, cuando escribe su cuenta (banco + número), entonces se valida (simulada en TEST), se guarda en su perfil y desde ahí se muestra siempre enmascarada. Cobrar mi turno usa esa cuenta sin pedirla de nuevo.
**DoD:** tests de contrato y de widget; prueba contra TEST; ningún número de cuenta completo en logs ni respuestas de lectura (regla 90.2.1).
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Localizar el contrato de la cuenta destino existente (`apps/movil/lib/pantallas/pasanaku/cobro/*`, `pantalla_retirar.dart`, entregas e identidad) | contrato real documentado | `evidencia/h2-descubrimiento.md` con rutas y líneas | TODO |
| H2.S1.M2 | Validación simulada solo en TEST (mismo patrón que `GuardiaDeRecargaDePrueba`) | en producción no existe; en TEST valida | test del guardia por perfil en verde | TODO |
| H2.S1.M3 | Pantalla del perfil «Mi cuenta de cobro»: alta, validación, vista enmascarada | número mostrado `•••• NNNN` | test de widget + golden | TODO |
| H2.S1.M4 | Cobrar mi turno usa la cuenta del perfil | no vuelve a pedirla | test de widget del flujo de cobro | TODO |

## H3 — Marketplace visible en el celular
**CA:** Dado un participante con sesión, cuando abre la app, entonces encuentra el marketplace (A1) desde la navegación principal y puede usarlo contra el backend real.
**DoD:** test de widget de navegación; prueba contra TEST.
**Estado:** TODO (espera A1)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Inventario: qué del marketplace existe en el backend y en la app | lista con rutas | `evidencia/h3-inventario.md` | TODO |
| H3.S1.M2 | Entrada en la navegación y pantalla conectada al backend | visible y funcional | test de widget + prueba contra TEST | TODO |

## H4 — El alta no se traba con «Tu sesión se cerró»
**CA:** Dada una persona en medio del alta, cuando la sesión anónima o el token vence, entonces puede seguir (o retomar con el correo) sin quedar bloqueada.
**DoD:** reproducción en rojo y luego en verde; prueba en TEST.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Reproducir (A4): qué dispara `MotivoDeSalida.cerrada` durante el alta (`cliente.dart:129/137`, refresco 401) | causa demostrada | test en rojo + `evidencia/h4-causa.txt` | TODO |
| H4.S1.M2 | Corrección: un 401 en el alta lleva a retomar, nunca a un callejón sin salida | test en verde | `flutter test test/…alta…` | TODO |

## H5 — Cámara cómoda en el alta
**CA:** Dada la toma del carnet y la del rostro, cuando se abre la cámara, entonces el encuadre muestra el campo completo sin zoom excesivo (preview con la relación de aspecto del sensor, sin recorte agresivo).
**DoD:** test de widget del layout de la vista previa; captura en teléfono real (TestFlight).
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Causa del zoom (preset de resolución, `FittedBox.cover`, recorte de la guía) en `camara_en_vivo_plugin.dart` y la pantalla de cámara | causa demostrada | `evidencia/h5-causa.md` | TODO |
| H5.S1.M2 | Corrección del encuadre | sin recorte que agrande la imagen | test de widget + golden | TODO |

## H6 — Contraseña repetida y alta más linda
**CA:** Dado el paso de la contraseña (alta y retomar), cuando la persona la escribe, entonces tiene que repetirla, puede mostrar u ocultar las dos, y no avanza si no coinciden. El alta se ve mejor (revisión visual con criterio del sistema de diseño).
**DoD:** test de widget de coincidencia; matriz de capturas 3 anchos × 2 temas; revisión `ui-quality-review` sin hallazgos Altos.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Campo «Repetí la contraseña» con mostrar/ocultar en paso 1 y en `PasoClaveAlFinal` | no avanza si no coinciden | test de widget en verde | TODO |
| H6.S1.M2 | Pasada visual del alta (jerarquía, espaciado, ilustraciones, estados) | revisión sin Altos | informe + capturas mirados | TODO |

## H7 — Versión web adaptada de verdad
**CA:** Dado un navegador de escritorio, cuando se abre la app web, entonces la navegación, el ancho y la composición son de escritorio (no la columna del celular estirada), en las pantallas del alcance de A2.
**DoD:** capturas 1280 y 1440 en ambos temas, miradas; e2e de navegación en verde.
**Estado:** TODO (espera A2)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Diagnóstico de la web actual (capturas y lista de pantallas) | informe | `evidencia/h7-diagnostico.md` | TODO |
| H7.S1.M2 | Shell de escritorio (navegación lateral fija, contenedor con ancho máximo, columnas) | layout de escritorio activo ≥ 1024 px | test de widget por ancho + capturas | TODO |
| H7.S1.M3 | Adaptación de las pantallas del alcance | cada pantalla con su versión de escritorio | capturas por pantalla miradas | TODO |

## H8 — Build y promoción
**CA:** TestFlight 4 subido desde `origin/test` con H1–H6 (y H7 si entra) mergeados a `dev` y `test`.
**DoD:** regresión completa y `yarn lint` en verde antes del PR; PRs a `dev` y `test` mergeados; `Upload succeeded`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | PR a `dev` y a `test` con CI en verde | mergeados | `gh pr view` → MERGED | TODO |
| H8.S1.M2 | TestFlight 4 desde `origin/test` | subido | `Upload succeeded` · `EXPORT SUCCEEDED` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La cuenta «simulada» se cuela en producción | desembolso a cuenta no verificada | guardia por perfil + test que demuestra el 404 en producción (patrón de `GuardiaDeRecargaDePrueba`) |
| H7 es grande | demora el build | A2: decidir si va en este build o en el siguiente |
| Sesiones de nube rechazadas con la cuenta actual | todo corre en la Mac, más lento | decidir con Pablo dónde se ejecuta |
