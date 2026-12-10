# Matriz negativa de autorización por endpoint

Generada por `scripts/verificar_matriz_negativa.py --escribir`. Estática: dice dónde hay un método de prueba
que pide el endpoint y afirma 401/403/404; no ejecuta nada. El borde sin token y con rol insuficiente lo
cubre `SeguridadWebTest` para todas las rutas; esta matriz cuenta el recurso ajeno (BOLA).

**234 con prueba negativa · 54 huecos** sobre 288 endpoints con identificador de recurso.

| Servicio | Con prueba negativa | Huecos |
|---|---|---|
| aportes | 19 | 0 |
| auditoria | 7 | 2 |
| conversaciones | 13 | 8 |
| cumplimiento | 12 | 1 |
| entregas | 12 | 0 |
| erp | 11 | 0 |
| garantia | 15 | 0 |
| grupos | 18 | 7 |
| identidad | 24 | 13 |
| inversiones | 9 | 0 |
| kyc | 10 | 0 |
| notificaciones | 2 | 0 |
| nucleo-financiero | 27 | 0 |
| organizador | 5 | 2 |
| publicidad | 29 | 21 |
| tarifas | 9 | 0 |
| transparencia | 12 | 0 |

## Huecos

| Servicio | Verbo | Ruta | operationId |
|---|---|---|---|
| auditoria | POST | `/reportes/{definicionId}/ejecuciones` | ejecutarReporte |
| auditoria | POST | `/reportes/exportaciones/{exportacionId}/descargas` | descargarExportacion |
| conversaciones | DELETE | `/conversaciones/{conversacionId}/mensajes/{mensajeId}/reaccion` | quitarReaccion |
| conversaciones | POST | `/conversaciones/{conversacionId}/lectura` | marcarLectura |
| conversaciones | GET | `/conversaciones/{conversacionId}/eventos` | listarEventosDeConversacion |
| conversaciones | PUT | `/conversaciones/{conversacionId}/carpeta` | moverConversacionACarpeta |
| conversaciones | DELETE | `/conversaciones/{conversacionId}/bloqueo` | desbloquearConversacion |
| conversaciones | POST | `/conversaciones/socios/{socioId}/carpetas` | crearCarpeta |
| conversaciones | PATCH | `/conversaciones/socios/{socioId}/carpetas/{carpetaId}` | editarCarpeta |
| conversaciones | DELETE | `/conversaciones/socios/{socioId}/carpetas/{carpetaId}` | borrarCarpeta |
| cumplimiento | GET | `/cribados/{cribadoId}` | consultarCribado |
| grupos | POST | `/grupos/{grupoId}/invitaciones/{invitacionId}/canje` | canjearInvitacion |
| grupos | POST | `/grupos/solicitudes/{solicitudId}/propuestas` | proponerAdmision |
| grupos | POST | `/grupos/solicitudes/{solicitudId}/resoluciones` | resolverAdmision |
| grupos | POST | `/grupos/{grupoId}/administrador/sustitucion` | sustituirAdministrador |
| grupos | POST | `/acuerdos/{acuerdoId}/votos` | votarAcuerdo |
| grupos | POST | `/grupos/{grupoId}/invitaciones` | invitarAlGrupo |
| grupos | GET | `/grupos/{grupoId}/solicitudes` | listarSolicitudesDeIngreso |
| identidad | PATCH | `/usuarios-internos/{id}` | actualizarUsuarioInterno |
| identidad | POST | `/usuarios-internos/{id}/desbloquear` | desbloquearUsuarioInterno |
| identidad | PATCH | `/roles/{rolId}` | editarRol |
| identidad | POST | `/roles/{rolId}/retiro` | retirarRol |
| identidad | POST | `/identidad/participantes/{usuarioId}/revelaciones` | revelarDatoDeParticipante |
| identidad | GET | `/identidad/medidas-cuenta/{expedienteId}` | consultarExpedienteDeMedida |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/notificacion` | registrarNotificacionDeMedida |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/descargo` | presentarDescargoDeMedida |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/decision` | decidirMedidaDeCuenta |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/apelacion` | apelarMedidaDeCuenta |
| identidad | POST | `/identidad/medidas-cuenta/{expedienteId}/apelacion/resolucion` | resolverApelacionDeMedida |
| identidad | GET | `/identidad/participantes/{usuarioId}/medida-vigente` | consultarMedidaVigente |
| identidad | POST | `/usuarios-de-socio/{usuarioId}/revocacion` | revocarAccesoDeSocio |
| organizador | POST | `/automatizacion/tareas/{tareaId}/aprobacion` | aprobarTarea |
| organizador | POST | `/automatizacion/tareas/{tareaId}/ejecuciones` | anotarEjecucion |
| publicidad | GET | `/publicidad/catalogo/{publicacionId}/resenas` | listarResenasDePublicacion |
| publicidad | GET | `/publicidad/socios/{socioId}/resenas` | listarResenasDeSocio |
| publicidad | POST | `/publicidad/socios/{socioId}/sugerencias` | sugerirAlSocio |
| publicidad | POST | `/publicidad/compras/{compraId}/resena` | calificarCompra |
| publicidad | POST | `/publicidad/resenas/{resenaId}/respuesta` | responderResena |
| publicidad | POST | `/publicidad/resenas/{resenaId}/denuncia` | denunciarResena |
| publicidad | POST | `/publicidad/campanas/{campanaId}/rechazo` | rechazarCampana |
| publicidad | POST | `/publicidad/espacios/{espacioId}/entrega` | entregarAnuncio |
| publicidad | POST | `/publicidad/impresiones/{impresionId}/clic` | registrarClic |
| publicidad | GET | `/publicidad/cuentas/{cuentaId}/consumo` | consumoDelPeriodo |
| publicidad | POST | `/socios/expedientes/{socioId}/documentos` | subirDocumentoDeSocio |
| publicidad | GET | `/socios/expedientes/{socioId}/documentos/{documentoId}/contenido` | descargarDocumentoDeSocio |
| publicidad | POST | `/socios/{socioId}/importaciones` | cargarImportacionDeCatalogo |
| publicidad | GET | `/socios/{socioId}/importaciones/{importacionId}` | verImportacionDeCatalogo |
| publicidad | POST | `/socios/{socioId}/importaciones/{importacionId}/confirmacion` | confirmarImportacionDeCatalogo |
| publicidad | POST | `/socios/{socioId}/importaciones/{importacionId}/descarte` | descartarImportacionDeCatalogo |
| publicidad | GET | `/socios/{socioId}/productos` | listarProductosDelSocio |
| publicidad | POST | `/socios/{socioId}/productos` | crearProductoDelSocio |
| publicidad | POST | `/socios/{socioId}/productos/{publicacionId}/imagen` | subirImagenDeProducto |
| publicidad | POST | `/socios/{socioId}/productos/{publicacionId}/estado` | cambiarEstadoDeProducto |
| publicidad | GET | `/socios/{socioId}/resenas` | listarResenasDelPortal |

## Cubiertos por prueba de caso de uso encadenada

Operación → método del caso de uso que llama su controlador → prueba contra la base real que lo llama con un
actor ajeno y espera `NoEncontrado`/denegado. Es un vínculo por nombre de método: se revisa a mano al agregarlo.

| Servicio | Operación | Prueba (método compartido) |
|---|---|---|
| aportes | pagarCuotaConSaldo | PagoConSaldoWebTest.java#obligacionAjena (declarado) |
| aportes | recibirWebhookPasarela | PagosEnrutamientoYWebhookWebTest.java#webhookFirmaInvalida (declarado) |
| conversaciones | enviarMensaje | CU152EnviarMensajeTest.java#ajena (cu152.enviarComo) |
| conversaciones | reaccionarAMensaje | CU154ReaccionarTest.java#unicidadEnLaBase (cu154.reaccionar) |
| conversaciones | borrarMensaje | CU157BorrarMensajeTest.java#ajenosNoBorran (cu157.borrar) |
| conversaciones | bloquearConversacion | CU156BloqueoYPreferenciasTest.java#ajena (cu156.bloquear) |
| conversaciones | cambiarPreferenciasDeConversacion | CU156BloqueoYPreferenciasTest.java#ajena (cu156.preferencias) |
| conversaciones | listarBandejaDelSocio | AccesoDelLadoSocioRepositorioTest.java#bandejaYCarpetasPorObjeto (cu155.bandeja) |
| conversaciones | listarCarpetasDelSocio | AccesoDelLadoSocioRepositorioTest.java#bandejaYCarpetasPorObjeto (cu155.carpetas) |
| entregas | recibirAvisoDelProveedorDeDesembolso | AvisoDelProveedorWebTest.java#firmaInvalida (declarado) |
| inversiones | listarComprobantesDeInversion | CU123Test.java#posicionAjena (declarado) |
| nucleo-financiero | consultarCuentaBancariaDeSocio | CU149CuentaDelNegocioTest.java#cuentaDeSocioAjeno (declarado) |
| publicidad | listarSugerenciasDelSocio | CU142RechazosTest.java#noRepresentante (cu142.delSocio) |
| publicidad | marcarSugerenciasLeidas | CU142RechazosTest.java#noRepresentante (cu142.marcarLeidas) |

## Excepciones declaradas

La ruta lleva identificador pero no identifica un recurso de una persona ni de un grupo: no hay objeto ajeno.

| Servicio | Operación | Motivo |
|---|---|---|
| aportes | cobroDeCuotaRetirado | retirada (410 incondicional, D28, AP-CU21-11): el controlador lanza sin leer la obligacion |
| auditoria | consultarCatalogoOperativo | catalogo operativo por codigo: sin datos de personas; lo acota el permiso |
| auditoria | listarElementosCatalogo | elementos de un catalogo operativo: sin datos de personas; lo acota el permiso |
| auditoria | actualizarEstadoElementoCatalogo | catalogo operativo: lo acota CATALOGO_EDITAR (o AUDITORIA_GESTIONAR/SISTEMAS_ADMIN); sin datos de personas |
| auditoria | obtenerTablaDelCatalogo | ficha del catalogo de datos (metadatos del esquema): sin datos de personas |
| auditoria | guardarFichaDeGobierno | ficha del catalogo de datos (metadatos del esquema): lo acota CATALOGO_DATOS_EDITAR; sin datos de personas |
| auditoria | revisarColumna | revision de una columna del catalogo de datos: lo acota CATALOGO_DATOS_EDITAR; sin datos de personas |
| cumplimiento | reportarIncidente | incidente de seguridad de la empresa: lo acota RESPONSABLE_SEGURIDAD; el incidente no es de una persona |
| cumplimiento | notificarTitulares | incidente de seguridad de la empresa: lo acota RESPONSABLE_SEGURIDAD (el incidente no es de una persona) |
| cumplimiento | responderRequerimientoDeAutoridad | requerimiento de la autoridad a la empresa: lo acota OFICIAL_CUMPLIMIENTO |
| cumplimiento | resolverCribado | cola de cribados del oficial: lo acota OFICIAL_CUMPLIMIENTO; el oficial resuelve toda la cola por diseno (91.4) |
| erp | aprobarPresupuesto | ERP de la empresa: lo acota CONTABILIDAD_ERP_PRESUPUESTO; el presupuesto no es de una persona |
| erp | aprobarOrdenDeCompra | ERP de la empresa: lo acota CONTABILIDAD_ERP_COMPRAS; la orden no es de una persona |
| erp | registrarCobro | ERP de la empresa: lo acota CONTABILIDAD_ERP_COBRAR; la cuenta por cobrar es de un tercero contable, no de un usuario |
| erp | depreciarActivo | ERP de la empresa: lo acota CONTABILIDAD_ERP_ACTIVOS_FIJOS; el activo es de la empresa |
| erp | validarPlantillaDeAsiento | ERP de la empresa: lo acota CONTABILIDAD_ERP_REPORTES; la plantilla no tiene titular |
| garantia | devolverFondo | retirada (410 incondicional, AP-CU29-06): el controlador lanza antes de leer nada; la dispara el sistema |
| grupos | consultarPaqueteDelSorteo | @Publico CU-61: el paquete del sorteo es publico por diseno |
| inversiones | verProductoDeInversion | catalogo de productos: el mismo para toda persona con BILLETERA_VER (CU-120) |
| tarifas | proponerVersionDeParametro | parametro del tarifario de la empresa: lo acota TARIFARIO_ADMINISTRAR; sin titular |
| tarifas | consultarTarifarioVigente | tarifa vigente por codigo: dato comun de la empresa, sin titular (BILLETERA_VER) |
| transparencia | verificarSorteo | @Publico CU-61: verificar el sorteo desde afuera es el sentido de la ruta |
| transparencia | verificarCadena | @Publico CU-73: la cadena de transparencia se comprueba desde afuera |
| transparencia | listarBloques | @Publico CU-72: los eslabones se publican para rehacer el encadenado |
| transparencia | verificarCertificado | @Publico CU-75: un certificado se verifica desde afuera |
