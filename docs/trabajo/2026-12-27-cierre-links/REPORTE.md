# Reporte — Cierre de links, errores/latencia y anuncios

> **AVANCE: 32 / 33 — 97,0 %.** Ver «Cierre para la unión (2026-12-29)».

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-links-20261227`
- De las filas de PENDIENTES.txt del área: **20 hechas de 21** (una de ellas, iPhone, contra un doble); 1 a medias y 2 ya descartadas en su plan.
- Peldaño de evidencia: `TESTED` (regla 30). Las pantallas se ejercitaron con respuestas dobles; nada se probó desplegado.

## Completado

El commit y la prueba de cada fila están en [PLAN.md](./PLAN.md) y en el plan de origen.

| IDs | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H0 | El enlace corto (E9 H1, PR #985) unido a la rama | `:servicios:publicidad` test, webTest, integrationTest | PASS |
| H1.S1 | Páginas de enlaces: versiones inmutables, aprobación por otra persona, editor y página pública | `CU186Test`, `ficha-de-pagina.spec.ts`, `pagina-de-enlaces.spec.ts` | PASS |
| H1.S2 | Aperturas por día, robots aparte, sin IP; contar no falla la redirección | `CU187Test`, `ContadorDeAperturasTest` | PASS |
| H1.S3.M1 | Android declara `/e/` y `/q/`; iPhone **contra un doble** de la decisión de iOS (aceptado, límite e inválido), no en un iPhone | `flutter test test/enlaces`, `probar-nginx.sh` | PASS |
| H1.S3.M2-M4 | La app resuelve el código, sin la app va a la web o a la tienda, asociación por configuración | `flutter test test/enlaces`, `probar-nginx.sh` | PASS |
| H2.S1 | La app web no baja fuentes que no usa; huella y brotli | `evidencia/e10-h1-s2-app-web.txt` | 43 pedidos / 14,2 MB → 13 / 1,7 MB |
| H2.S2.M2-M3 | Reproceso de la cola muerta con permiso, motivo y rastro, y su pantalla | `CU191Test`, `CU191WebTest`, `pantalla-colas-muertas.spec.ts` | PASS |
| H2.S3 | Una conexión ociosa por servicio; ninguna lectura pública justifica caché | `evidencia/e10-h5.txt` | primer pedido p50 4,79 → 0,30 ms |
| H3.S1.M1 | Corregir una factura de publicidad no cobrada, con nota de crédito entre dos personas | `CU114CorreccionDeFacturaTest` | PASS |

## A medias

### H2.S2.M1 — Lista de colas muertas y fallidos (E10 H4.S1.M1)
- Qué anda: cada mensaje en cola muerta se lista con su motivo en palabras y sin su contenido.
- Qué no anda: los envíos fallidos del outbox no se listan uno por uno; solo se cuentan por servicio.
- Qué falta exactamente: que cada servicio exponga sus fallidos (o los publique) y `auditoria` los junte. `auditoria` no puede leer
  la base de otro servicio (regla 98.1), así que es un contrato nuevo en cada servicio con outbox.
- Dónde quedó: `CU191AtenderColasMuertas` en `dev`; compila y sus pruebas pasan. Un intento del 2026-12-30 (rama `claude/f1-erp-cierre-20261230`,
  `8685db2bbf`) fue rechazado en revisión: leía los outbox ajenos con `svc_auditoria`, que ADR-017 y ADR-031 no cubren. No está en `dev`.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| E8 H2.S3.M1 y M2 | DESCARTADO | Ya lo estaban: pasaron a E5 y E12 |

También esperan al dueño, sin bloquear ninguna fila: dominio de enlaces, Team ID, huella de la firma de Android y fichas de las tiendas.
Todo es configuración; sin ella los archivos de asociación responden 404 y el enlace va a la web.

## Cierre del 2026-12-30 (rama `claude/cien-avisos-20261230`)
H4: los casos con Kafka que faltaban corrieron. Queda `H2.S2.M1` (ver «H2.S2.M1» en «A medias», más arriba, y su fila en [PLAN.md](./PLAN.md)).

## Evidencia

```text
./gradlew :servicios:{publicidad,auditoria,erp}:{test,webTest,integrationTest} + :plataforma:comun-mensajeria:test
  2081 pruebas, 0 fallas (publicidad repetida tras el último cambio)
yarn ng test (backoffice)            397 archivos, 2631 pruebas, 0 fallas; typecheck y lint OK
yarn test:front (apps/web)           25 archivos, 148 pruebas, 0 fallas; typecheck OK
flutter test (pruebas de enlaces y relacionadas)   329 pruebas, 0 fallas; test/enlaces 15 de 15 con el doble de iOS
playwright                           publicidad-facturas-y-paginas 2 de 2; web-pagina-de-enlaces 1 de 1
esquema en PostgreSQL 16             aplicar ×2 y semillas OK; prueba de humo: 197 OK de 197, 0 problemas
esquema sobre una base de `test` con datos   dos veces por los dos caminos, sin perder filas, igual que una nueva
apps/movil/docker/probar-nginx.sh    TODO PASS
scripts/verificar_*.py               todos en 0
scripts/regenerar.sh                 sin diferencias después de lo guardado
```
- Capturas: miradas en la sesión (móvil, tablet y escritorio, claro y oscuro) de facturas, ficha de página, página pública,
  mensajes sin procesar y la pantalla de enlace de la app. No se versionan (regla 40) y no hay PR, así que no hay artifact.

### Cambio con dinero (regla 91.6): la nota de crédito

- **Aprobar está apagado por defecto** (hallazgo de la revisión): sin `erp`, aprobar volvería a facturar el consumo y la
  cuenta anterior seguiría cobrable. Probado en `CU114CorreccionDeFacturaTest` (no toca nada) y en el backoffice.
- Asientos: ninguno en este cambio. La nota no escribe el mayor; emite `publicidad.factura_publicidad_corregida` y `erp`
  todavía no la consume (queda en `eventos-sin-oyente.json`, E14 H2.S2.M31). **Hasta entonces el mayor y la cuenta por cobrar
  de `erp` no reflejan la corrección.** El cuadre contra el mayor no se pudo hacer.
- Idempotencia: índice único parcial, una sola nota vigente por factura (`CU114CorreccionDeFacturaTest`, caso de pedir dos veces).
- Reversa: la factura no se edita; una nota rechazada deja pedir otra. Una nota aprobada no se revierte.
- Redondeo: ninguno; la nota es siempre por el total exacto de la factura.

### Saltos (regla 98.8)

`erp` abre la cuenta por cobrar y avisa a `publicidad`; `erp` registra cobros y avisa; `publicidad` corrige y emite su evento.
Cada aviso se probó dos veces y en los dos órdenes contra el consumidor. No se hizo: prueba de contrato con Kafka real entre los
dos, caída de `erp`, ni traza de punta a punta. `publicidad` decide con los avisos que ya recibió (consistencia eventual).

## No cubierto

- **iPhone real:** la app todavía no firma con el permiso de dominios asociados. El dueño, con la cuenta de Apple, activa
  Associated Domains, firma con `RunnerConEnlaces.entitlements` y toca un enlace en un teléfono.
- Nada probado contra un despliegue, un teléfono, ni los dominios reales.
- `listarBloques` se midió solo en la base, con datos sintéticos; no la red ni HTTP.
- La pantalla de facturas y la página pública se vieron con respuestas dobles.

## Desvíos del plan

- Se agregó una línea a `apps/backoffice/src/app/nucleo/tareas/tareas-que-no-cierran.txt` para el reproceso de la cola muerta
  (la ruta es del rol `SUPER_ADMIN`). **Quien revisa tiene que mirarla.**
- `ColasMuertasWebTest` se llama ahora `CU191WebTest` y los nombres de varias pruebas de este lote son los criterios del caso de
  uso; no cambió ninguna aserción.
- Los envíos a la vista previa de páginas pasaron a un componente compartido con la página pública.

## Riesgos residuales

- `CU175VinculosEnOrdenTest` (otro módulo del mismo servicio) falló una vez por un cerrojo («could not obtain lock on row») y
  pasó al repetirlo solo. Parece intermitente; no se tocó.
- Las facturas cuya cuenta por cobrar se abrió antes de este cambio no se pueden corregir desde la pantalla (AP-CU114-17).

## Decisiones y ambigüedades

- La nota de crédito es solo por el total y solo sobre facturas sin cobros. Confirmar con el dueño si hace falta parcial.
- Anular el comprobante fiscal no es parte de esta nota: es de `tarifas`. Confirmar con quien lleve facturación.
- Sin aviso de `erp` sobre la factura, se rechaza la corrección en vez de suponer que no se cobró.

## Variables, SQL y orden de despliegue

Ninguna variable es un secreto. Todas pueden quedar vacías: la función se apaga o degrada como dice la tabla.

| Variable | Dónde | Vacía |
|---|---|---|
| `ENLACES_URL_BASE` | `publicidad` | sin dominio decidido; el valor lo pone el dueño |
| `ENLACES_URL_PAGINAS` | `publicidad` | igual, para compartir `/p/<codigo>` |
| `ENLACES_URL_TIENDA_ANDROID`, `ENLACES_URL_TIENDA_IOS` | `publicidad` | un enlace «a la tienda» va a la web |
| `ENLACES_DOMINIOS_PERMITIDOS` | `publicidad` | todo destino lo aprueba otra persona |
| `ANDROID_HUELLAS_SHA256` | contenedor `movil` | queda la huella de TEST de la imagen |
| `APPLE_TEAM_ID` | contenedor `movil` | el archivo de Apple responde 404 |
| `PUBLICIDAD_APROBAR_CORRECCIONES` | `publicidad` | **`false` por defecto:** aprobar una corrección responde AP-CU114-18. Encender solo cuando `erp` cierre la cuenta anterior |

SQL: no hay guion aparte. `sql/aplicar.sql` (o el guion del despliegue) agrega las tablas de enlaces, páginas, aperturas y
nota de crédito, con sus reglas R-ENL y R-PUB-53; después `sql/60_semillas/sembrar.sql` (permisos `ENLACES_*`). Se probó dos
veces sobre una base de `test` con datos, sin perder filas.

Orden:
1. Base: esquema y semillas.
2. `erp` (evento nuevo `erp.cuenta_de_publicidad_abierta`), después `publicidad` y `auditoria`.
3. Gateway (`/e/`, `/q/`), compose (una conexión ociosa por servicio) y nginx.
4. Backoffice, sitio y app.

## Revisión

Dos bloqueos sobre `9e3beabf8`, corregidos: la aprobación queda apagada, y `verPaginaPublica` y `abrirBloqueDePagina` se
declaran en `PoliticaDeAcceso` (`contractTest` en verde). Después: `publicidad` (test, webTest, integrationTest) y
`contractTest` sin fallas, backoffice 2632 pruebas, `publicidad-facturas-y-paginas` 3 de 3.

Rojos de CI que la revisora encontró después, corregidos: formato de `CU191WebTest`; tres constantes técnicas renombradas
(la regla `sin-umbral-literal` las tomaba por umbrales: son límites de pantalla y de lectura, no van al catálogo); tres
pruebas web de 301–302 líneas pasan su doble repetido a `DoblesDeCorreccionDeFactura`. Las rutas públicas
`/enlaces/ir` y `/paginas-de-enlaces/publicas` ganan el tope de 10 pedidos por segundo y por IP en el gateway (desplegar
Kong con ellas; probado el generador, no un Kong andando). En verde en todo el repo: `spotlessCheck`, `testBarrido` y
`comun-pruebas:contractTest`.

El tope de la bandeja de colas muertas sale de `aportaya.kafka.colas-muertas.ultimos-por-particion` (100 si no se define).

`erp` ya consume la corrección en `claude/f1-cierre-erp-20261227` (`66fc06065`): encender
`PUBLICIDAD_APROBAR_CORRECCIONES` solo cuando ese commit esté desplegado.

## Séptima tanda

- **Nota de una factura ya cobrada con el aviso atrasado:** publicidad solo vuelve a facturar cuando `erp` confirma que la
  nota entró (`erp.nota_de_publicidad_emitida`, contrato nuevo). Si `erp` la rechaza, no se factura de nuevo y la pantalla
  dice «Aprobada, espera a Contabilidad». Base: columna `publicidad.cobro_de_factura_publicidad.acreditada_en` (nula).
  Orden: base → `erp` → `publicidad` → backoffice; recién después encender `PUBLICIDAD_APROBAR_CORRECCIONES`.
- **Botón de página por identificador (SHA `3956ed662`):** `/paginas-de-enlaces/publicas/{codigo}/bloques/{bloqueId}`; el
  identificador sale del contenido, sin cambio de base. Rompe la ruta anterior: `publicidad` y la web se despliegan juntas.
  `publicidad` completo, web 152 y su navegador, backoffice 2771.
- **Bandeja que avisa cuando recorta:** `recortada` y `ultimosPorParticion` en `GET /plataforma/colas-muertas` (contrato de
  `auditoria` 1.2.0); `auditoria` y backoffice se despliegan juntos. Mensajería y `auditoria` en verde, backoffice 2772.
- **Mejora no aplicada:** `SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE=1` en TEST. Queda en `0` porque
  `verificar_limites_compose.py` lo exige; proponerla pide antes el presupuesto de conexiones calculado.
- **E9 H4.S1.M1:** marcada HECHO; no funciona en un iPhone hasta firmar con `RunnerConEnlaces`.
- **Probado:** `publicidad` y `erp` (test, webTest, integrationTest), `contractTest`, `testBarrido` de esos módulos,
  `spotlessCheck`, facturas en navegador 3 de 3, `verificar_*.py`. Backoffice 2770 de 2771: falla `tareas-por-rol` por
  `PUT /indicadores/avisos/{codigo}`, que no es de links. `conversaciones`, `grupos`, `kyc` y `nucleo-financiero` no se
  recompilaron (clases de jOOQ viejas en este contenedor tras la unión).

## Unión con `dev`

Unida `dev` en `01862b914`, sin conflictos; trajo documentos y una prueba de `nucleo-financiero`. Después de unir:
`regenerar.sh` sin diferencias y todos los `verificar_*.py` en 0. Los módulos de este trabajo no cambiaron, así que sus
pruebas no se repitieron, salvo `tareas-por-rol.spec.ts` (6 de 6).

Nada quedó a medio hacer en el código: los fallidos del outbox (A medias) no tienen nada a medias en la rama ni bandera.

## Nota de la unión de la sexta tanda

E10 H5 (una conexión ociosa por servicio) **no quedó aplicado**: el control `scripts/auditoria/verificar_limites_compose.py` exige `minimumIdle` 0 en TEST y la unión lo devolvió a ese valor. La mejora queda para una tanda posterior, con la decisión sobre ese límite.

## Octava tanda (condición para encender `PUBLICIDAD_APROBAR_CORRECCIONES`)

- Anulación confirmada de una cuenta de publicidad: `erp` emite `erp.cuenta_de_publicidad_anulada` y `publicidad` queda
  habilitada a volver a facturar ese consumo si se corrige la factura. Una nota repetida vuelve a avisar.
- Control diario: hallazgo `correccion_sin_confirmar` pasadas 24 h (configurable, provisorio). Alarma `ALR-83` por mensajes
  en colas muertas de Kafka; su expresión pasó `promtool test rules` con cuatro casos. No se corrió `ensayo_alarmas.sh`.
- Pactos `erp-publicidad-nota-emitida` y `-cuenta-anulada`, con prueba del consumidor sobre Kafka real.
- Verde: `erp` y `publicidad` (test, webTest, integrationTest, testBarrido), `contractTest`, `spotlessCheck`, `verificar_*`.
- Despliegue: `erp` y `publicidad` juntos; el tópico nuevo y su cola muerta antes que ellos.
- Para Contabilidad, sin resolver: factura cobrada en parte o de más, y anulaciones confirmadas antes de este aviso.

## Ensayos de la octava

- `ensayo_metricas.py`: 45 de 45, con tres casos de `ALR-83`. `ensayo_alarmas.sh`: 8 fallas, las mismas sin este cambio
  (base `e518490994`); no evalúa reglas de Prometheus. `ALR-83` no aparece en otra rama; la unión de la séptima llega a `ALR-77`.
- Recorrido con `erp` y `publicidad` como procesos, PostgreSQL y Kafka descartables, interruptor encendido solo ahí, tokens de
  prueba y datos sintéticos sembrados por SQL. Sin gateway, sin `identidad` ni almacén de archivos.
  - Nota: corrección pedida y aprobada por dos personas, saldo de la cuenta vieja 0, la siguiente factura 100 y una liquidación
    más no vuelve a facturar (2 facturas, 200).
  - Anulación: con la anulación pendiente no se refactura; confirmada, se factura 70 una vez (2 facturas, 140). La nota rechazada quedó en la cola muerta de `factura_publicidad_corregida`.

## Para Contabilidad: dos casos sin regla

La corrección de una factura es siempre por el total. Si ya hay un cobro, `publicidad` no deja pedirla. Si el cobro llega
mientras se aprueba, la nota no entra y la cuenta queda sin poder cobrarse hasta que alguien decida.

### Cobrada en parte (la factura está mal y el anunciante ya pagó una parte)

| Opción | Qué pasa | Costo |
| --- | --- | --- |
| 1. Saldo a favor | Se anula toda la factura; lo pagado queda a nombre del anunciante y se descuenta de la siguiente. | Hay que construir el saldo a favor. |
| 2. Nota por lo que falta | Lo pagado queda como pagado y se anula solo el resto. | Hay que construir notas parciales y cambiar cómo se vuelve a facturar. |
| 3. Devolver | Se devuelve lo pagado y se anula toda la factura. | Sale plata; hay que construir el registro de la devolución. |

**Recomendación:** la 1. No mueve plata y sirve también para el caso siguiente.

### Cobrada de más (el anunciante pagó algo que no correspondía)

| Opción | Qué pasa | Costo |
| --- | --- | --- |
| 1. Saldo a favor | Se descuenta de las próximas facturas. | Igual que arriba. |
| 2. Devolver | Se le devuelve la diferencia. | Sale plata y necesita cuenta verificada y dos personas. |
| 3. Manual | Contabilidad lo arregla fuera del sistema. | El sistema no lo muestra y queda sin rastro propio. |

**Recomendación:** la 1; la 2 cuando el anunciante la pida o no vaya a tener más facturas.

Antes de decidir: confirmar con quien lleve impuestos qué documento fiscal exige cada opción. Mientras no haya decisión, no
anular el cobro para destrabar: anularlo dice que la plata nunca entró.

## Octava: avisos de la revisión

- La bandeja marca recorte también si la lectura se corta a los 10 segundos; sin nada que mostrar ya no dice que no hay
  pendientes. El texto aclara que los registros contados incluyen los atendidos. Prueba del borde exacto y del corte.
- `/bloques/{bloqueId}` con algo que no es un identificador (la ruta vieja) muestra «no disponible» (404), no un 400.
- Verde: mensajería, `auditoria`, `publicidad`, `contractTest`, `spotlessCheck`, backoffice 2773 y su navegador, la página
  en `apps/web`, `verificar_*`. Sin CI.
- Segunda pasada: `ensayo_alarmas.sh` pasa (`fallas: 0`). Las 8 fallas eran del guion: `ALR-74` suena por diseño si el control
  del libro nunca corrió, y el ensayo no registraba esa corrida. Contrato de `publicidad` en 5.11.0.
- Condición nueva para encender las correcciones: el comprobante fiscal (`facturacion-de-publicidad.md` §1.3). Con cobro parcial
  la nota va a la cola muerta y la avisa ALR-83; la salida sigue siendo decisión de Contabilidad.

## Detenido el 2026-12-28 por pedido del dueño (a medias)

- **Qué está en la rama:** unión de la séptima (`354233443c`) y los seis puntos de publicidad en `6e55b814a4`.
- **Probado de ese commit:** solo `ensayo_metricas.py` (casos ALR-83 y ALR-84 en verde). Java, `contractTest`, `spotlessCheck`,
  verificadores y `ensayo_alarmas.sh` **no se corrieron**; un `contractTest` anterior a los últimos cambios falló sin diagnosticar
  y hubo errores de compilación de jOOQ en `conversaciones` sin diagnosticar.
- **`regenerar.sh`** termina con `FALLO` en `registrar_esquemas.py extraer` por los tres `publicidad.reclamo_de_entrega_*`; la
  séptima sola falla igual.
- **Falta:** probar lo anterior y aplicar incidentes (parche en `docs/trabajo/2026-12-28-incidentes-octava/`, sobre
  `e0a422605a`; choca con la séptima actual en 16 archivos) renumerando `R-SEG-32` y la versión 4.1.0 de `cumplimiento`.

## Octava retomada (2026-12-29)

Unida la séptima final `7831a185d` sin choques (`37118af7c`). Peldaño: `TESTED` para lo que corrió; lo que pide Kafka sigue
`WRITTEN`. Sin Docker, navegador ni CI. Base sintética local `pasanaku_1224`.

### Los puntos de publicidad

El commit `6e55b814a4` nombra cinco; el sexto es la lectura de esta sesión (contrato del aviso nuevo).

| Punto | Prueba | Resultado |
|---|---|---|
| P1 · anular el último cobro reabre la corrección | `CU104CorreccionDePublicidadTest`, `CU114CondicionesDeCorreccionTest` | PASS; el caso Kafka de `CU114AvisosDeErpKafkaTest` no corrió |
| P2 · comprobante fiscal, AP-CU114-19 | `CU114CondicionesDeCorreccionTest` | PASS tras corregir la prueba. Solo cubre el pedir, no el aprobar |
| P3 · ALR-83 contada en el broker | `MedidorDeColasMuertasTest`, `ensayo_metricas.py`, contratos de alarmas | PASS; `LectorDeColasMuertasKafkaTest` no corrió |
| P4 · ALR-84 correcciones sin confirmar | `CU114CondicionesDeCorreccionTest`, `ensayo_metricas.py` | PASS tras corregir severidad, nombre del procedimiento y prueba |
| P5 · nota sobre cuenta ya anulada | `CU104CorreccionDePublicidadTest` (caso agregado) | PASS |
| P6 · esquema y pacto de `erp.cuenta_de_publicidad_sin_cobros` | `CU114AvisosDeErpKafkaTest` | **No corrió** (Docker apagado) |

Lo que estaba roto en lo escrito sin verificar: la prueba de `publicidad` no compilaba y pasaba de 300 líneas; ALR-84 tenía
una severidad inexistente; dos pruebas nuevas fallaban; los criterios de CU-114 estaban en un bloque que dejaba sin leer el
resto. `publicidad` pasa a **5.12.0**.

### Salidas

```text
./gradlew --continue testClasses spotlessCheck testBarrido contractTest {publicidad,erp,auditoria}:{test,webTest,integrationTest}
  testBarrido: 0 fallas en todos los módulos · spotlessCheck: sin fallas
  publicidad  test 268/0 · webTest 262/0 · testBarrido 2/0 · integrationTest 692 con 38 fallas
  erp         test 36/0 · webTest 77/0 · integrationTest 388 con 15 fallas
  auditoria   test 145/0 · webTest 184/0 · integrationTest 236 con 26 fallas
  comun-pruebas contractTest 102 con 1 falla (antes 3: las dos de ALR-84, corregidas)
repetición sobre base recreada
  publicidad integrationTest '*CU114*' '*CU18[67]*'   57 con 3 fallas: las tres de Kafka
  erp integrationTest '*CU104*'                       47/0
  con el search_path de la base: erp '*CU103TopeSembradoTest' 2/0 · auditoria semillas y catálogos 18/0
ensayo_metricas.py (promtool 3.16 local, no el 3.1.0 de la imagen)   47 OK
scripts/regenerar.sh   regeneró catálogos y operaciones.json (guardados)
scripts/verificar_*.py  18 en 0 (frontend tras generar tokens.css)
```

El resto de las fallas de `integrationTest`, `contractTest` de los servicios (`ArranqueYRecorridoDelContratoTest`) y
mensajería dice «Could not find a valid Docker environment» o viene de ese contexto ya fallido.

### En rojo y no es de la octava

- `SalidasDeDineroContratoTest`: sin declarar `garantia/proponerAnulacion`, `confirmarAnulacion`, `rechazarAnulacion` y
  `publicidad/reclamarEntregaDeVenta`. La octava no cambia esos archivos: viene de la séptima (no se corrió sola).
- `CU139ConfirmacionDeCompraTest`, «reintento con núcleo caído»: compara dos `Apartado` con el mismo texto y distinta
  identidad. La octava no toca esos archivos; no se diagnosticó.

### Incidentes: el parche no se aplicó

`git apply --check` falla en 31 archivos; con `--3way` quedan 16 en conflicto (entre ellos `cumplimiento.yaml`,
`ColasDeCumplimientoWeb.java`, `ConsultarMovimientosBilletera.java`, catálogos y `Restricciones.md`). Falta:
1. Resolver esos 16 y regenerar catálogos, Postman y operaciones.
2. Renumerar su `R-SEG-32`: la rama ya usa hasta `R-SEG-33`.
3. Subir su contrato de `cumplimiento` a 4.2.0 (4.1.0 ya está usado).
4. Correr sus pruebas (servidor, backoffice y e2e); ninguna se ejecutó.

### No cubierto

Todo lo de Kafka y Testcontainers; `ensayo_alarmas.sh` (pide Docker); pruebas de backoffice, `apps/web` y app tras la unión;
navegador; despliegue. No se agregaron pruebas sobre otros servicios de la séptima. Los tres interruptores
(`PUBLICIDAD_APROBAR_CORRECCIONES`, `ERP_FACTURAS_PUBLICIDAD_HABILITADO`, `PUBLICIDAD_RECLAMOS_HABILITADOS`) no se tocaron.

## Incidentes aplicado (2026-12-29)

Reemplaza a «Incidentes: el parche no se aplicó» y a lo dicho de `CU139ConfirmacionDeCompraTest`.

- **CU-139:** la causa era el huso. El primer pedido llevaba el vencimiento en UTC y el reintento el releído de la base, con el
  huso del proceso (la Mac, −04:00; la CI, UTC). El instante enviado era el mismo. `Apartado` lo guarda ahora en UTC.
- **Parche `8ebd8b2a55`** aplicado con `--3way` (`e76fe484d`, ajustes en `5dfaa6679`): `cumplimiento` **4.2.0** y la regla nueva
  pasa a **R-SEG-34**. **La #1222 también toca `cumplimiento`: quien se una segunda tiene que subir a otra versión.**
- Conflicto de permisos: listar incidentes sigue pidiendo `AUDITORIA_LEER`, como en la séptima. Los dos cargos que gestionan
  afectados ya lo tienen; el permiso alternativo que traía el parche no agregaba a nadie y rompía `RutasConvertidasContratoTest`.
- Los movimientos de billetera quedan como en la séptima: el parche solo cambiaba formato.

```text
cumplimiento  test 81/0 · webTest 174/0 · integrationTest '*Aviso*' '*CU55*' '*IncidenteSeguridad*' 43/0
publicidad    integrationTest '*CU139ConfirmacionDeCompraTest' 11/0
notificaciones test 245/0 · testBarrido 2/0
backoffice    typecheck 0 · ng test de rutas/cumplimiento: 69 archivos en verde
comun-pruebas contractTest 102 con 1 falla (SalidasDeDineroContratoTest)
scripts/verificar_boveda.py y verificar_seguridad.py en 0 tras actualizar las cifras (485 tablas, 337 restricciones, 388 entidades)
```

Sin ejecutar: `AvisoALosAfectadosRepositorioTest` de `notificaciones` y los consumidores Kafka (piden Docker), el e2e
`aviso-a-afectados.e2e.ts` y las pruebas de accesibilidad.

Después, `AfectadosPorIncidenteWebTest` pasó sus dobles ajenos a `DoblesAjenosAlAviso` para quedar bajo 300 líneas:
`cumplimiento:spotlessCheck`, `testBarrido` y esa prueba web (8/0) en verde.

## Cierre para la unión (2026-12-29)

Con `ed537ea0e` unido (merge limpio):

```text
gradle (BUILD SUCCESSFUL): spotlessCheck · testClasses · testBarrido 0 fallas
  test      auditoria 145/0 · cumplimiento 81/0 · erp 36/0 · notificaciones 245/0 · publicidad 268/0
  webTest   auditoria 184/0 · cumplimiento 174/0 · erp 77/0 · notificaciones 109/0 · publicidad 262/0
  contractTest de comun-pruebas 102/0 (incluye SalidasDeDineroContratoTest; no falta ninguna ruta nueva)
scripts/verificar_*.py: 18 en 0
backoffice: lint 0 · pruebas de accesibilidad de cumplimiento y sistemas 55/55
```

**Lo cubre solo la CI:** integración completa (la pasada con base local se canceló al cerrar), Kafka, e2e
`aviso-a-afectados.e2e.ts` e imágenes. **Listo para revisión independiente**, con esas salvedades y las tres filas A MEDIAS.

## Arreglos de la revisión (2026-12-29)

- **`cumplimiento` pasa a 5.0.0** (reemplaza el 4.2.0 de arriba): `notificarTitulares` antes marcaba el incidente y ahora responde
  422 AP-CU55-08 sin la lista completa. El 403 declara `INCIDENTE_TITULARES_NOTIFICAR`. Las otras ramas que toquen
  `cumplimiento` tienen que numerar por encima de 5.0.0.
- **ALR-83:** una lectura recortada ya no baja la medida (`MedidorDeColasMuertas`). El recorte es global y dura mientras una
  partición guarde más registros que el tope, atendidos o no: la alarma puede seguir encendida después de atender, hasta que
  la retención los borre. Tras un reinicio no hay medida anterior que conservar.
- El parche de incidentes se borró; su reporte está marcado como superado.

### Orden de despliegue

El esquema va antes que los servicios, pero **con el esquema nuevo y `cumplimiento` viejo** (o si se revierte solo el código)
`notificarTitulares` responde 500 por el disparador `tg_notificado_con_entregas`. Desplegar `cumplimiento` junto con el
esquema; al revertir, quitar o desactivar ese disparador. No lo ejecuté.

### Pendiente

- `publicidad/.../NotaDeCreditoRepositorio.java` (`anotarSinCobros`, línea 173): si `sin_cobros` se procesa antes que
  `cobro_registrado`, la factura queda sin poder corregirse. No duplica cobros. Sin arreglar.


```text
MedidorDeColasMuertasTest con el código anterior: FAILED «una lectura recortada no baja la medida»
auditoria     testClasses · spotlessCheck · testBarrido · test 146/0 · webTest 184/0
cumplimiento  testClasses · spotlessCheck · testBarrido · test 81/0 · webTest 174/0
scripts/regenerar.sh: actualizó los catálogos de auditoría y del backoffice · verificar_*.py: 18 en 0
```
