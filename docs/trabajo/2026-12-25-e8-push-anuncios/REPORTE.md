> **AVANCE: 22 / 37 — 59,5 %.** Once están en #978; las otras once, en commits locales sin subir.

# Reporte — E8: push que dice lo que pasó, campañas con medición y anuncios

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e8-push-anuncios-20261225`
- Peldaño alcanzado: H1 en `TESTED`, con capturas miradas, contra un proveedor de push doble. Nada llegó a un teléfono. H2 en `TESTED`, en local: backend con PostgreSQL real, pantallas contra un doble de la API. De H3 hay un arreglo local; H4 está sin empezar.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Cada hecho del catálogo con push tiene texto propio, sin cifras ni variables; deuda y sanciones van en neutro | `gradlew :servicios:notificaciones:test` | PASS · `evidencia/h1.txt` |
| H1.S1.M2 | El push sale con el texto y la pantalla de su hecho | `integrationTest --tests '*PushDelChat*' --tests '*PushPorHecho*'` | PASS |
| H1.S1.M3 | La bandeja guarda la misma pantalla en `url_accion` | `PushDelChatResilienciaTest` | PASS |
| H1.S1.M4 | La franja de envío rige en hora de La Paz | `VentanaDeEnvioTest` | PASS |
| H1.S1.M5 | Lo mismo con el rol `svc_notificaciones` | `PushPorHechoRolRealResilienciaTest` | PASS |
| H1.S2.M1 | Crear y listar campañas aceptan el permiso de quien gestiona | `:servicios:publicidad:webTest` | PASS |
| H1.S1.M6 | La app abre los diez destinos que manda el servidor y rechaza desconocidos o manipulados | `flutter test test/unidad/ruta_del_aviso_test.dart` | PASS |
| H1.S2.M4 | El permiso del administrador no abre altas, expedientes, usuarios ni cuentas de socios | `webTest --tests '*AdministrarPublicidad*'` | PASS, 26 rutas en 403 |
| H1.S2.M5 | Capturas por permiso, en tres anchos y dos temas | `visual-campanas-por-permiso.e2e.ts` | PASS, miradas |
| H1.S2.M2 | El administrador ve Publicidad; no aprueba ni modera | `matriz-de-roles.spec` + siembra dos veces | PASS |
| H1.S2.M3 | Quien crea ve sus campañas, sin «Revisar» | `pantalla-de-campanas.spec` | PASS |
| H2.S1.M1 | ADR-086 y CU-180 a CU-182 | `verificar_boveda.py` | PASS · `evidencia/h2-avisos.txt` |
| H2.S1.M2 | Modelo de campaña, destinatario, permiso y política | `aplicar.sql` dos veces | PASS |
| H2.S1.M4 | Quien escribe el aviso no lo aprueba; corregirlo lo vuelve a borrador | `--tests '*CU180*'` | PASS |
| H2.S1.M5 | Una vez por persona, con dos réplicas y con corte a la mitad | `--tests '*CU181*'` | PASS |
| H2.S1.M6 | Descanso y tope configurables | `PoliticaDeMarketing` | PASS |
| H2.S1.M7 | Números con definición; la conversión se cuenta con el pago aplicado en el mayor | `--tests '*CU182*' '*PermisoYConversion*'` | PASS |
| H2.S1.M8 | 401 y 403 por operación | `CampanasPushWebTest` | PASS, 24 |
| H2.S2.M1 a M4 | Lista, editor con vista previa, prueba, aprobación, resultados, menú y capturas | specs + `visual-avisos.e2e.ts` | PASS |

## A medias
### H2.S1.M3 — Consentimiento de marketing separado, con baja
- Qué anda: `notificaciones` recibe el permiso por evento, gana la decisión más nueva y sin permiso no sale nada.
- Qué no anda: nadie puede dar ni retirar el permiso todavía, así que hoy todo público alcanza a cero personas.
- Qué falta exactamente: la operación en `identidad` que lo guarda y publica `consentimiento_marketing_cambiado`, y su pantalla en la app (H4.S1.M2).
- Dónde quedó: pacto propuesto en `contratos/pactos/identidad-notificaciones-consentimiento-marketing.json`; rama local, compila.

### H3.S1.M5 — P0: la entrega y la liquidación de anuncios fallan con el rol real de la base
- Qué anda: con `svc_publicidad`, impresión, clic, conversión, tope diario y consumo dan lo correcto. Las 4 pruebas fallan sin el arreglo y la suite de `publicidad` pasa (537).
- Qué no anda: en `dev` sigue roto. La base rechaza la impresión y el consumo del mes se lee en 0,00, así que la liquidación facturaría de menos.
- Qué falta exactamente: subir el arreglo en el PR de anuncios.
- Dónde quedó: commit local, compila. No está en este PR.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S3.M2, H3.S1.M1 a M4, H3.S1.M6 a M8, H4 (12 microtareas) | TODO | nada externo; van en PR separados |
| H2.S3.M1 | DESCARTADO | pasó a E5 |

## Evidencia
- `evidencia/h1.txt`, `evidencia/h2-avisos.txt`, `evidencia/h3-anuncios-rol-real.txt`. Artifact de capturas: `backoffice-capturas-<sha>` del CI de #978.
- Fuentes para H2 y H3: [entrega en FCM](https://firebase.google.com/docs/cloud-messaging/understand-delivery) («recibido» solo en Android), [App Review 4.5.4](https://developer.apple.com/app-store/review/guidelines/) (consentimiento y baja dentro de la app) y [norma MRC móvil](https://mediaratingcouncil.org/sites/default/files/Standards/062816%20Mobile%20Viewable%20Guidelines%20Final.pdf) (50 % visible durante 1 s).

## No cubierto
- El recorrido completo de un aviso (pantalla, API, base y proveedor juntos): las pantallas se probaron contra un doble.
- El toque desde la app: el servidor lo acepta, la app todavía no lo informa (H4.S1.M3).
- FCM y APNs reales y un teléfono: no hay credenciales.
- Las capturas usan un doble de `publicidad`; el permiso real lo prueban las pruebas web.
- Tocar un aviso real en la app: se probó la validación de la ruta, no el toque.
- El orden entre el push y la bandeja en la app: la app todavía no lee la bandeja del servidor (H4.S1.M4).

## Desvíos del plan
- Los clientes generados y `packages/simulado` se construyeron en el contenedor; no se versionan.

## Riesgos residuales
- Si el proceso muere justo después de que el proveedor aceptó un aviso, no se reintenta: alguien puede quedarse sin recibirlo.
- Un evento nuevo sin texto seguro sale con el general. La prueba contra el catálogo lo detecta en CI.
- Con el horario corregido, los avisos no obligatorios entre las 17:00 y las 21:00 salen en el día y los de 4:00 a 8:00 esperan. Es lo que la configuración ya decía.

## Decisiones y ambigüedades
- **Falta que el negocio confirme** el descanso (20:00 a 09:00) y el tope (2 avisos cada 7 días). La pantalla los muestra como provisorios.
- `ADMIN_PLATAFORMA` y `SUPER_ADMIN` reciben `PUBLICIDAD_ADMINISTRAR`, que no abre nada de socios.
- Deuda, sanción, restricción, entrega de la bolsa y transferencia recibida van en neutro en la pantalla bloqueada (acordado con la orquestadora y R3).
- `menu.ts` es de E5: la orquestadora autorizó cambiar tres `requiere`.
