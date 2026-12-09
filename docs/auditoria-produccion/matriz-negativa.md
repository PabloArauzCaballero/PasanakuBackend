# Matriz negativa de autorización por endpoint

Generada por `scripts/verificar_matriz_negativa.py --escribir`. Estática: dice dónde hay un método de prueba
que pide el endpoint y afirma 401/403/404; no ejecuta nada. El borde sin token y con rol insuficiente lo
cubre `SeguridadWebTest` para todas las rutas; esta matriz cuenta el recurso ajeno (BOLA).

**174 con prueba negativa · 122 huecos** sobre 296 endpoints con identificador de recurso.

| Servicio | Con prueba negativa | Huecos |
|---|---|---|
| aportes | 15 | 3 |
| auditoria | 1 | 8 |
| conversaciones | 5 | 16 |
| cumplimiento | 8 | 5 |
| entregas | 10 | 1 |
| erp | 6 | 5 |
| garantia | 7 | 9 |
| grupos | 16 | 9 |
| identidad | 22 | 14 |
| inversiones | 7 | 2 |
| kyc | 8 | 2 |
| notificaciones | 1 | 1 |
| nucleo-financiero | 24 | 2 |
| organizador | 10 | 8 |
| publicidad | 27 | 23 |
| tarifas | 3 | 6 |
| transparencia | 4 | 8 |

## Huecos

| Servicio | Verbo | Ruta | operationId |
|---|---|---|---|
| aportes | POST | `/aportes/obligaciones/{obligacionId}/pagos` | cobroDeCuotaRetirado |
| aportes | POST | `/aportes/obligaciones/{obligacionId}/pago-con-saldo` | pagarCuotaConSaldo |
| aportes | POST | `/pagos/webhooks/{proveedorCodigo}` | recibirWebhookPasarela |
| auditoria | GET | `/auditoria/catalogos/{codigo}` | consultarCatalogoOperativo |
| auditoria | GET | `/auditoria/catalogos/{codigo}/elementos` | listarElementosCatalogo |
| auditoria | PATCH | `/auditoria/catalogos/{codigo}/elementos/{id}` | actualizarEstadoElementoCatalogo |
| auditoria | POST | `/reportes/{definicionId}/ejecuciones` | ejecutarReporte |
| auditoria | POST | `/reportes/exportaciones/{exportacionId}/descargas` | descargarExportacion |
| auditoria | GET | `/indicadores/catalogo-de-datos/tablas/{esquema}/{tabla}` | obtenerTablaDelCatalogo |
| auditoria | PUT | `/indicadores/catalogo-de-datos/{esquema}/{tabla}/gobierno` | guardarFichaDeGobierno |
| auditoria | PUT | `/indicadores/catalogo-de-datos/{esquema}/{tabla}/columnas/{columna}/revision` | revisarColumna |
| conversaciones | POST | `/conversaciones/{conversacionId}/mensajes` | enviarMensaje |
| conversaciones | POST | `/conversaciones/{conversacionId}/adjuntos` | subirAdjunto |
| conversaciones | PUT | `/conversaciones/{conversacionId}/mensajes/{mensajeId}/reaccion` | reaccionarAMensaje |
| conversaciones | DELETE | `/conversaciones/{conversacionId}/mensajes/{mensajeId}/reaccion` | quitarReaccion |
| conversaciones | POST | `/conversaciones/{conversacionId}/mensajes/{mensajeId}/borrado` | borrarMensaje |
| conversaciones | POST | `/conversaciones/{conversacionId}/lectura` | marcarLectura |
| conversaciones | GET | `/conversaciones/{conversacionId}/eventos` | listarEventosDeConversacion |
| conversaciones | PUT | `/conversaciones/{conversacionId}/carpeta` | moverConversacionACarpeta |
| conversaciones | PUT | `/conversaciones/{conversacionId}/bloqueo` | bloquearConversacion |
| conversaciones | DELETE | `/conversaciones/{conversacionId}/bloqueo` | desbloquearConversacion |
| conversaciones | PUT | `/conversaciones/{conversacionId}/preferencias` | cambiarPreferenciasDeConversacion |
| conversaciones | GET | `/conversaciones/socios/{socioId}/bandeja` | listarBandejaDelSocio |
| conversaciones | GET | `/conversaciones/socios/{socioId}/carpetas` | listarCarpetasDelSocio |
| conversaciones | POST | `/conversaciones/socios/{socioId}/carpetas` | crearCarpeta |
| conversaciones | PATCH | `/conversaciones/socios/{socioId}/carpetas/{carpetaId}` | editarCarpeta |
| conversaciones | DELETE | `/conversaciones/socios/{socioId}/carpetas/{carpetaId}` | borrarCarpeta |
| cumplimiento | POST | `/cumplimiento/seguridad/incidentes/{incidenteId}/reportes` | reportarIncidente |
| cumplimiento | POST | `/cumplimiento/seguridad/incidentes/{incidenteId}/notificaciones` | notificarTitulares |
| cumplimiento | POST | `/uif/requerimientos/{requerimientoId}/respuesta` | responderRequerimientoDeAutoridad |
| cumplimiento | GET | `/cribados/{cribadoId}` | consultarCribado |
| cumplimiento | POST | `/cribados/{cribadoId}/resolucion` | resolverCribado |
| entregas | POST | `/desembolsos/{ordenId}/respuesta` | anotarRespuestaDesembolso |
| erp | POST | `/erp/presupuestos/{presupuestoId}/aprobacion` | aprobarPresupuesto |
| erp | POST | `/erp/ordenes-de-compra/{ordenId}/aprobacion` | aprobarOrdenDeCompra |
| erp | POST | `/erp/cuentas-por-cobrar/{cuentaId}/cobros` | registrarCobro |
| erp | POST | `/erp/activos/{activoId}/depreciaciones` | depreciarActivo |
| erp | GET | `/erp/plantillas-de-asiento/{plantillaId}/validacion` | validarPlantillaDeAsiento |
| garantia | POST | `/cobranza/restricciones/{restriccionId}/levantamiento` | levantarRestriccion |
| garantia | POST | `/garantia/fondos/{grupoId}/devolucion` | devolverFondo |
| garantia | POST | `/garantia/reemplazos/{reemplazoId}/aprobacion` | aprobarReemplazo |
| garantia | POST | `/garantia/reemplazos/{reemplazoId}/ejecucion` | ejecutarReemplazo |
| garantia | POST | `/garantia/grupos/{grupoId}/disolucion` | iniciarDisolucion |
| garantia | POST | `/garantia/disoluciones/{disolucionId}/cierre` | cerrarDisolucion |
| garantia | POST | `/garantia/respaldo/reservas/{reservaId}/ampliacion` | ampliarRespaldo |
| garantia | POST | `/garantia/respaldo/reservas/{reservaId}/liberacion` | liberarRespaldo |
| garantia | POST | `/garantia/respaldo/coberturas/{coberturaId}/reversa` | reversarCoberturaRespaldo |
| grupos | POST | `/grupos/{grupoId}/invitaciones/{invitacionId}/canje` | canjearInvitacion |
| grupos | POST | `/grupos/solicitudes/{solicitudId}/propuestas` | proponerAdmision |
| grupos | POST | `/grupos/solicitudes/{solicitudId}/resoluciones` | resolverAdmision |
| grupos | POST | `/grupos/{grupoId}/administrador/sustitucion` | sustituirAdministrador |
| grupos | POST | `/acuerdos/{acuerdoId}/votos` | votarAcuerdo |
| grupos | POST | `/grupos/{grupoId}/invitaciones` | invitarAlGrupo |
| grupos | GET | `/grupos/{grupoId}/solicitudes` | listarSolicitudesDeIngreso |
| grupos | GET | `/grupos/participantes/{usuarioId}/actividad` | consultarActividad |
| grupos | GET | `/grupos/sorteos/{sorteoId}/paquete` | consultarPaqueteDelSorteo |
| identidad | PATCH | `/usuarios-internos/{id}` | actualizarUsuarioInterno |
| identidad | POST | `/usuarios-internos/{id}/desbloquear` | desbloquearUsuarioInterno |
| identidad | POST | `/roles/solicitudes/{solicitudId}/rechazo` | rechazarSolicitudDeRol |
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
| inversiones | GET | `/inversiones/posiciones/{posicionId}/comprobantes` | listarComprobantesDeInversion |
| inversiones | GET | `/inversiones/productos/{codigo}` | verProductoDeInversion |
| kyc | PUT | `/usuarios/verificaciones/correo/{verificacionId}/borrador` | guardarBorradorOnboarding |
| kyc | POST | `/usuarios/{usuarioId}/documentos` | subirDocumento |
| notificaciones | POST | `/notificaciones/webhooks/{proveedor}` | procesarRespuestaEntrante |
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
| publicidad | GET | `/publicidad/socios/{socioId}/sugerencias` | listarSugerenciasDelSocio |
| publicidad | POST | `/publicidad/socios/{socioId}/sugerencias/leidas` | marcarSugerenciasLeidas |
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
| tarifas | GET | `/tarifas/vigentes/{codigo}` | consultarTarifarioVigente |
| transparencia | GET | `/publico/sorteos/{sorteoId}/verificacion` | verificarSorteo |
| transparencia | POST | `/reputacion/eventos/{eventoId}/compensacion` | compensarEventoReputacion |
| transparencia | GET | `/publico/grupos/{grupoId}/verificacion` | verificarCadena |
| transparencia | GET | `/publico/grupos/{grupoId}/bloques` | listarBloques |
| transparencia | POST | `/reputacion/insignias/{otorgadaId}/revocacion` | revocarInsignia |
| transparencia | POST | `/reputacion/certificados/{codigo}/revocacion` | revocarCertificado |
| transparencia | GET | `/verificar/{codigo}` | verificarCertificado |
| transparencia | POST | `/reputacion/riesgo/alertas/{alertaId}/cierre` | cerrarAlertaRiesgo |
