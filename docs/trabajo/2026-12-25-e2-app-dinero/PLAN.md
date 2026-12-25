# Plan — E2: cargar, pagar, retirar e inicio rápido en la app

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`apps/movil`, `despliegue/TEST.md`, `docs/trabajo`) · Predecesor: ninguno (orquesta `session_017i5ctAPMoR9XYA3eHbvrwZ`)
- Resultado observable: en Inicio se ven **Cargar**, **Pagar** y **Retirar**; en una build de prueba se simula una carga desde la primera pantalla, rotulada como prueba; se paga a un negocio escaneando su QR viendo antes a quién y cuánto; se retira a la cuenta guardada sin escribir ningún identificador; Inicio pide menos y tarda menos.
- Kill-test: abrir Inicio y no encontrar «Pagar»; o abrir Retirar y que pida un identificador; o compilar la web con `PAGOS_DE_PRUEBA=true` y no ver «Simular» antes de generar un QR.

## Hallazgos (fase 1)

### Hechos, con ruta
1. `apps/movil/docker/Dockerfile.movil-web:56-57` compila sin `PAGOS_DE_PRUEBA`; `.github/workflows/apk-de-prueba.yml:130` sí lo pasa. La constante se lee en `lib/proveedores/pagos_de_prueba.dart`: sin el define, «Simular» no existe en la web. Hallazgo del pedido, **confirmado**.
2. «Simular pago» solo se dibuja en `acciones_del_cobro.dart`, dentro de `CobroDeRecarga`: después de cotizar y de crear la orden. **Confirmado**.
3. Con la identidad sin verificar, `ResolverCuenta` (`resolver_cuenta.dart`) reemplaza **todo** Inicio por un mensaje: las acciones desaparecen. El desvío a `/identidad/requerida` ya existe (`acceso_a_rutas.dart`), pero nadie llega a él porque el botón no está.
4. En `/identidad/requerida`, «en revisión» solo ofrece consultar aunque falten fotos: `pendientesDeKyc` lo sabe y no se usa ahí.
5. `pantalla_escanear.dart` solo acepta invitaciones. El servidor **ya** tiene `POST /billetera/qr/lecturas` y `/billetera/qr/pagos` (`nucleo-financiero.yaml:1066,1094`), y la app no los llama. El contenido es `PSNK1.<id>.<firma>` (`ContenidoDeQr.java`) y el contrato exige que viaje en el cuerpo, nunca en la URL.
6. `SalidaQrLeido` trae la cuenta enmascarada y **no** el nombre del negocio: hueco de contrato (E1).
7. `cu11_cuenta_de_retiro.dart:40` devuelve siempre `null` y `pantalla_retirar.dart` pide el identificador a mano. **Confirmado**. Ninguna ruta le da al titular su cuenta de retiro ni el estado de su retiro: `GET /billetera/retiros/{id}` exige `AUDITORIA_LEER`.
8. **No estaba en el pedido:** la app pide el retiro sin `cotizacionId`, y `CotizarOperacion.java` la exige por omisión (`aportaya.cotizacion.exigir-previa:true`) → un retiro con costo se rechaza con `AP-CU11-10`. Entra al alcance (H4.S1.M3): sin eso, retirar no anda.
9. **No estaba en el pedido:** después de un retiro no se vuelve a leer el saldo (`cu11_retirar_saldo.dart`).
10. `proxima_cuota.dart` pide las cuotas con `await` dentro de un `for` y `/grupos/participaciones` se pide aparte en `misGruposProvider`. Además Inicio encadena cuenta → saldo → (movimientos, grupos) porque `movimientosBilleteraProvider` recién se observa dentro de `exito:`. **Confirmado**, y la cadena es más larga que lo descrito.
11. `apps/movil/docker/nginx.conf`: todo con `no-cache`, sin `Upgrade`; el chat usa `wss://<host>/api/v1/conversaciones/tiempo-real` (`canal_en_vivo_websocket.dart:14`), así que en la web el canal en vivo no puede abrir. Es el único nginx de la app web.
12. El guion que construye la web en el host (`/opt/aportaya/bin/construir-movil-web.sh`) está fuera del repositorio (`despliegue/host/reconstruir-si-cambio.sh:262`).

### Desconocidos
- Forma final del contrato de E1 (pedida por mensaje el 2026-12-25; mientras tanto, doble declarado).
- Si TEST tiene el proveedor de recargas en modo prueba: no se accede a ese servidor (prohibido en el pedido).

## Estándares usados y qué cambiaron

| Fuente oficial | Qué dice | Qué cambió en el diseño |
|---|---|---|
| [Reglamento Delegado (UE) 2018/389, art. 5](https://www.legislation.gov.uk/eur/2018/389/article/5/data.htm) (vinculación dinámica) | Quien paga conoce **importe y beneficiario**; el código es específico de ese importe y beneficiario; cambiar cualquiera lo invalida | Pago por QR: importe y negocio juntos en la pantalla que autoriza y **en el botón** («Pagar Bs 45,00»). Retiro: cambiar monto o cuenta descarta cotización, desafío y evidencia. Es referencia de calidad, no norma aplicable en Bolivia |
| [WCAG 2.2, 3.3.4](https://www.w3.org/WAI/WCAG21/Understanding/error-prevention-legal-financial-data) (AA) | Una transacción financiera se puede revertir, verificar o **confirmar** antes de cerrarla | Leer el QR nunca paga: hay una pantalla de revisión con salida. «Instantáneo» es lo que pasa **después** de confirmar |
| [EMVCo QR presentado por el comercio](https://www.w3.org/2020/Talks/emvco-qr-20201021.pdf) y su adopción en [HKMA](https://www.hkma.gov.hk/media/chi/doc/key-functions/financial-infrastructure/infrastructure/retail-payment-initiatives/Common_QR_Code_Specification.pdf) | El nombre del comercio se muestra para verificar; sin importe en el QR, se le pide a quien paga | Nombre del negocio primero, cuenta enmascarada debajo; QR estático → campo de importe. Sin nombre, la pantalla lo dice en vez de inventarlo |
| [RFC 9111 §5.2.2.4](https://www.rfc-editor.org/rfc/rfc9111.html) y [RFC 8246](https://www.rfc-editor.org/rfc/rfc8246.html) | `no-cache` = revalidar antes de reusar; `immutable` solo para lo que no cambia en su vida útil | `immutable` de un año **solo** a nombres con huella; el resto, `no-cache` |
| [Flutter, despliegue web](https://docs.flutter.dev/deployment/web) | `--web-content-hash` existe desde Flutter 3.50; `index.html`, `flutter_bootstrap.js`, etc. van con `no-cache`; un archivo faltante debe dar 404, no `index.html` | El proyecto fija 3.44.8 (sin esa opción): el Dockerfile le pone huella a `main.dart.js`. Lo que tiene huella y no existe responde 404 |
| [nginx, WebSocket](https://nginx.org/en/docs/http/websocket.html) | `Upgrade` es salto a salto: hay que pasarlo explícito, con `map`; corta a los 60 s sin datos | `map $http_upgrade`, HTTP/1.1 y plazo largo **solo** en la ruta del chat |

## Alcance
- IN: `lib/pantallas/billetera`, Inicio, `lib/dominio` y `lib/proveedores` de esos flujos, `lib/navegacion`, `apps/movil/docker`; `pantallas/pasanaku` por latencia y por `pantalla_escanear.dart` (el escáner central es de ese dominio y el objetivo 3 lo pide); `pantalla_identidad_requerida.dart` (objetivo 2); `despliegue/TEST.md`; pruebas de todo eso.
- OUT: `pantallas/alianzas`, `pantallas/conversaciones` (E4), `pantallas/soporte` (E5), `servicios/*`, `apps/backoffice`, ramas `test` y `main`, servidor de TEST.
- Ambigüedades registradas:
  - **A1 (del pedido, sin confirmar):** la cuenta de retiro es la misma que la de cobro. Supuesto: sí; «Registrar mi cuenta» lleva a `/pasanaku/mi-cuenta-de-cobro`. Confirmar con: el usuario.
  - **A2 (resuelta):** ¿un pago por QR pide segundo factor? **Sí, siempre**: decisión del usuario según el contrato 3.0.0 de E1 (`8aa6fe8e`, 2026-12-25). Sigue siendo inmediato después de confirmarlo. Agrega H2.S1.M5.
  - **A3:** «Aportar» era la acción destacada de Inicio; ahora lo es «Cargar» y «Aportar» queda cuarta (y con su tarjeta propia cuando hay cuota). Confirmar con: el usuario.
  - **A4:** en pantalla el verbo pasa a «Cargar»; el sustantivo («tu recarga») y los nombres del dominio (CU-10) no cambian. El tutorial que dice «Recargar» es de E5: se le avisa.

## H1 — Cargar, Pagar y Retirar a la vista, y simular en pruebas
**CA:** Dado Inicio, cuando la persona lo abre, entonces ve Cargar, Pagar y Retirar aunque su identidad no esté verificada; y en una build de prueba, dado Cargar recién abierto, entonces ve «Simular carga» rotulado como prueba.
**DoD:** pruebas dirigidas en verde + capturas en 3 anchos y 2 temas miradas.
**Estado:** HECHO

### H1.S1 — Inicio y simulación
**CA:** Las tres acciones a la vista en 360, 768 y 1280; simular nunca aparece sin el define.
**DoD:** `flutter test test/billetera test/widget` · **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Acciones de Inicio: Cargar (destacada), Pagar, Retirar, Aportar | Las tres primeras están y abren su ruta | `flutter test test/billetera/acciones_de_inicio_test.dart` → PASS | HECHO |
| H1.S1.M2 | «Simular carga» en la primera pantalla de Cargar, rotulada «Entorno de prueba» | Con el define se ve sin generar QR y acredita por el camino real; sin el define no está | `flutter test test/billetera/simular_carga_test.dart` con y sin define → PASS | HECHO |
| H1.S1.M3 | Acceso «Simular» en Inicio, solo en builds de prueba | Se ve en Inicio con el define; no sin él | misma suite → PASS | HECHO |
| H1.S1.M4 | `ARG PAGOS_DE_PRUEBA=false` en el Dockerfile web, documentado en `despliegue/TEST.md` | Por omisión apagado; con `true`, el binario trae «Simular carga» | dos `flutter build web` + `grep -c` sobre `main.dart.js` → 0 y ≥1 | HECHO |

### H1.S2 — Identidad sin verificar
**CA:** La acción está, y al tocarla dice qué falta y lleva a ese paso.
**DoD:** `flutter test test/identidad/identidad_requerida_test.dart` · **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Inicio sin billetera activa conserva las acciones | Con 403 o billetera inactiva se ven Cargar, Pagar y Retirar | `flutter test test/billetera/acciones_de_inicio_test.dart` → PASS | HECHO |
| H1.S2.M2 | `/identidad/requerida` nombra la operación, lista lo que falta y lleva a completarlo | En revisión con fotos pendientes: las lista y ofrece completarlas | `flutter test test/identidad/identidad_requerida_test.dart` → PASS | HECHO |
| H1.S2.M3 | Las rutas de pago exigen identidad | `exigeIdentidadVerificada('/billetera/pagar')` es verdadero | `flutter test test/unidad/acceso_a_rutas_test.dart` → PASS | HECHO |

## H2 — Pagar a un negocio con su QR
**CA:** Dado saldo suficiente, cuando la persona escanea el QR de un negocio, entonces ve negocio e importe, confirma y ve el comprobante; y nada se cobra sin ese toque ni dos veces.
**DoD:** suite del pago en verde + capturas · **Estado:** HECHO

### H2.S1 — Escáner, confirmación y comprobante
**CA:** ver H2 · **DoD:** `flutter test test/billetera/pagar_con_qr_test.dart` · **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | El escáner distingue invitación, cobro de AportaYa, QR bancario y otro | Cada clase va a su destino o a su mensaje; el contenido nunca va en la URL | `flutter test test/widget/pantalla_escanear_test.dart` → PASS | HECHO |
| H2.S1.M2 | Dominio: leer y pagar el QR con clave de idempotencia por intento | Doble toque y reintento tras timeout llevan la misma clave; un 4xx la libera | `flutter test test/billetera/pagar_con_qr_test.dart` → PASS | HECHO |
| H2.S1.M3 | Pantalla de confirmación: negocio, importe, saldo; importe a mano si el QR es estático | «Pagar Bs X» recién con importe válido y saldo suficiente | `flutter test test/billetera/pagar_con_qr_test.dart` → PASS | HECHO |
| H2.S1.M4 | Comprobante con negocio, importe, fecha, número y saldo nuevo; se relee el saldo | Solo aparece con el 201 en mano | misma suite → PASS | HECHO |
| H2.S1.M5 | Segundo factor en el pago por QR (nucleo-financiero 3.0.0) | Sin código no se paga; la evidencia va ligada a QR, billetera, importe y clave; ante un corte se comprueba con la misma | `flutter test test/billetera/pagar_con_qr_test.dart` → PASS | HECHO |

## H3 — Inicio más rápido
**CA:** Dado un usuario con 6 grupos y 150 ms por llamada, cuando abre Inicio, entonces `/grupos/participaciones` se pide una vez y el tiempo hasta ver la próxima cuota baja, con los dos números medidos.
**DoD:** medición antes/después en `evidencia/latencia.txt` · **Estado:** HECHO

### H3.S1 — Latencia
**CA:** ver H3 · **DoD:** `flutter test test/rendimiento/latencia_de_inicio_test.dart` · **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Medición con red simulada, **antes** de tocar nada | Número de llamadas y ms, por ruta | la prueba imprime la tabla → `evidencia/latencia.txt` | HECHO |
| H3.S1.M2 | Una sola lectura de participaciones, compartida | 1 pedido por apertura | misma prueba → PASS | HECHO |
| H3.S1.M3 | Cuotas en paralelo con tope de concurrencia; un fallo parcial no tapa el resto | 6 grupos ≤ 2 rondas | misma prueba + `test/pasanaku/aporte_acciones_de_saldo_test.dart` → PASS | HECHO |
| H3.S1.M4 | Saldo, movimientos y grupos se piden a la vez | Movimientos no esperan al saldo | misma prueba → PASS | HECHO |

## H4 — Retirar a la cuenta guardada
**CA:** Dada una cuenta verificada, cuando la persona retira, entonces no escribe ningún identificador, ve cuánto le llega, y después sigue el retiro como solicitado, en proceso y acreditado; sin cuenta, la registra y vuelve.
**DoD:** suites de retiro en verde + capturas · **Estado:** HECHO

### H4.S1 — Cuenta, costo y seguimiento
**CA:** ver H4 · **DoD:** `flutter test test/widget/pantalla_retirar_test.dart test/billetera/seguimiento_de_retiro_test.dart` · **Estado:** HECHO

Simulación del contrato de E1 (regla 65), en tres niveles:
- **correcto**: cuenta verificada; retiro AUTORIZADA → EN_PROCESO → PAGADA.
- **límite**: sin cuenta (200 con `cuenta: null`); en enfriamiento; pendiente de verificar.
- **inválido**: la ruta no existe todavía (404), 5xx, estado desconocido, retiro rechazado o reversado.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Puerto real de la cuenta de retiro (la de cobro, A1); el doble vive solo en las pruebas (`test/comun_retiro.dart`) | Los tres niveles resueltos; nunca un identificador en pantalla | `flutter test test/widget/pantalla_retirar_test.dart` → PASS | HECHO |
| H4.S1.M2 | Sin cuenta: registrarla y volver al retiro | Al volver, la cuenta nueva aparece sin perder el monto | `flutter test test/widget/pantalla_retirar_test.dart` → PASS | HECHO |
| H4.S1.M3 | Cotizar el retiro con la misma clave antes del segundo factor | El retiro viaja con `cotizacionId` si tiene costo | `flutter test test/contrato/contrato_del_retiro_test.dart` → PASS | HECHO |
| H4.S1.M4 | Seguimiento: solicitado, en proceso, acreditado, y rechazado o devuelto | «Acreditado» solo con PAGADA; se vuelve a entrar desde Retirar | `flutter test test/billetera/seguimiento_de_retiro_test.dart` → PASS | HECHO |

## H5 — nginx de la app web
**CA:** Dado un despliegue nuevo, cuando alguien ya tenía la app abierta, entonces recibe la versión nueva sin forzar; lo que tiene huella no se vuelve a pedir; y el chat abre su canal en vivo.
**DoD:** `evidencia/nginx.txt` con nginx real · **Estado:** HECHO

### H5.S1 — Caché y WebSocket
**CA:** ver H5 · **DoD:** `bash apps/movil/docker/probar-nginx.sh` · **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `main.dart.js` con huella en el build web | `flutter_bootstrap.js` apunta al nombre con huella y la app arranca | build + arranque en Chromium → PASS | HECHO |
| H5.S1.M2 | Caché larga solo con huella; el resto revalida | Cabeceras por ruta | guion contra nginx real → PASS | HECHO |
| H5.S1.M3 | Paso de WebSocket | `101` a través del proxy; una petición común sigue sin `Upgrade` | mismo guion → PASS | HECHO |

## H6 — Cierre
**CA:** Dado el trabajo, cuando se revisa, entonces no queda un P0 o P1 propio abierto y el PR está abierto a `dev`.
**DoD:** gates en verde + `REPORTE.md` · **Estado:** HECHO

### H6.S1 — Gates, capturas y entrega
**CA:** ver H6 · **DoD:** salidas en `evidencia/` · **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Formato, análisis y gate de frontend | Los tres con código 0 | `dart format`, `dart analyze --fatal-infos`, `python3 scripts/verificar_frontend.py movil` | HECHO |
| H6.S1.M2 | Regresión de la app | Suite y accesibilidad en verde | `yarn workspace @aportaya/movil test:front` y `test:a11y` | HECHO |
| H6.S1.M3 | Capturas en 3 anchos y 2 temas, miradas y criticadas | Sin P0/P1 abierto | generador + lista de críticas en `evidencia/critica-visual.md` | HECHO |
| H6.S1.M5 | Goldens que cambian, regenerados en Linux y mirados | Pasan sin `--update-goldens`; los no tocados ya pasaban | `flutter test test/goldens` → PASS | HECHO |
| H6.S1.M6 | Prueba intermitente `nota_de_custodia_visible_test` (ajena, hacía fallar la regresión) | Causa demostrada; estable en repetición sin tocar aserciones | la prueba repetida 3 veces y la regresión → PASS | HECHO |
| H6.S1.M7 | P1 de R1 y de la orquestadora: la clave de idempotencia se soltaba sin saber si la operación se hizo | Solo un código de una lista cerrada la suelta; en duda, 401, 403, 409, 429 o un código desconocido la mantienen | `flutter test test/unidad/clave_en_la_duda_test.dart test/billetera/pagar_con_qr_test.dart` → PASS (antes: 35 fallas) | HECHO |
| H6.S1.M8 | gitleaks en rojo: la prueba de nginx usaba la clave de ejemplo del RFC 6455 | La clave se genera al azar; la rama de reemplazo pasa el escaneo sin excepciones nuevas | gitleaks 8.24.3 con la configuración del CI, en tres niveles: #980 falla, `-h2` y `-h3` pasan → `evidencia/escaneo-secretos.txt`. Corrida local; el job del CI queda pendiente hasta subir las ramas | HECHO |
| H6.S1.M4 | REPORTE.md, PR a `dev` y aviso a la orquestadora | PR abierto | enlace del PR | HECHO |

## H7 — Parte 2: una sola confirmación para todo lo que mueve dinero
**CA:** Dado un pago, una transferencia o una compra, cuando la persona confirma, entonces siempre se le pide su segundo factor viendo a quién y cuánto; y dado un pago en duda, cuando la app se cierra y se vuelve a abrir, entonces se comprueba cómo terminó antes de dejar pagar otra vez.
**DoD:** suites dirigidas, regresión y capturas · **Estado:** HECHO

### H7.S1 — Segundo factor común y operación en duda
**CA:** ver H7 · **DoD:** ver filas · **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Componente común `confirmarOperacion`, para que lo use también la compra (E4) | Devuelve la evidencia, o `null` si se cancela; código incorrecto, vencido, demasiados intentos y sin factor se resuelven adentro | `flutter test test/billetera/confirmar_operacion_test.dart` → PASS | HECHO |
| H7.S1.M2 | Propósito propio por acto (identidad 2.7.0): `PAGO_QR`, `TRANSFERENCIA`, `COMPRA` | El pago por QR manda `PAGO_QR` y el retiro sigue en `RETIRO` | `flutter test test/billetera/pagar_con_qr_test.dart` → PASS | HECHO |
| H7.S1.M3 | Transferir pide siempre segundo factor, con el destinatario que devuelve el servidor | Sin código no se transfiere; un corte se comprueba con la misma clave | `flutter test test/widget/pantalla_transferir_test.dart` → PASS | HECHO |
| H7.S1.M4 | La operación en duda sobrevive al cierre de la app | Al reabrir se consulta antes de dejar pagar; no se paga dos veces | `flutter test test/billetera/operacion_en_duda_test.dart` → PASS | HECHO |
| H7.S1.M5 | Destinos nuevos de los avisos push | — | cedido a E8 (`ruta_del_aviso.dart`), avisado el 2026-12-25 | DESCARTADO |
| H7.S1.M6 | Regresión, goldens y capturas de la parte 2 | En verde y miradas | `evidencia/gates-parte2.txt` | HECHO |
| H7.S1.M7 | Recorrido contra el servidor real de E1 (cargar, pagar por QR, retirar, transferir) | Cada saldo cambia una vez y el mayor cuadra | `evidencia/stack-real.txt` | HECHO |
| H7.S1.M8 | Anotar la operación al pedir el código, no al mandarla | Matar la app en el instante del pago no pierde la marca (código escrito a los 8 s) | `flutter test test/billetera/operacion_en_duda_test.dart` → PASS · `evidencia/stack-real.txt` | HECHO |
| H7.S1.M9 | El logo reserva su alto (pedido de la orquestadora) | Lo de abajo no se mueve al cargar la imagen | `flutter test test/widget/logo_aporteo_reserva_alto_test.dart` en `packages/diseno_flutter` → PASS · capturas de portada e ingreso | HECHO |

### H7.S2 — Pedido del 2026-12-25 03:33 (orquestadora)
**CA:** Dado un pago que ya salió, cuando la persona intenta otro del mismo importe a los pocos minutos, entonces la app se lo muestra y le pide confirmar que es otro. **DoD:** ver filas · **Estado:** HECHO
Supuestos: ventana de 10 minutos (el pedido dice «los últimos minutos»). Los movimientos no dicen a quién: se compara importe y moneda; el destino se pidió a E1.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H7.S2.M1 | Aviso de pago igual reciente antes de pagar o transferir | Con un débito igual hace minutos se pide confirmar; si no se pudo mirar, se dice | `flutter test test/billetera/pago_igual_reciente_test.dart` → PASS | HECHO |
| H7.S2.M2 | Transferir en las acciones de Inicio, cuatro iguales; Aportar queda en su tarjeta | Las cuatro a la vista en 320, 360, 768 y 1280 y al 200 % | `flutter test test/billetera/acciones_de_inicio_test.dart` → PASS | HECHO |
| H7.S2.M3 | `CampoOTP` se anuncia habilitado, con su valor y su error | El lector de pantalla puede escribir | `flutter test test/widget/campo_otp_semantica_test.dart` en `packages/diseno_flutter` → PASS | HECHO |
| H7.S2.M4 | Matar la app durante un retiro | Se sabe cómo quedó y no se retira dos veces sin aviso | corte real, `evidencia/stack-real.txt` | HECHO |
| H7.S2.M5 | Repetir el recorrido con #976 y #991, sin parche, y el corte a los 3 s | Ningún segundo pago sin aviso | `evidencia/stack-real.txt` | HECHO |
| H7.S2.M6 | `HundidoAlTocar`: soltar después de desmontarse (apareció en la regresión; ya existía) | No usa una animación liberada | `flutter test test/widget/hundido_al_tocar_desmontado_test.dart` en `packages/diseno_flutter` → PASS | HECHO |
| H7.S2.M7 | Comprobar una operación en duda sin volver a mandarla (P1 de R2) | Al volver a entrar solo se lee: cero pedidos que muevan plata, aunque el servidor no exija la evidencia | `flutter test test/billetera/operacion_en_duda_test.dart` → PASS | HECHO |
| H7.S2.M8 | Decir desde cuándo se puede confirmar tras cambiar el segundo factor (`AP-CU04-11`, `detalle.habilitadoDesde`, #1006) | Con el dato se ve la fecha en hora de La Paz; sin él, el texto de siempre | `flutter test test/billetera/confirmar_operacion_test.dart` → PASS | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El contrato de E1 llega distinto o tarde | Retiro y nombre del negocio contra un doble | Puertos: cambia un adaptador, no las pantallas. Se declara en el reporte |
| Los goldens se comparan en macOS | No se pueden regenerar acá | **Corregido:** el CI los compara hoy en Linux (`ci.yml`, job `app-goldens`); se regeneraron y miraron acá |
| `PAGOS_DE_PRUEBA=true` en producción | Simular plata | `validarGateway` ya bloquea ese caso en release; apagado por omisión |
