# Catálogo de fallas del backoffice AportaYa (12/12/2026)

Fuente: `PabloArauzCaballero/PasanakuBackend`, rama `dev` @ `0ec764e9` (11/12/2026). `apps/backoffice` es el front y `servicios/*` la API; el gateway es Kong (`despliegue/kong/`).
Solo se leyó código, semillas y archivos de despliegue. No se inspeccionó la base ni las variables de Coolify del entorno desplegado.

Clases: **FRONT** = falla o falta en la pantalla · **BACK** = falta un endpoint o tiene un bug · **DATOS** = falta semilla o nadie escribe la tabla · **INFRA** = no está conectado o configurado en el despliegue · **DISEÑO** = es así a propósito.

## 1. Guías «Cómo funciona» dentro de las pantallas
| # | Hallazgo | Clase | Evidencia |
|---|---|---|---|
| 1.1 | La pestaña «Cómo funciona» existe en **una sola** pantalla: la ficha de verificación de identidad. Tiene 5 tarjetas de texto, citas «Fuente: identidad.yaml…» pensadas para desarrolladores y estilos propios. | FRONT | `rutas/cumplimiento/verificaciones/{ficha-de-expediente.ts:19,49,101, vista-como-funciona.ts, textos-como-funciona.ts}` |
| 1.2 | El popover ⓘ «Sobre esta pantalla» aparece en 73 pantallas. En unas 48 repite palabra por palabra el subtítulo de la cabecera. | FRONT | `nucleo/explicador-de-vista.ts`, `layout/nota-de-la-vista.ts`; las 73 llamadas a `.fijar(` |
| 1.3 | Código muerto: `ap-explicador-de-vista` y `nucleo/explicaciones/*` (unas 900 líneas) no se renderizan en ninguna parte. | FRONT | `nucleo/explicador-de-vista.component.ts` |
| 1.4 | No existe una «Guía de procedimientos». Solo hay un «Centro de tutoriales» con unos 11 recorridos interactivos. El contenido de «recorrido» y «reglas» ya se repite ahí. | FRONT | `rutas/ayuda/*`, `packages/tutoriales/src/centro/*`, `rutas/ayuda/catalogo/cumplimiento.ts:58` |

**Propuesta:** sacar la pestaña de la ficha y quitar el popover donde duplica la cabecera. Juntar lo que valga la pena en una sola guía interna dentro de `rutas/ayuda`, sin las líneas «Fuente:», y borrar el código muerto.

## 2. Sistemas
| # | Pantalla | Síntoma | Causa | Clase | Evidencia |
|---|---|---|---|---|---|
| 2.1 | Servicios y SLO | Todos «Operativo», pero el presupuesto de error está en −400…−535 % | Las dos cifras miden cosas distintas: el estado es la sonda de este momento y la disponibilidad cubre 30 días. Con un SLO de 99,5 % solo hay 0,5 % de margen, así que 97 % de disponibilidad da −500 %. La caída de ~3 % viene casi seguro de que Coolify recrea los 17 servicios en cada push a `test` y la JVM tarda en arrancar. Las cuentas están bien; la pantalla no avisa que el SLO está incumplido. | DISEÑO + FRONT + INFRA | `SondaDeSalud.java:215`, `DisponibilidadDelServicio.java:119-133`, `MuestreoDeDisponibilidad.java:341` |
| 2.2 | Servicios y SLO | Faltan servicios | La lista de servicios del backend tiene 14 entradas y faltan `kyc`, `inversiones` y `conversaciones`. | BACK (config) | `servicios/auditoria/src/main/resources/application.yml:36` |
| 2.3 | Servicios y SLO | Las filas no se pueden abrir | Fue pensada como solo lectura. No hay ningún catálogo de los servicios con icono, propósito o lenguaje. Los datos existen en `servicios/*/README.md`, en la ADR-014 y en el `info` de cada OpenAPI; todos están en Java 21 + Spring Boot 3. | FRONT + BACK | `pantalla-servicios.ts:21` |
| 2.4 | Despliegues | No carga | En producción la pantalla está conectada a «fuente no disponible». No hay tabla, endpoint ni contrato. Los datos existen fuera del sistema: el historial de Coolify y `autodespliegue.log`. Además, los «interruptores» de la pantalla son una maqueta que vive solo en el navegador. | BACK + INFRA | `dominio/proveedor-fuentes.compartido.ts:28`, `adaptador-fuente-no-disponible.ts` |
| 2.5 | Respaldos | No muestra nada | Igual que Despliegues. Los `pg_dump` se guardan como archivos y nadie los registra. | BACK + INFRA | `proveedor-fuentes.compartido.ts:29`, `despliegue/TEST.md:714` |
| 2.6 | Outbox | Sin fuente | Lee de Prometheus, que no está en el stack de Coolify: `PROMETHEUS_URL` está vacío y OTLP apagado. | INFRA | `ConsultaPrometheus.java:52`, `docker-compose.coolify.yml:186` |
| 2.7 | Incidentes | Siempre vacía y no se puede crear nada | Nada escribe en `auditoria.incidente_operativo`: no hay POST, ni semilla, ni código que inserte. | BACK + DATOS | `auditoria.yaml:519` |
| 2.8 | Webhooks | Vacía | La mitad de pagos solo se llena cuando entran avisos QR. Para la mitad de mensajería no existe nada que escriba. | DATOS + BACK | `pantalla-webhooks.ts`, `evento_entrega_mensaje` |
| 2.9 | Proveedores | No se puede dar de alta | El backend ya tiene `POST /pagos/proveedores`, pero la pantalla no tiene botón. La columna de costo sale «—» porque nadie escribe `tarifas.costo_proveedor_operacion`. | FRONT + DATOS | `PagosController.java:119` |
| 2.10 | Catálogos operativos | Solo se puede activar o desactivar, y el cambio se pierde | Lee un JSON estático y guarda los cambios en memoria, así que cada despliegue los borra. No hay alta ni edición. El motivo va al JSON sin escapar (una comilla rompe el insert). La acción aparece sin chequear permisos. | BACK + FRONT | `CatalogosOperativosRepositorio.java:40,110-115,186-228` |
| 2.11 | Operaciones y Mapa de flujos | Filtro por servicio inútil; flujos mal asignados | Bug del generador: `servicio:"src"` queda en las 526 operaciones, 487 de ellas caen en un solo flujo y 3 flujos quedan vacíos. | Generador (script) | `scripts/generar_catalogo_operaciones.py:320` (le falta un `.parent`) |
| 2.12 | Mapa de flujos | Lista plana, ilegible | No hay vista de grafo ni librería para dibujarla. Los grafos de verdad (pasos, éxito, condiciones, errores) existen en YAML, pero solo para 3 de los 15 flujos. | FRONT + DATOS | `flujos/pantalla-flujos.ts:29-64`, `docs/catalogo-de-flujos/*.yaml` |
| 2.13 | Varias (flujos, operaciones, roles) | Tarjetas sin fondo ni borde | Usan variables CSS que no existen: `--fondo-tarjeta`, `--borde-tarjeta`, `--text-apagado` y `--f-mono`. | FRONT | 8 archivos en `rutas/sistemas/{flujos,operaciones,roles-internos}` |
| — | Base de datos, Bitácora, Permisos | Funcionan; son de solo lectura a propósito | | DISEÑO | |

## 3. Usuarios, segundo factor y cuentas de servicio
| # | Hallazgo | Causa | Clase | Evidencia |
|---|---|---|---|---|
| 3.1 | «Ese código no sirve» al crear un usuario interno (y en cualquier acción que pida segundo factor) | El front abre el desafío y lo verifica en el mismo clic, con un código que se escribió **antes** de que el desafío existiera, y no lee `tipoDeFactor`. El super admin de TEST se sembró **sin TOTP**, con el factor por correo (D39). Entonces el backend manda un código nuevo por correo en ese mismo clic e invalida los anteriores. Nunca puede coincidir. | FRONT + BACK | `sistemas/dominio/paso-de-seguridad-v2.ts:142-148`, `CU04StepUp.java:166-235`, `CodigosDeDesafioEnBase.java:77-86`, `despliegue/TEST.md:133-149` |
| 3.2 | Mismo síntoma con un admin de las semillas dev | El secreto TOTP es un texto de relleno (`enc:v1:demo-totp-admin-dev`) que no se puede descifrar. | DATOS | `sql/61_dev/15-usuarios-dev.sql:36-44`, `VerificadorTotp.java:109-129` |
| 3.3 | No aparece el QR de Google Authenticator | El backend sí genera el secreto y el `otpauth://`, y existe el componente QR. Pero **ninguna pantalla del backoffice** llama a `/sesion/factores/totp`; el QR solo sale en el flujo de invitación. | FRONT | `EnrolarTotp.java:118-123`, `SesionController.java:122-146`, `packages/ui/src/codigo-qr` |
| 3.4 | El invitado nunca llega a la pantalla del QR | El enlace de invitación se arma con `url-backoffice`, que por defecto es `http://localhost:4200` y no está configurado en Coolify. | INFRA | `EmisorDeInvitaciones.java:35,93`, `docker-compose.coolify.yml:551-582` |
| 3.5 | Los correos pueden no salir | Se envían por la API de Gmail solo si `NOTIFICATION_EMAIL_PROVIDER=gmail_api` y las variables `GMAIL_*` están puestas. El modo `local` solo escribe en el log. | INFRA | `GmailApiCorreoDeVerificacion.java` |
| 3.6 | No se puede volver a enrolar el TOTP | Si ya hay uno confirmado responde «pedilo a soporte»; no hay forma de rotarlo. | BACK | `AP-CU04-09` |
| 3.7 | Triple factor para el super admin (clave + código por correo + autenticador) | **No existe.** El login acepta clave y un solo factor, y el correo solo sirve en TEST y en lugar del TOTP. Hace falta un cambio de contrato con una secuencia de desafíos, permitir el correo fuera de TEST, ajustar el trigger `fn_seg_sesion_operador_exige_mfa` y un *bootstrap* real para producción. Hoy el primer admin se crea con scripts de shell. | BACK + FRONT | `CU04Autenticar.java:170-233`, `sql/40_reglas/restricciones.sql:2643-2682`, `despliegue/ensayos/*.sh` |
| 3.8 | Cuentas de servicio no funcionan | (a) Registrar, rotar y revocar fallan por 3.1. (b) La lista sale vacía: el script crea los usuarios `SERVICIO_*` pero nunca inserta en `cuenta_servicio`. (c) Para registrar hay que pegar el UUID del usuario a mano, sin selector. | FRONT + DATOS | `pantalla-cuentas-de-servicio.ts:72,115`, `aprovisionar_cuentas_servicio_test.sh` |
| 3.9 | Recuperaciones de acceso: aprobar falla siempre | El front no manda `evidenciaMfa` y el backend la exige. | FRONT | `decision-de-recuperacion.ts:63` frente a `RecuperacionesDeAcceso.java:148` |
| 3.10 | Contenido inapropiado en el entorno de prueba | Durante la prueba se cargaron textos ofensivos (Cargo «MARICON», motivo «Porque si carajo»). No se llegaron a guardar, pero conviene usar datos de prueba neutros: lo que se escribe queda en la auditoría. | Operación | captura 4 |

## 4. Configuración
| # | Pantalla | Causa | Clase | Evidencia |
|---|---|---|---|---|
| 4.1 | Tarifario | No se edita **a propósito**: las versiones son inmutables y van con preaviso. La única acción, «Poner en vigencia», aparece solo en filas `EN_PREAVISO`, y la semilla trae una sola fila `VIGENTE`, así que nunca hay botón. El backend ya tiene `POST /tarifas/tarifarios` para publicar una versión nueva, pero no hay formulario. | DISEÑO + DATOS + FRONT | `pantalla-de-tarifario.ts:51-56,118`, `TarifasController.java:118`, `sql/60_semillas/04-tarifario.sql` |
| 4.2 | Parámetros financieros | No hay edición directa: hay «Proponer una versión», y otra persona en otra sesión tiene que aprobarla (cuatro ojos, exigido en tres capas). «Aprobar» se le muestra también a quien propuso, y el servidor lo rechaza. La semilla no trae valores, así que «Rige hoy» sale vacío. | DISEÑO + FRONT (UX) + DATOS | `ParametrosWeb.java`, `restricciones.sql:1509`, `25-parametros-financieros.sql` |
| 4.3 | Mensajería: «no disponible» en todo | «no disponible» es la constante que se muestra para cualquier campo nulo; no es una sonda de salud. Los envíos nunca salen porque: el despachador está apagado (`aportaya.envios.despacho.habilitado=false` y nadie lo activa); el único adaptador es simulado; en la semilla solo está activo `BANDEJA_INTERNA` (WhatsApp, SMS, correo y push están inactivos con URL `*.example.bo`); y los productores de recordatorios están apagados. Tampoco hay API para administrar plantillas. | INFRA + BACK + FRONT | `configuracion/dominio/listado.ts` (`NO_DISPONIBLE`), `DespachoDeLaCola.java:34`, `14-proveedores-externos.sql:14-20` |
| 4.4 | Reportes | Muy probablemente falla al ejecutar: las consultas sembradas leen tablas de otros esquemas sin calificar y sin permisos para `svc_auditoria`. Ese error se muestra como «la consulta tardó más de lo permitido». No se verificó en ejecución. | BACK | `19-reportes-y-retencion.sql`, `CU58EjecutarReporte.java:139-150`, `02_esquemas.sql:550` |
| 4.5 | Catálogo de datos: líneas sueltas («clicks mide la conversión…») | El generador quita las comillas invertidas y deja como párrafo aparte la frase que empezaba con el nombre de una columna. Hay 8 casos. | Generador | `scripts/catalogo_de_datos.py:491`, `docs/entidades/03_aportes_pagos_qr.md:257` |
| 4.6 | Catálogo de datos | Editar depende del permiso `CATALOGO_DATOS_EDITAR`; funciona bien. | DISEÑO | `ficha-de-tabla.ts:85` |

## 5. Estructura visual
| # | Hallazgo | Evidencia |
|---|---|---|
| 5.1 | `ap-tarjeta` se usa en 1 archivo, y unas 33 pantallas arman su propia tarjeta (`.tarjeta`, `.card`, `.panel`, `.caja`). | ver el informe |
| 5.2 | 177 componentes de ruta llevan CSS inline, y 21 usan `<button>` crudo en lugar de `ap-boton`. | |
| 5.3 | Varias pantallas no usan `ap-cabecera-de-pagina`, entre ellas Parámetros financieros y Usuarios internos. | |
| 5.4 | En modo oscuro todos los botones primarios salen blancos porque el token `accent` vale `n50`, como el «Editar ficha» de la captura. | `packages/tokens/tokens.json` → `roles.backofficeOscuro.accent` |
| 5.5 | Las tarjetas de una misma fila tienen alturas distintas porque el grid usa `align-items: start` en lugar de `stretch`. | `rutas/tablero/catalogo/vista-general.ts` |
| 5.6 | Mapa de flujos usa medidas sueltas (`0.25rem`, `0.75rem`) en lugar de tokens. | `pantalla-flujos.ts` |

## Orden sugerido (lo que más destraba primero)
1. **Segundo factor en dos pasos** en el front (3.1): abrir el desafío, leer `tipoDeFactor` y recién entonces pedir el código. Destraba usuarios internos, cuentas de servicio, roles, accesos y, junto con 3.9, recuperaciones.
2. **Enrolamiento TOTP con QR** desde el perfil del operador (3.3) y `URL_BACKOFFICE` en Coolify (3.4).
3. **Config de despliegue:** despachador de mensajería, proveedores, Gmail y Prometheus (4.3, 3.5, 2.6).
4. **Bugs de generadores** (2.11, 4.5) y variables CSS inexistentes (2.13).
5. **Backend nuevo:** despliegues y respaldos registrados (2.4, 2.5), incidentes (2.7), catálogos persistentes (2.10), reportes (4.4).
6. **Funciones nuevas de front:** ficha de servicio (2.3), grafo de flujos (2.12), formularios de tarifario y proveedores (4.1, 2.9), guía de procedimientos (1.x).
7. **Decisión de producto:** triple factor del super admin (3.7) y si se puede editar el tarifario (4.1).

## Decisiones tomadas (12/12/2026)
| Tema | Decisión |
|---|---|
| Segundo factor en acciones (3.1) | Dos pasos: abrir el desafío, leer `tipoDeFactor`, avisar si el código va por correo (con reenviar) y recién ahí pedirlo |
| Autenticador con QR (3.3) | Obligatorio en el primer ingreso si el operador no tiene TOTP; también desde «Mi perfil» para rotarlo |
| Triple factor (3.7) | Solo para SUPER_ADMIN: clave + código por correo + TOTP |
| Cuentas de servicio (3.8) | Selector de usuarios SERVICIO_* + el script de aprovisionamiento registra las cuentas |
| Ficha de servicio (2.3) | Catálogo generado desde los README y OpenAPI + `GET /indicadores/operacion/servicios/{id}` |
| SLO (2.1, 2.2) | Estado combinado «Operativo · SLO incumplido» + excluir las ventanas de despliegue + sumar kyc, inversiones y conversaciones |
| Despliegues (2.4) | Webhook de Coolify → `auditoria.despliegue_registrado` → línea de tiempo tipo Grafana |
| Respaldos (2.5) | Tabla `auditoria.respaldo_registrado`, escrita por el paso de respaldo y por el ensayo de restauración |
| Mapa de flujos (2.12) | Librería de grafos (@foblex/flow o dagre) con nodos Angular propios |
| Datos de flujos (2.11) | Corregir el generador + escribir los 12 YAML que faltan |
| Incidentes (2.7) | Formulario para declarar + etapas Detectado → Mitigado → Post mortem → Resuelto |
| Outbox (2.6) | Desplegar Prometheus + OTel en Coolify |
| Tarifario (4.1) | Formulario «Nueva versión» (se duplica la vigente, se adjunta el acta y queda en preaviso) |
| Parámetros (4.2) | Se mantienen los cuatro ojos; ocultar «Aprobar» a quien propuso y mejorar los textos |
| Mensajería (4.3) | Primero correo con la API de Gmail y el despachador activo; después WhatsApp; «no disponible» pasa a «—» o «pendiente» |
| Plantillas | API y pantalla para administrarlas, con aprobación de otra persona |
| Guías (1.x) | Una sola «Guía de procedimientos» en Ayuda; quitar la pestaña, los ⓘ duplicados y el código muerto |
| Visual (5.x) | Primero arreglar las variables inexistentes y las alturas; después migrar módulo por módulo a las primitivas compartidas |
| Botón primario en modo oscuro (5.4) | Verde de marca con texto oscuro, contraste AA |
| Orden | Seguridad → configuración del despliegue → bugs de generadores y CSS → backend nuevo → front nuevo → triple factor y guías |
