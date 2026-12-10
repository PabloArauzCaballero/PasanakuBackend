# Matriz negativa de autorización por endpoint

Generada por `scripts/verificar_matriz_negativa.py --escribir`. Estática: dice dónde hay un método de prueba
que pide el endpoint y afirma 401/403/404; no ejecuta nada. El borde sin token y con rol insuficiente lo
cubre `SeguridadWebTest` para todas las rutas; esta matriz cuenta el recurso ajeno (BOLA).

**206 con prueba negativa · 89 huecos** sobre 295 endpoints con identificador de recurso.

| Servicio | Con prueba negativa | Huecos |
|---|---|---|
| aportes | 16 | 3 |
| auditoria | 4 | 5 |
| conversaciones | 13 | 8 |
| cumplimiento | 8 | 5 |
| entregas | 11 | 0 |
| erp | 6 | 5 |
| garantia | 11 | 2 |
| grupos | 17 | 8 |
| identidad | 23 | 13 |
| inversiones | 9 | 0 |
| kyc | 10 | 0 |
| notificaciones | 2 | 0 |
| nucleo-financiero | 25 | 2 |
| organizador | 10 | 8 |
| publicidad | 29 | 21 |
| tarifas | 4 | 5 |
| transparencia | 8 | 4 |

## Huecos

| Servicio | Verbo | Ruta | operationId |
|---|---|---|---|
| aportes | POST | `/aportes/obligaciones/{obligacionId}/pagos` | cobroDeCuotaRetirado |
| aportes | POST | `/aportes/obligaciones/{obligacionId}/pago-con-saldo` | pagarCuotaConSaldo |
| aportes | POST | `/pagos/webhooks/{proveedorCodigo}` | recibirWebhookPasarela |
| auditoria | PATCH | `/auditoria/catalogos/{codigo}/elementos/{id}` | actualizarEstadoElementoCatalogo |
| auditoria | POST | `/reportes/{definicionId}/ejecuciones` | ejecutarReporte |
| auditoria | POST | `/reportes/exportaciones/{exportacionId}/descargas` | descargarExportacion |
| auditoria | PUT | `/indicadores/catalogo-de-datos/{esquema}/{tabla}/gobierno` | guardarFichaDeGobierno |
| auditoria | PUT | `/indicadores/catalogo-de-datos/{esquema}/{tabla}/columnas/{columna}/revision` | revisarColumna |
| conversaciones | DELETE | `/conversaciones/{conversacionId}/mensajes/{mensajeId}/reaccion` | quitarReaccion |
| conversaciones | POST | `/conversaciones/{conversacionId}/lectura` | marcarLectura |
| conversaciones | GET | `/conversaciones/{conversacionId}/eventos` | listarEventosDeConversacion |
| conversaciones | PUT | `/conversaciones/{conversacionId}/carpeta` | moverConversacionACarpeta |
| conversaciones | DELETE | `/conversaciones/{conversacionId}/bloqueo` | desbloquearConversacion |
| conversaciones | POST | `/conversaciones/socios/{socioId}/carpetas` | crearCarpeta |
| conversaciones | PATCH | `/conversaciones/socios/{socioId}/carpetas/{carpetaId}` | editarCarpeta |
| conversaciones | DELETE | `/conversaciones/socios/{socioId}/carpetas/{carpetaId}` | borrarCarpeta |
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
| garantia | POST | `/cobranza/restricciones/{restriccionId}/levantamiento` | levantarRestriccion |
| garantia | POST | `/garantia/fondos/{grupoId}/devolucion` | devolverFondo |
| grupos | POST | `/grupos/{grupoId}/invitaciones/{invitacionId}/canje` | canjearInvitacion |
| grupos | POST | `/grupos/solicitudes/{solicitudId}/propuestas` | proponerAdmision |
| grupos | POST | `/grupos/solicitudes/{solicitudId}/resoluciones` | resolverAdmision |
| grupos | POST | `/grupos/{grupoId}/administrador/sustitucion` | sustituirAdministrador |
| grupos | POST | `/acuerdos/{acuerdoId}/votos` | votarAcuerdo |
| grupos | POST | `/grupos/{grupoId}/invitaciones` | invitarAlGrupo |
| grupos | GET | `/grupos/{grupoId}/solicitudes` | listarSolicitudesDeIngreso |
| grupos | GET | `/grupos/participantes/{usuarioId}/actividad` | consultarActividad |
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
| nucleo-financiero | POST | `/billetera/retenciones/{retencionId}/liberacion-de-mercado` | liberarRetencionDelMercado |
| nucleo-financiero | GET | `/billeteras-de-socio/{socioId}/cuenta-bancaria` | consultarCuentaBancariaDeSocio |
| organizador | GET | `/organizadores/usuarios/{usuarioId}/habilitacion` | consultarHabilitacionPersonal |
| organizador | GET | `/organizadores/postulaciones/{solicitudId}/expediente` | consultarExpedienteDeHabilitacion |
| organizador | POST | `/organizadores/postulaciones/{solicitudId}/resolucion` | resolverHabilitacion |
| organizador | POST | `/organizadores/postulaciones/{solicitudId}/revision` | revisarHabilitacion |
| organizador | POST | `/organizadores/{organizadorId}/contratos` | emitirContrato |
| organizador | POST | `/organizadores/contratos/{contratoId}/rescision` | rescindirContrato |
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
| tarifas | POST | `/comisiones/cotizaciones/{cotizacionId}/aceptacion` | aceptarCotizacion |
| tarifas | POST | `/comisiones/devengos/{devengoId}/cobros` | anotarCobroDeComision |
| tarifas | POST | `/tarifas/tarifarios/{tarifarioId}/vigencia` | ponerTarifarioVigente |
| tarifas | POST | `/tarifas/liquidaciones/{periodo}/cierre` | cerrarLiquidacion |
| tarifas | POST | `/tarifas/parametros/{codigo}/versiones` | proponerVersionDeParametro |
| transparencia | POST | `/reputacion/eventos/{eventoId}/compensacion` | compensarEventoReputacion |
| transparencia | POST | `/reputacion/insignias/{otorgadaId}/revocacion` | revocarInsignia |
| transparencia | POST | `/reputacion/certificados/{codigo}/revocacion` | revocarCertificado |
| transparencia | POST | `/reputacion/riesgo/alertas/{alertaId}/cierre` | cerrarAlertaRiesgo |

## Cubiertos por prueba de caso de uso encadenada

Operación → método del caso de uso que llama su controlador → prueba contra la base real que lo llama con un
actor ajeno y espera `NoEncontrado`/denegado. Es un vínculo por nombre de método: se revisa a mano al agregarlo.

| Servicio | Operación | Prueba (método compartido) |
|---|---|---|
| conversaciones | enviarMensaje | CU152EnviarMensajeTest.java#ajena (cu152.enviarComo) |
| conversaciones | reaccionarAMensaje | CU154ReaccionarTest.java#unicidadEnLaBase (cu154.reaccionar) |
| conversaciones | borrarMensaje | CU157BorrarMensajeTest.java#ajenosNoBorran (cu157.borrar) |
| conversaciones | bloquearConversacion | CU156BloqueoYPreferenciasTest.java#ajena (cu156.bloquear) |
| conversaciones | cambiarPreferenciasDeConversacion | CU156BloqueoYPreferenciasTest.java#ajena (cu156.preferencias) |
| conversaciones | listarBandejaDelSocio | AccesoDelLadoSocioRepositorioTest.java#bandejaYCarpetasPorObjeto (cu155.bandeja) |
| conversaciones | listarCarpetasDelSocio | AccesoDelLadoSocioRepositorioTest.java#bandejaYCarpetasPorObjeto (cu155.carpetas) |
| inversiones | listarComprobantesDeInversion | CU123Test.java#posicionAjena (declarado) |
| publicidad | listarSugerenciasDelSocio | CU142RechazosTest.java#noRepresentante (cu142.delSocio) |
| publicidad | marcarSugerenciasLeidas | CU142RechazosTest.java#noRepresentante (cu142.marcarLeidas) |

## Excepciones declaradas

La ruta lleva identificador pero no identifica un recurso de una persona ni de un grupo: no hay objeto ajeno.

| Servicio | Operación | Motivo |
|---|---|---|
| auditoria | consultarCatalogoOperativo | catalogo operativo por codigo: sin datos de personas; lo acota el permiso |
| auditoria | listarElementosCatalogo | elementos de un catalogo operativo: sin datos de personas; lo acota el permiso |
| auditoria | obtenerTablaDelCatalogo | ficha del catalogo de datos (metadatos del esquema): sin datos de personas |
| grupos | consultarPaqueteDelSorteo | @Publico CU-61: el paquete del sorteo es publico por diseno |
| inversiones | verProductoDeInversion | catalogo de productos: el mismo para toda persona con BILLETERA_VER (CU-120) |
| tarifas | consultarTarifarioVigente | tarifa vigente por codigo: dato comun de la empresa, sin titular (BILLETERA_VER) |
| transparencia | verificarSorteo | @Publico CU-61: verificar el sorteo desde afuera es el sentido de la ruta |
| transparencia | verificarCadena | @Publico CU-73: la cadena de transparencia se comprueba desde afuera |
| transparencia | listarBloques | @Publico CU-72: los eslabones se publican para rehacer el encadenado |
| transparencia | verificarCertificado | @Publico CU-75: un certificado se verifica desde afuera |
