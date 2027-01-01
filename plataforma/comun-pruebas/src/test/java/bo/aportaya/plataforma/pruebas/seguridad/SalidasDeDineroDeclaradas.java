package bo.aportaya.plataforma.pruebas.seguridad;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * E17 H1.S1.M10 · La declaracion de cada ruta que cambia estado en los servicios que mueven plata: pide segundo factor,
 * saca plata sin pedirlo (con su motivo) o no saca plata. Una ruta nueva se agrega a una de las tres.
 */
final class SalidasDeDineroDeclaradas {

    private SalidasDeDineroDeclaradas() {}

    /** Su contrato recibe la evidencia del segundo factor ({@code evidenciaMfa}). */
    static final Set<String> CON_SEGUNDO_FACTOR = palabras(
            """
                    nucleo-financiero/solicitarRetiro
                    nucleo-financiero/transferirSaldo
                    nucleo-financiero/pagarQr
                    nucleo-financiero/solicitarRetiroDeSocio
                    nucleo-financiero/registrarCuentaBancariaDeSocio
                    entregas/registrarCuentaDestino
                    entregas/designarCuentaPrincipal
                    entregas/verificarCuentaPorOperador
                    entregas/autorizarEntrega
                    entregas/emitirOrdenDesembolso
                    entregas/anularOrdenDesembolso
                    entregas/aprobarReenvioDeEntrega
                    publicidad/comprarAAliado
                    garantia/confirmarAnulacion
            """);

    /** Sacan o mueven plata sin pedir codigo, y por que. Los que dicen DUENO son decision del dueno del producto. */
    static final Map<String, String> EXCEPTUADAS = Map.ofEntries(
            Map.entry("aportes/pagarCuotaConSaldo", "DUENO: pagar la cuota con saldo no pide codigo."),
            Map.entry(
                    "aportes/fijarMiPagoAutomatico", "DUENO: es pagar la cuota propia con saldo, que no pide codigo."),
            Map.entry(
                    "nucleo-financiero/retenerSaldo",
                    "DUENO: comprar entre personas (COMPRA_EN_MERCADO) no pide codigo. La compra a un aliado si lo pide."),
            Map.entry(
                    "nucleo-financiero/cerrarRetencion",
                    "Ejecuta plata ya apartada; lo que se confirma se confirma al apartar."),
            Map.entry("nucleo-financiero/pagarAlAliado", "Paga una compra ya apartada: el codigo se pidio al comprar."),
            // Sin codigo aqui: la llama un servicio, no una persona. Autoriza el rol SERVICIO_PUBLICIDAD; la frenan el
            // reclamo abierto (R-BIL-40), que se resuelve una sola vez, y que la plata ya estaba apartada.
            Map.entry(
                    "nucleo-financiero/resolverReclamoDeCompra",
                    "Paga o devuelve una compra apartada con codigo; solo publicidad, con el reclamo abierto."),
            Map.entry(
                    "publicidad/confirmarEntregaDeCompra",
                    "Cierra una compra ya confirmada con codigo y le paga al aliado."),
            Map.entry(
                    "publicidad/confirmarEntregaDeVenta",
                    "El negocio entrega y cobra una compra que quien compro ya confirmo con codigo."),
            Map.entry(
                    "nucleo-financiero/debitarInversion",
                    "Pasa saldo propio a una inversion a nombre de la misma persona."),
            Map.entry(
                    "inversiones/crearOrdenDeInversion",
                    "Pasa saldo propio a una inversion a nombre de la misma persona."),
            Map.entry("entregas/ejecutarEntrega", "Ejecuta una entrega ya autorizada: el codigo se pide al autorizar."),
            Map.entry(
                    "entregas/confirmarRetomaDeEntrega",
                    "Reintenta una entrega ya autorizada; la confirma una segunda persona del equipo."),
            Map.entry(
                    "aportes/aprobarReembolso",
                    "Del equipo, con dos personas: la plata vuelve a la billetera de quien pago."),
            Map.entry(
                    "aportes/aprobarResolucionDePago",
                    "Del equipo, con dos personas: resuelve un pago que no se pudo aplicar."),
            Map.entry(
                    "nucleo-financiero/aprobarResolucionDeRecarga",
                    "Del equipo, con dos personas: resuelve una recarga sin acreditar."),
            Map.entry(
                    "nucleo-financiero/autorizarLiberacionDeRetiros",
                    "Del equipo, con dos personas: deja salir retiros de negocio que su titular ya pidio con codigo."),
            Map.entry(
                    "nucleo-financiero/autorizarReverso",
                    "Del equipo, con dos personas: contra-asiento de un movimiento ya hecho."),
            Map.entry(
                    "nucleo-financiero/aprobarPermisoDeDevolucion",
                    "Del equipo, con dos personas: habilita una sola devolucion; la mueve autorizar el reverso, otro acto."),
            Map.entry(
                    "nucleo-financiero/autorizarActoDeRestitucion",
                    "Del equipo, con dos personas: cierra la plata de un reverso que no se pudo hacer."),
            Map.entry(
                    "tarifas/autorizarDevolucionDeComision",
                    "Del equipo, con dos personas: devuelve una comision a quien la pago."),
            Map.entry(
                    "garantia/autorizarDevolucionDePartida",
                    "Del equipo, con dos personas: devuelve a quien la pago una partida a aclarar. Apagada."),
            Map.entry(
                    "erp/pagarFacturaDeProveedor",
                    "Del equipo: plata de la empresa; quien aprobo la factura no la paga."),
            Map.entry(
                    "erp/resolverCuentaDeProveedor",
                    "Del equipo, dos personas y espera: fija donde cobra el proveedor, y pagar es otro acto."),
            Map.entry(
                    "erp/aprobarOtraVezFacturaDeProveedor",
                    "Del equipo, segunda persona: habilita el pago de una compra grande, y pagar es otro acto."),
            Map.entry("garantia/ejecutarReemplazo", "Apagada por omision (REEMPLAZO_Y_DISOLUCION_HABILITADO)."),
            Map.entry("garantia/cerrarDisolucion", "Apagada por omision (REEMPLAZO_Y_DISOLUCION_HABILITADO)."));

    /** No sacan plata: cargan, cobran, devuelven lo apartado, piden sin mover, o son de gestion y de ambientes de prueba. */
    private static final Map<String, String> SIN_SALIDA = Map.ofEntries(
            Map.entry(
                    "aportes",
                    """
                    cobroDeCuotaRetirado solicitarReembolso rechazarReembolso registrarDisputa darDeAltaProveedor
                    pedirDevolucionDeRecargo proponerResolucionDePago rechazarResolucionDePago enrutarCobro
                    recibirWebhookPasarela generarObligacionesDelPeriodo emitirAvisoDePagoSimulado simularAvisoDeMiPago
                    emitirAvisosSimuladosDelGrupo cerrarClaveDePagoDeCuota emitirOrdenDeCobroDeCuota
                    activarProveedorDePago rechazarProveedorDePago
                    """),
            Map.entry(
                    "entregas",
                    """
                    prepararCuentaDestino prepararCuentaPrincipal verificarCuentaDePrueba verificarCuentaDestino
                    pedirRetomaDeEntrega anotarRespuestaDesembolso recibirAvisoDelProveedorDeDesembolso fondearPozo
                    refondearPozo pedirReenvioDeEntrega
                    """),
            Map.entry(
                    "erp",
                    """
                    abrirEjercicioFiscal cerrarPeriodoContable crearPresupuesto aprobarPresupuesto darDeAltaTercero
                    pedirAnulacionDeFactura resolverAnulacionDeFactura pedirAnulacionDePago resolverAnulacionDePago
                    pedirAnulacionDeCuentaPorCobrar resolverAnulacionDeCuentaPorCobrar pedirAnulacionDeCobro
                    resolverAnulacionDeCobro reconfirmarAutor crearOrdenDeCompra aprobarOrdenDeCompra
                    registrarFacturaDeProveedor aprobarFacturaDeProveedor abrirCuentaPorCobrar registrarCobro
                    depreciarActivo correrDepreciacionDelPeriodo generarEstadoFinanciero
                    proponerCuentaDeProveedor subirArchivoDeFactura proponerTopeDeCompra resolverTopeDeCompra
                    cargarExtractoDeEmpresa rendirGastos resolverRendicion registrarContratoConProveedor
                    """),
            Map.entry(
                    "garantia",
                    """
                    declararIncumplimiento presentarDescargo avisarDeNuevo resolverDescargo apelarDescargo
                    resolverApelacion ejecutarAval restringirDeudor levantarRestriccion devolverFondo proponerReemplazo
                    prepararRepartoDeRecargos autorizarRepartoDeRecargos proponerDevolucionDePartida
                    aprobarReemplazo cancelarReemplazo iniciarDisolucion cancelarDisolucion proponerAnulacion
                    rechazarAnulacion
                    """),
            Map.entry("grupos", "solicitarRetiro"),
            Map.entry(
                    "inversiones",
                    """
                    sincronizarCatalogoDeInversion sincronizarValoresDeCuota sincronizarOrdenDeInversion
                    solicitarRescateDeInversion sincronizarRescateDeInversion correrDevengoDeDpf simularCajaDeInversion
                    reintentarInstruccionesAlLibro aprobarCorridaDeInversiones rechazarCorridaDeInversiones
                    """),
            // Cerrar una clave: la pide el titular (el retiro de negocio, solo su ADMIN) despues de 60 s; no mueve
            // plata y
            // solo impide que el pedido viejo se haga. Congelar: solo SERVICIO_PUBLICIDAD; deja la plata donde esta.
            // Sin
            // segundo factor porque ninguna saca nada.
            Map.entry(
                    "nucleo-financiero",
                    """
                    cotizarOperacion solicitarRecarga acreditarRecarga proponerResolucionDeRecarga
                    rechazarResolucionDeRecarga pagarRecargaDePrueba pagarAlTercero marcarEjecucionPendiente
                    liberarRetencionDeCompra liberarRetencionDelMercado acreditarRescate simularDesembolso
                    simularPagoDeRecargaAjena simularRechazoDeRecargaAjena simularDesembolsoAjeno emitirQrDeNegocioDePrueba
                    consultarDestinoDeTransferencia consultarDestinoDeCompra solicitarReverso rechazarReverso
                    descargarExtracto comprobarExtracto solicitarCierreBilletera bloquearPorAutoridad
                    levantarBloqueoPorAutoridad emitirQr leerQr conciliarCustodia ejecutarCierreDiario
                    verificarCuentaBancariaDeSocio emitirQrDeSocio
                    recibirAvisoDeRecarga explicarCasoContable devolverCasoContable cerrarCasoContable
                    proponerLiberacionDeRetiros cerrarClaveDeBilletera cerrarClaveDeRetiroDeSocio
                    congelarRetencionDeCompra pedirActoDeRestitucion rechazarActoDeRestitucion
                    presentarReclamoDeRestitucion resolverReclamoDeRestitucion pedirPermisoDeDevolucion
                    """),
            Map.entry(
                    "publicidad",
                    """
                    cancelarCompra emitirCodigoDeEntrega guardarPublicacion quitarGuardado sugerirAlSocio
                    marcarSugerenciasLeidas calificarCompra responderResena denunciarResena postularSocioComercial
                    verificarSocioComercial darDeAltaAnunciante crearCampana aprobarCampana rechazarCampana
                    subirPiezaCreativa moderarPiezaCreativa programarAnuncio entregarAnuncio registrarClic
                    registrarConversion liquidarPeriodo subirImagenDeAnuncio crearAnuncio pausarAnuncio reanudarAnuncio
                    mostrarAnuncio tocarAnuncio abrirExpedienteDeSocio editarExpedienteDeSocio
                    declararBeneficiariosFinales enviarExpedienteARevision subirDocumentoDeSocio
                    abrirDocumentoReservadoDeSocio designarRepresentanteLegal solicitarCribadoDeSocio
                    resolverExpedienteDeSocio crearPaqueteDeSocio editarPaqueteDeSocio habilitarPaqueteAlSocio
                    cargarImportacionDeCatalogo confirmarImportacionDeCatalogo descartarImportacionDeCatalogo
                    editarPerfilDelSocio invitarUsuarioDelSocio cambiarRolDeUsuarioDelSocio revocarUsuarioDelSocio
                    reenviarInvitacionDelSocio crearProductoDelSocio editarProductoDelSocio subirImagenDeProducto
                    cambiarEstadoDeProducto crearSucursal editarSucursal agregarFotoDeProducto ordenarFotosDeProducto
                    quitarFotoDeProducto responderResenaDesdeElPortal marcarSugerenciaLeida
                    solicitarCorreccionDeFactura resolverCorreccionDeFactura crearEnlace editarEnlace
                    proponerDestinoDeEnlace decidirDestinoDeEnlace cambiarEstadoDeEnlace crearPaginaDeEnlaces
                    guardarBorradorDePagina publicarPaginaDeEnlaces decidirVersionDePagina restaurarVersionDePagina
                    reclamarEntregaDeVenta
                    responderReclamoDeEntrega declararSinVinculo
                    """),
            Map.entry(
                    "tarifas",
                    """
                    cotizarComision aceptarCotizacion emitirFactura solicitarDevolucionDeComision
                    rechazarDevolucionDeComision ponerTarifarioVigente cerrarLiquidacion crearSegmento
                    proponerTarifario publicarPropuestaDeTarifario devolverPropuestaDeTarifario
                    proponerVersionDeParametro aprobarVersionDeParametro rechazarVersionDeParametro resolverPrecio
                    pedirCotizacionManual autorizarCotizacionManual rechazarCotizacionManual
                    pedirAnulacionDeFactura aprobarAnulacionDeFactura rechazarAnulacionDeFactura
                    """));

    static final Set<String> NO_SACAN_PLATA = SIN_SALIDA.entrySet().stream()
            .flatMap(servicio -> palabras(servicio.getValue()).stream().map(op -> servicio.getKey() + "/" + op))
            .collect(Collectors.toUnmodifiableSet());

    private static Set<String> palabras(String texto) {
        return Arrays.stream(texto.strip().split("\\s+")).collect(Collectors.toUnmodifiableSet());
    }
}
