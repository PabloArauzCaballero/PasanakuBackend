# Matriz negativa de autorización por endpoint

Generada por `scripts/verificar_matriz_negativa.py --escribir`. Estática: dice dónde hay un método de prueba
que pide el endpoint y afirma 401/403/404; no ejecuta nada. El borde sin token y con rol insuficiente lo
cubre `SeguridadWebTest` para todas las rutas; esta matriz cuenta el recurso ajeno (BOLA).

**238 con prueba negativa · 47 huecos** sobre 285 endpoints con identificador de recurso.

| Servicio | Con prueba negativa | Huecos |
|---|---|---|
| aportes | 19 | 0 |
| auditoria | 4 | 5 |
| conversaciones | 21 | 0 |
| cumplimiento | 8 | 5 |
| entregas | 11 | 0 |
| erp | 6 | 5 |
| garantia | 15 | 0 |
| grupos | 21 | 4 |
| identidad | 22 | 13 |
| inversiones | 9 | 0 |
| kyc | 10 | 0 |
| notificaciones | 2 | 0 |
| nucleo-financiero | 27 | 0 |
| organizador | 5 | 2 |
| publicidad | 38 | 12 |
| tarifas | 8 | 1 |
| transparencia | 12 | 0 |

## Huecos

| Servicio | Verbo | Ruta | operationId |
|---|---|---|---|
| auditoria | PATCH | `/auditoria/catalogos/{codigo}/elementos/{id}` | actualizarEstadoElementoCatalogo |
| auditoria | POST | `/reportes/{definicionId}/ejecuciones` | ejecutarReporte |
| auditoria | POST | `/reportes/exportaciones/{exportacionId}/descargas` | descargarExportacion |
| auditoria | PUT | `/indicadores/catalogo-de-datos/{esquema}/{tabla}/gobierno` | guardarFichaDeGobierno |
| auditoria | PUT | `/indicadores/catalogo-de-datos/{esquema}/{tabla}/columnas/{columna}/revision` | revisarColumna |
| cumplimiento | POST | `/cumplimiento/seguridad/incidentes/{incidenteId}/reportes` | reportarIncidente |
| cumplimiento | POST | `/cumplimiento/seguridad/incidentes/{incidenteId}/notificaciones` | notificarTitulares |
| cumplimiento | POST | `/uif/requerimientos/{requerimientoId}/respuesta` | responderRequerimientoDeAutoridad |
| cumplimiento | GET | `/cribados/{cribadoId}` | consultarCribado |
| cumplimiento | POST | `/cribados/{cribadoId}/resolucion` | resolverCribado |
| erp | POST | `/erp/presupuestos/{presupuestoId}/aprobacion` | aprobarPresupuesto |
| erp | POST | `/erp/ordenes-de-compra/{ordenId}/aprobacion` | aprobarOrdenDeCompra |
| erp | POST | `/erp/cuentas-por-cobrar/{cuentaId}/cobros` | registrarCobro |
| erp | POST | `/erp/activos/{activoId}/depreciaciones` | depreciarActivo |
| erp | GET | `/erp/plantillas-de-asiento/{plantillaId}/validacion` | validarPlantillaDeAsiento |
| grupos | POST | `/grupos/{grupoId}/invitaciones/{invitacionId}/canje` | canjearInvitacion |
| grupos | POST | `/grupos/solicitudes/{solicitudId}/resoluciones` | resolverAdmision |
| grupos | POST | `/grupos/{grupoId}/administrador/sustitucion` | sustituirAdministrador |
| grupos | POST | `/grupos/{grupoId}/invitaciones` | invitarAlGrupo |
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
| publicidad | GET | `/socios/{socioId}/resenas` | listarResenasDelPortal |
| tarifas | POST | `/tarifas/parametros/{codigo}/versiones` | proponerVersionDeParametro |

## Cubiertos por prueba de caso de uso encadenada

Operación → método del caso de uso que llama su controlador → prueba contra la base real que lo llama con un
actor ajeno y espera `NoEncontrado`/denegado. Es un vínculo por nombre de método: se revisa a mano al agregarlo.

| Servicio | Operación | Prueba (método compartido) |
|---|---|---|
| aportes | pagarCuotaConSaldo | PagoConSaldoWebTest.java#obligacionAjena (declarado) |
| aportes | recibirWebhookPasarela | PagosEnrutamientoYWebhookWebTest.java#webhookFirmaInvalida (declarado) |
| conversaciones | enviarMensaje | CU152EnviarMensajeTest.java#ajena (cu152.enviarComo) |
| conversaciones | reaccionarAMensaje | CU154ReaccionarTest.java#unicidadEnLaBase (cu154.reaccionar) |
| conversaciones | quitarReaccion | CU155CarpetasAjenasTest.java#reaccionYBloqueoDeConversacionAjena (cu154.quitar) |
| conversaciones | borrarMensaje | CU157BorrarMensajeTest.java#ajenosNoBorran (cu157.borrar) |
| conversaciones | marcarLectura | TiempoRealWebTest.java#lecturaDeAjena (declarado) |
| conversaciones | listarEventosDeConversacion | TiempoRealWebTest.java#eventosDeAjena (declarado) |
| conversaciones | moverConversacionACarpeta | CU155CarpetasAjenasTest.java#carpetasDeUnSocioAjeno (cu155.mover) |
| conversaciones | bloquearConversacion | CU156BloqueoYPreferenciasTest.java#ajena (cu156.bloquear) |
| conversaciones | desbloquearConversacion | CU155CarpetasAjenasTest.java#reaccionYBloqueoDeConversacionAjena (cu156.desbloquear) |
| conversaciones | cambiarPreferenciasDeConversacion | CU156BloqueoYPreferenciasTest.java#ajena (cu156.preferencias) |
| conversaciones | listarBandejaDelSocio | AccesoDelLadoSocioRepositorioTest.java#bandejaYCarpetasPorObjeto (cu155.bandeja) |
| conversaciones | listarCarpetasDelSocio | AccesoDelLadoSocioRepositorioTest.java#bandejaYCarpetasPorObjeto (cu155.carpetas) |
| conversaciones | crearCarpeta | CU155CarpetasAjenasTest.java#carpetasDeUnSocioAjeno (cu155.crear) |
| conversaciones | editarCarpeta | CU155CarpetasAjenasTest.java#carpetasDeUnSocioAjeno (cu155.editar) |
| conversaciones | borrarCarpeta | CU155CarpetasAjenasTest.java#carpetasDeUnSocioAjeno (cu155.borrar) |
| grupos | proponerAdmision | CU68AceptarIngresoTest.java#ajenoNoDecide (declarado) |
| grupos | votarAcuerdo | AcuerdosControllerWebTest.java#quienNoParticipaNoVota (declarado) |
| grupos | listarSolicitudesDeIngreso | CU68AceptarIngresoTest.java#cola (declarado) |
| inversiones | listarComprobantesDeInversion | CU123Test.java#posicionAjena (declarado) |
| nucleo-financiero | consultarCuentaBancariaDeSocio | CU149CuentaDelNegocioTest.java#cuentaDeSocioAjeno (declarado) |
| publicidad | listarSugerenciasDelSocio | CU142RechazosTest.java#noRepresentante (cu142.delSocio) |
| publicidad | marcarSugerenciasLeidas | CU142RechazosTest.java#noRepresentante (cu142.marcarLeidas) |
| publicidad | descargarDocumentoDeSocio | DocumentoDeSocioWebTest.java#descargar (declarado) |
| publicidad | cargarImportacionDeCatalogo | ImportacionDeCatalogoWebTest.java#cargarRechazos (declarado) |
| publicidad | verImportacionDeCatalogo | CU144ImportacionAjenaTest.java#importacionesDeOtroSocio (cu144.ver) |
| publicidad | confirmarImportacionDeCatalogo | CU144ImportacionAjenaTest.java#importacionesDeOtroSocio (cu144.confirmar) |
| publicidad | descartarImportacionDeCatalogo | CU144ImportacionAjenaTest.java#importacionesDeOtroSocio (cu144.descartar) |
| publicidad | listarProductosDelSocio | CU147ProductosAjenosTest.java#productosDeOtroSocio (cu147.listar) |
| publicidad | crearProductoDelSocio | CU147ProductosAjenosTest.java#productosDeOtroSocio (cu147.crear) |
| publicidad | subirImagenDeProducto | CU147ProductosAjenosTest.java#productosDeOtroSocio (cu147.imagen) |
| publicidad | cambiarEstadoDeProducto | CU147ProductosAjenosTest.java#productosDeOtroSocio (cu147.cambiarEstado) |

## Excepciones declaradas

La ruta lleva identificador pero no identifica un recurso de una persona ni de un grupo: no hay objeto ajeno.

| Servicio | Operación | Motivo |
|---|---|---|
| aportes | cobroDeCuotaRetirado | retirada (410 incondicional, D28, AP-CU21-11): el controlador lanza sin leer la obligacion |
| auditoria | consultarCatalogoOperativo | catalogo operativo por codigo: sin datos de personas; lo acota el permiso |
| auditoria | listarElementosCatalogo | elementos de un catalogo operativo: sin datos de personas; lo acota el permiso |
| auditoria | obtenerTablaDelCatalogo | ficha del catalogo de datos (metadatos del esquema): sin datos de personas |
| garantia | devolverFondo | retirada (410 incondicional, AP-CU29-06): el controlador lanza antes de leer nada; la dispara el sistema |
| grupos | consultarPaqueteDelSorteo | @Publico CU-61: el paquete del sorteo es publico por diseno |
| inversiones | verProductoDeInversion | catalogo de productos: el mismo para toda persona con BILLETERA_VER (CU-120) |
| tarifas | consultarTarifarioVigente | tarifa vigente por codigo: dato comun de la empresa, sin titular (BILLETERA_VER) |
| transparencia | verificarSorteo | @Publico CU-61: verificar el sorteo desde afuera es el sentido de la ruta |
| transparencia | verificarCadena | @Publico CU-73: la cadena de transparencia se comprueba desde afuera |
| transparencia | listarBloques | @Publico CU-72: los eslabones se publican para rehacer el encadenado |
| transparencia | verificarCertificado | @Publico CU-75: un certificado se verifica desde afuera |
