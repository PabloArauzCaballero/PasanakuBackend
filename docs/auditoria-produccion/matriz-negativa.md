# Matriz negativa de autorización por endpoint

Generada por `scripts/verificar_matriz_negativa.py --escribir`. Estática: dice dónde hay un método de prueba
que pide el endpoint y afirma 401/403/404; no ejecuta nada. El borde sin token y con rol insuficiente lo
cubre `SeguridadWebTest` para todas las rutas; esta matriz cuenta el recurso ajeno (BOLA).

**564 con prueba negativa · 1 huecos** sobre 565 endpoints con identificador de recurso.

| Servicio | Con prueba negativa | Huecos |
|---|---|---|
| aportes | 30 | 0 |
| auditoria | 31 | 0 |
| conversaciones | 49 | 0 |
| cumplimiento | 34 | 0 |
| entregas | 17 | 0 |
| erp | 31 | 0 |
| garantia | 27 | 0 |
| grupos | 34 | 0 |
| identidad | 55 | 0 |
| inversiones | 9 | 0 |
| kyc | 12 | 0 |
| notificaciones | 23 | 0 |
| nucleo-financiero | 59 | 1 |
| organizador | 18 | 0 |
| publicidad | 104 | 0 |
| tarifas | 19 | 0 |
| transparencia | 12 | 0 |

## Huecos

| Servicio | Verbo | Ruta | operationId |
|---|---|---|---|
| nucleo-financiero | POST | `/contabilidad/reversos/{solicitudId}/permiso-de-devolucion` | pedirPermisoDeDevolucion |

## Cubiertos por prueba de caso de uso encadenada

Operación → método del caso de uso que llama su controlador → prueba contra la base real que lo llama con un
actor ajeno y espera `NoEncontrado`/denegado. Es un vínculo por nombre de método: se revisa a mano al agregarlo.

| Servicio | Operación | Prueba (método compartido) |
|---|---|---|
| aportes | pagarCuotaConSaldo | PagoConSaldoWebTest.java#obligacionAjena (declarado) |
| aportes | recibirWebhookPasarela | PagosEnrutamientoYWebhookWebTest.java#webhookFirmaInvalida (declarado) |
| auditoria | descargarExportacion | AutorizacionNegativaTest.java#rechazaDescargaDeOtroAuditor (declarado) |
| conversaciones | enviarMensaje | CU152EnviarMensajeTest.java#ajena (cu152.enviarComo) |
| conversaciones | reaccionarAMensaje | CU154ReaccionarTest.java#unicidadEnLaBase (cu154.reaccionar) |
| conversaciones | quitarReaccion | CU154ReaccionarTest.java#nadieQuitaLaAjena (cu154.quitar) |
| conversaciones | borrarMensaje | CU157BorrarMensajeTest.java#ajenosNoBorran (cu157.borrar) |
| conversaciones | marcarLectura | TiempoRealWebTest.java#lecturaDeAjena (declarado) |
| conversaciones | listarEventosDeConversacion | TiempoRealWebTest.java#eventosDeAjena (declarado) |
| conversaciones | moverConversacionACarpeta | CU155CarpetasAjenasTest.java#carpetasDeUnSocioAjeno (cu155.mover) |
| conversaciones | bloquearConversacion | CU156BloqueoYPreferenciasTest.java#ajena (cu156.bloquear) |
| conversaciones | desbloquearConversacion | CU155CarpetasAjenasTest.java#reaccionYBloqueoDeConversacionAjena (cu156.desbloquear) |
| conversaciones | cambiarPreferenciasDeConversacion | CU156BloqueoYPreferenciasTest.java#ajena (cu156.preferencias) |
| conversaciones | listarBandejaDelSocio | CU155MiembrosPorEventoTest.java#otroNegocioYBaja (cu155.bandeja) |
| conversaciones | listarCarpetasDelSocio | AccesoDelLadoSocioRepositorioTest.java#bandejaYCarpetasPorObjeto (cu155.carpetas) |
| conversaciones | crearCarpeta | CU155CarpetasAjenasTest.java#carpetasDeUnSocioAjeno (cu155.crear) |
| conversaciones | editarCarpeta | CU155CarpetasAjenasTest.java#carpetasDeUnSocioAjeno (cu155.editar) |
| conversaciones | borrarCarpeta | CU155CarpetasAjenasTest.java#carpetasDeUnSocioAjeno (cu155.borrar) |
| conversaciones | calificarMiTicket | CU160CalificarAtencionTest.java#ajenoYBase (calificar.calificar) |
| entregas | recibirAvisoDelProveedorDeDesembolso | AvisoDelProveedorWebTest.java#firmaInvalida (declarado) |
| grupos | canjearInvitacion | CU69CanjeTest.java#canjeAjenoNoSeApropiaLaInvitacion (declarado) |
| grupos | proponerAdmision | CU68AceptarIngresoTest.java#ajenoNoDecide (declarado) |
| grupos | votarAcuerdo | AcuerdosControllerWebTest.java#quienNoParticipaNoVota (declarado) |
| grupos | invitarAlGrupo | CU69InvitarAjenoTest.java#emisorAjenoNoInvita (declarado) |
| grupos | listarSolicitudesDeIngreso | CU68AceptarIngresoTest.java#cola (declarado) |
| inversiones | listarComprobantesDeInversion | CU123Test.java#posicionAjena (declarado) |
| nucleo-financiero | consultarCuentaBancariaDeSocio | CU149CuentaDelNegocioTest.java#cuentaDeSocioAjeno (declarado) |
| organizador | aprobarTarea | AdministracionDelGrupoWebTest.java#aprobarAjena (declarado) |
| organizador | anotarEjecucion | AdministracionDelGrupoWebTest.java#anotarAjena (declarado) |
| publicidad | listarResenasDePublicacion | CU141RechazosTest.java#listarInvisible (declarado) |
| publicidad | listarResenasDeSocio | CU141RechazosTest.java#listarInvisible (declarado) |
| publicidad | sugerirAlSocio | CU142RechazosTest.java#socioNoActivo (declarado) |
| publicidad | listarSugerenciasDelSocio | CU142RechazosTest.java#noRepresentante (cu142.delSocio) |
| publicidad | marcarSugerenciasLeidas | CU142RechazosTest.java#noRepresentante (cu142.marcarLeidas) |
| publicidad | calificarCompra | CU141RechazosTest.java#compraAjena (declarado) |
| publicidad | responderResena | CU141RechazosTest.java#responderSinRepresentar (declarado) |
| publicidad | denunciarResena | CU141RechazosTest.java#denunciarInvisible (declarado) |
| publicidad | consultarParticipacionEnExpediente | CU143CoincidenciasTest.java#quienIntervino (coincidencias.intervino) |
| publicidad | subirDocumentoDeSocio | CU143DocumentosDelExpedienteTest.java#expedienteAjeno (declarado) |
| publicidad | descargarDocumentoDeSocio | DocumentoDeSocioWebTest.java#descargar (declarado) |
| publicidad | cargarImportacionDeCatalogo | ImportacionDeCatalogoWebTest.java#cargarRechazos (declarado) |
| publicidad | verImportacionDeCatalogo | CU144ImportacionAjenaTest.java#importacionesDeOtroSocio (cu144.ver) |
| publicidad | confirmarImportacionDeCatalogo | CU144ImportacionAjenaTest.java#importacionesDeOtroSocio (cu144.confirmar) |
| publicidad | descartarImportacionDeCatalogo | CU144ImportacionAjenaTest.java#importacionesDeOtroSocio (cu144.descartar) |
| publicidad | listarProductosDelSocio | CU147ProductosAjenosTest.java#productosDeOtroSocio (cu147.listar) |
| publicidad | crearProductoDelSocio | CU147ProductosAjenosTest.java#productosDeOtroSocio (cu147.crear) |
| publicidad | subirImagenDeProducto | CU147ProductosAjenosTest.java#productosDeOtroSocio (cu147.imagen) |
| publicidad | cambiarEstadoDeProducto | CU147ProductosAjenosTest.java#productosDeOtroSocio (cu147.cambiarEstado) |
| publicidad | listarResenasDelPortal | CU141RechazosTest.java#listarInvisible (declarado) |

## Excepciones declaradas

La ruta lleva identificador pero no identifica un recurso de una persona ni de un grupo: no hay objeto ajeno.

| Servicio | Operación | Motivo |
|---|---|---|
| aportes | cobroDeCuotaRetirado | retirada (410 incondicional, D28, AP-CU21-11): el controlador lanza sin leer la obligacion |
| aportes | proponerResolucionDePago | pago por QR sin aplicar, tarea de Tesoreria; ningun participante la invoca: lo acota TESORERIA_OPERAR |
| aportes | rechazarResolucionDePago | pago por QR sin aplicar, tarea de Tesoreria; ningun participante la invoca: lo acota TESORERIA_OPERAR |
| auditoria | consultarCatalogoOperativo | catalogo operativo por codigo: sin datos de personas; lo acota el permiso |
| auditoria | listarElementosCatalogo | elementos de un catalogo operativo: sin datos de personas; lo acota el permiso |
| auditoria | crearElementoCatalogo | catalogo operativo comun; CATALOGO_EDITAR, sin titular personal |
| auditoria | actualizarEstadoElementoCatalogo | catalogo operativo: lo acota CATALOGO_EDITAR (o AUDITORIA_GESTIONAR/SISTEMAS_ADMIN); sin datos de personas |
| auditoria | editarElementoCatalogo | elemento de catalogo comun; CATALOGO_EDITAR, sin titular personal |
| auditoria | darDeBajaElementoCatalogo | elemento de catalogo comun; CATALOGO_EDITAR, sin titular personal |
| auditoria | ejecutarReporte | definicion de reporte de la empresa; lo acota AUDITORIA_LEER |
| auditoria | obtenerFichaDeServicio | ficha tecnica comun del servicio; TABLERO_SISTEMAS_VER o AUDITORIA_LEER |
| auditoria | obtenerTablaDelCatalogo | ficha del catalogo de datos (metadatos del esquema): sin datos de personas |
| auditoria | guardarFichaDeGobierno | ficha del catalogo de datos (metadatos del esquema): lo acota CATALOGO_DATOS_EDITAR; sin datos de personas |
| auditoria | revisarColumna | revision de una columna del catalogo de datos: lo acota CATALOGO_DATOS_EDITAR; sin datos de personas |
| cumplimiento | reportarIncidente | incidente de seguridad de la empresa: lo acota RESPONSABLE_SEGURIDAD; el incidente no es de una persona |
| cumplimiento | notificarTitulares | incidente de seguridad de la empresa: lo acota RESPONSABLE_SEGURIDAD (el incidente no es de una persona) |
| cumplimiento | prepararRespuestaDeRequerimiento | requerimiento de la autoridad a la empresa: lo acota OFICIAL_CUMPLIMIENTO |
| cumplimiento | consultarCribado | cribado de una contraparte comercial (sin nombres ni NIT); lo acota SERVICIO_PUBLICIDAD u OFICIAL_CUMPLIMIENTO |
| cumplimiento | resolverCribado | cola de cribados del oficial: lo acota OFICIAL_CUMPLIMIENTO; el oficial resuelve toda la cola por diseno (91.4) |
| cumplimiento | liberarSalidasDePersona | cola de cribados: lo acota OFICIAL_CUMPLIMIENTO y exige otra persona que quien descarto (R-UIF-29) |
| erp | aprobarPresupuesto | ERP de la empresa: lo acota CONTABILIDAD_ERP_PRESUPUESTO; el presupuesto no es de una persona |
| erp | aprobarOrdenDeCompra | ERP de la empresa: lo acota CONTABILIDAD_ERP_COMPRAS; la orden no es de una persona |
| erp | registrarCobro | ERP de la empresa: lo acota CONTABILIDAD_ERP_COBRAR; la cuenta por cobrar es de un tercero contable, no de un usuario |
| erp | depreciarActivo | ERP de la empresa: lo acota CONTABILIDAD_ERP_ACTIVOS_FIJOS; el activo es de la empresa |
| erp | validarPlantillaDeAsiento | ERP de la empresa: lo acota CONTABILIDAD_ERP_REPORTES; la plantilla no tiene titular |
| garantia | devolverFondo | retirada (410 incondicional, AP-CU29-06): el controlador lanza antes de leer nada; la dispara el sistema |
| grupos | resolverAdmision | decision de BACKOFFICE (ADMIN_PLATAFORMA) sobre la bandeja de todos los grupos; la regla propia (no decide la suya) la prueba CU68AceptarIngresoTest#backofficeNoDecideLaSuya |
| grupos | sustituirAdministrador | decision de BACKOFFICE (ADMIN_PLATAFORMA) sobre cualquier grupo: es la salida cuando el administrador no responde |
| grupos | consultarPaqueteDelSorteo | @Publico CU-61: el paquete del sorteo es publico por diseno |
| identidad | actualizarUsuarioInterno | usuario INTERNO de la empresa; sin titular externo: lo acota USUARIOS_INTERNOS_GESTIONAR |
| identidad | desbloquearUsuarioInterno | usuario INTERNO de la empresa; sin titular externo: lo acota USUARIOS_INTERNOS_GESTIONAR |
| identidad | editarRol | rol del catalogo interno de la empresa; lo acota ROLES_INTERNOS_GESTIONAR |
| identidad | retirarRol | rol del catalogo interno de la empresa; lo acota ROLES_INTERNOS_GESTIONAR |
| identidad | revocarAccesoDeSocio | llamada de SERVICIO (SERVICIO_PUBLICIDAD): ningun participante la invoca |
| inversiones | verProductoDeInversion | catalogo de productos: el mismo para toda persona con BILLETERA_VER (CU-120) |
| tarifas | proponerVersionDeParametro | parametro del tarifario de la empresa: lo acota TARIFARIO_ADMINISTRAR; sin titular |
| tarifas | consultarTarifarioVigente | tarifa vigente por codigo: dato comun de la empresa, sin titular (BILLETERA_VER) |
| transparencia | verificarSorteo | @Publico CU-61: verificar el sorteo desde afuera es el sentido de la ruta |
| transparencia | verificarCadena | @Publico CU-73: la cadena de transparencia se comprueba desde afuera |
| transparencia | listarBloques | @Publico CU-72: los eslabones se publican para rehacer el encadenado |
| transparencia | verificarCertificado | @Publico CU-75: un certificado se verifica desde afuera |
