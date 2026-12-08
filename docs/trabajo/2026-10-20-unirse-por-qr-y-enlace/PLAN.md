# Plan — Unirse a un grupo con la imagen del QR o con el enlace

- Fecha: 2026-10-20 · Repos afectados: PasanakuBackend (identidad, grupos, apps/movil) · Predecesor: `docs/trabajo/2026-10-19-enlace-de-grupo-qr/`
- Resultado observable: el organizador invita solo con dos opciones —QR (imagen que se manda a WhatsApp) y enlace—; quien recibe abre «Grupos → Unirse a un grupo», sube la imagen del QR desde su galería o pega el enlace, la app valida contra el servidor que el grupo existe y manda la solicitud; el organizador ve una tarjeta por persona con nombre, teléfono y correo y la acepta o la rechaza.
- Kill-test: crear un grupo nuevo en TEST, compartir el QR como imagen, subir esa imagen con otra cuenta en «Unirse a un grupo» y no ver la tarjeta del grupo con «Pedir unirme».

## Hallazgos (2026-10-20, TEST)
- «Crear enlace del grupo» sí creaba enlaces (5 filas en `grupos.enlace_grupo`), pero cada uno nacía inválido: `CU69EnlaceDeGrupo.vigente` exige grupo `CONFORMADO`/`ABIERTO_A_INSCRIPCION` y los dos grupos estaban en `BORRADOR`.
- Causa: faltaba el tópico `aportaya.tarifas.tarifa_congelada` (`KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`); `tarifas` no podía avisar a `grupos` y ningún grupo se abría. Arreglado corriendo `despliegue/host/crear-topicos.sh` (paso documentado en `despliegue/TEST.md`): 257/257 tópicos, los dos grupos pasaron a `ABIERTO_A_INSCRIPCION`.
- Ya existe: `rutaDeInvitacionDesdeQr` (`lib/navegacion/lectura_de_qr.dart`) que acepta el enlace https propio y devuelve `/g/<código>`; `PantallaUnirseAlGrupo` (`/g/:codigo`) que consulta el servidor y pide unirse; `CodigoQR` (qr_flutter); `mobile_scanner` 7.4.1 con `analyzeImage(path)`; `image_picker` 1.2.3; canal nativo `bo.aportaya/compartir`.

## Alcance
- IN: botón «Unirse a un grupo» en Grupos; pantalla para subir la imagen del QR o pegar el enlace; invitar con dos opciones (compartir QR como imagen, compartir/copiar enlace) y enlace creado al entrar; tarjeta de solicitud con nombre, teléfono y correo (backend + app).
- OUT: iOS (sin canal nativo de compartir); producción; invitar a un número (queda la ruta, sin botón en la pantalla de invitar).
- Ambigüedades registradas:
  - El organizador ve nombre completo, teléfono y correo de quien pide (pedido del dueño 2026-10-20: «su nombre y teléfono o correo»). Reemplaza el supuesto anterior «Rosa Q.». Confirmar con el dueño si el correo también debe verse.
  - Quien pide acepta compartir esos datos al tocar «Pedir unirme»: se le avisa en la pantalla.

## H1 — El organizador ve quién pide unirse con nombre, teléfono y correo
**CA:** Dado un pedido por enlace, cuando el organizador abre «Quién pidió unirse», entonces ve el nombre completo, el teléfono y el correo de esa persona.
**DoD:** `gradlew :servicios:identidad:webTest :servicios:grupos:webTest` en verde · deriva del modelo sin pendientes.
**Estado:** HECHO (web 144/144 y 95/95; integración con base real en CI)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | identidad: `MiPerfil` devuelve `nombreCompleto` y `telefono` | el perfil propio trae los dos campos | `gradlew :servicios:identidad:webTest` verde | HECHO |
| H1.M2 | modelo: `solicitud_ingreso.telefono_contacto`, `correo_contacto`; `nombre_visible` guarda el nombre completo | DDL regenerado, sin deriva | `python scripts/generar_ddl.py` + `verificar_boveda.py` OK | HECHO |
| H1.M3 | grupos: guardar contacto al pedir por enlace y devolverlo en la lista | la lista trae `telefono` y `correo` | `gradlew :servicios:grupos:webTest` verde | HECHO |

## H2 — App: invitar con QR o enlace, y unirse subiendo el QR o pegando el enlace
**CA:** Dado un grupo abierto, cuando el organizador entra a Invitar, entonces ve el QR y el enlace con «Compartir QR» y «Compartir enlace»; y cuando otra persona sube esa imagen o pega ese enlace en «Unirse a un grupo», entonces ve el grupo y puede pedir unirse.
**DoD:** `flutter analyze` sin errores nuevos · `flutter test` de las pantallas tocadas en verde · APK v12 construido.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.M1 | Botón «Unirse a un grupo» debajo de «Organizar un grupo nuevo» | el botón lleva a `/pasanaku/unirse-a-un-grupo` | test de widget | HECHO |
| H2.M2 | Pantalla «Unirse a un grupo»: subir imagen del QR (galería) o pegar enlace; valida y abre `/g/<código>` | QR válido/enlace válido navegan; imagen sin QR o enlace ajeno muestran error | test de widget con doble del lector (correcto, límite, inválido) | HECHO |
| H2.M3 | Invitar: enlace creado al entrar; «Compartir QR» (imagen PNG por intent) y «Compartir enlace»/«Copiar»; sin «invitar a un número» | se ven solo las dos opciones | test de widget + `flutter build apk` | HECHO 2026-12-08: los tests de widget del flujo (`flutter test`) y el análisis pasan en el job «Frontend — Flutter y Angular» del CI de `dev` (run 48082739625) y el APK de prueba se arma en CI en `success`; sin corrida local de Flutter · `docs/trabajo/2026-12-08-impl2-sueltos/evidencia/ci-verde-frontend-dev.txt` |
| H2.M4 | Solicitudes: tarjeta con nombre, teléfono y correo | la tarjeta muestra los tres | test de widget | HECHO |
| H2.M5 | APK v12 | APK en Descargas | `flutter build apk` exit 0 | DESCARTADO 2026-12-08: superada; confirmar con Pablo. «APK v12 en Descargas» lo reemplaza el flujo `apk-de-prueba.yml` (`docs/trabajo/2026-12-08-impl2-sueltos/evidencia/dev-ci-actual.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| WhatsApp recomprime la imagen | el QR no se lee | QR con nivel de corrección M, fondo blanco y margen; probar `analyzeImage` con la misma imagen |
| Pantalla con FLAG_SECURE | no afecta: se comparte un PNG generado, no una captura | — |
| CI rojo previo en `test` (testBarrido, R-BIL-01, f5) | no es de este trabajo | se anota |
| Goldens de la pestaña Grupos cambian (botón nuevo) | `app-goldens` rojo | H2.M6: regenerarlos en Linux con un flujo temporal |

### Agregado durante la ejecución
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.M4 | AP-CU69-12: no crear el enlace de un grupo en BORRADOR | el servidor lo rechaza y no queda enlace | `CU69EnlaceDeGrupoTest.rechazaGenerarSiElGrupoTodaviaNoEstaAbierto` (CI) + `verificar_criterios.py` | HECHO 2026-12-08: `:servicios:grupos:integrationTest --tests *CU69EnlaceDeGrupoTest` con Postgres real → 10/10, incluye «grupo en BORRADOR → AP-CU69-12 y no queda ningún enlace» · `docs/trabajo/2026-12-08-impl2-sueltos/evidencia/enlace-y-limite-grupos.txt` |
| H2.M6 | Goldens de la pestaña Grupos regenerados en Linux | `app-goldens` verde | flujo `goldens-linux-temporal.yml` | DESCARTADO 2026-12-08: superada; confirmar con Pablo. El flujo temporal `goldens-linux-temporal.yml` ya no existe; las goldens de Flutter se comparan en el job «App — goldens (Linux)» de `.github/workflows/ci.yml` (`app-goldens`) |

## H3 — Correcciones tras probar en el teléfono (2026-10-20, 10:03)
**CA:** Dentro de un grupo no aparece «Unirse a un grupo»; «Organizar un grupo nuevo» siempre abre el formulario vacío; un organizador no puede tener más grupos vivos que su `limite_grupos_simultaneos`; el QR se lee después de pasar por WhatsApp.
**DoD:** tests de widget + `CU20Test` (CI, base real) + `HechosPorHttpTest` + decodificación del PNG con compresión.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.M1 | «Unirse a un grupo» solo en la lista de grupos | con `grupoId` no se ve | `acciones_de_grupo_test.dart` | HECHO |
| H3.M2 | `crearGrupoProvider` autoDispose | volver a entrar muestra el formulario | `pantalla_crear_grupo_test.dart` (nuevo caso) | HECHO |
| H3.M3 | Límite de grupos simultáneos en CU-20 (AP-CU20-06) | al tope se rechaza y no se crea | `CU20Test` (CI) · `GruposControllerWebTest` 96/96 · `HechosPorHttpTest` 9/9 | HECHO 2026-12-08: `CU20Test` 20/20 (incluye «al límite de grupos simultáneos → AP-CU20-06 y no se crea nada»), `GruposControllerWebTest` 16/16, `HechosPorHttpTest` 10/10, 0 fallos · `docs/trabajo/2026-12-08-impl2-sueltos/evidencia/enlace-y-limite-grupos.txt` |
| H3.M4 | QR legible tras compresión | 8/8 decodificaciones exactas | `decodificar_qr.py` (OpenCV) | HECHO |
| H3.M5 | Goldens de «mi estado» regenerados en Linux | `app-goldens` verde | flujo temporal | DESCARTADO 2026-12-08: superada; confirmar con Pablo. Mismo motivo que H2.M6: las goldens de «mi estado» las cubre el job `app-goldens` del CI |
