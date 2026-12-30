package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161Atender;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161Bandeja;
import bo.aportaya.conversaciones.aplicacion.soporte.CU162ConfirmarReclamoDeEntrega;
import bo.aportaya.conversaciones.aplicacion.soporte.CU162ResolverReclamoDeEntrega;
import bo.aportaya.conversaciones.aplicacion.soporte.TitularDelTicket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.dominio.soporte.FiltroDeBandeja;
import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import bo.aportaya.conversaciones.web.generado.modelo.AdjuntoDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.AsignacionDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.BoletoDeTiempoReal;
import bo.aportaya.conversaciones.web.generado.modelo.CategoriaDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.ConsultarTitularDelTicket200Response;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaConfirmacionDeEntrega;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaEstado;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaLectura;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaMensajeDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaNota;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaOperador;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaPrioridad;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaReasignacion;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaResolucionDeEntrega;
import bo.aportaya.conversaciones.web.generado.modelo.EstadoDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.ListaDeOperadores;
import bo.aportaya.conversaciones.web.generado.modelo.MensajeDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.NotaDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.OperadorDeSoporte;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeBandeja;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeHistorial;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeMensajesDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeNotas;
import bo.aportaya.conversaciones.web.generado.modelo.PrioridadDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.TicketEnAtencion;
import bo.aportaya.conversaciones.web.soporte.MapeoDeSoporte;
import bo.aportaya.conversaciones.web.soporte.RespuestasDelTicket;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * CU-161 · la atencion en el backoffice. Exigen TICKET_ATENDER (quien confirma un reclamo lee la ficha), en cada pedido: quitarle el permiso a un operador
 * le cierra la bandeja aunque tenga el socket abierto. Su propio ticket responde 404 (R-TKT-04).
 */
abstract class RutasDeAtencion extends RutasDeSoporte {

    private ObjectProvider<CU161Bandeja> bandeja;
    private ObjectProvider<CU161Atender> atender;
    private ObjectProvider<CU162ResolverReclamoDeEntrega> resolver;
    private RespuestasDelTicket hilo;

    @Autowired
    private ObjectProvider<CU162ConfirmarReclamoDeEntrega> confirmar;

    @Autowired
    private ObjectProvider<TitularDelTicket> titulares;

    // Lectura entre servicios, solo con identidad de SERVICIO (regla 98.6): ninguna persona la abre.
    @Override
    @Permiso("SERVICIO_APORTES")
    public ResponseEntity<ConsultarTitularDelTicket200Response> consultarTitularDelTicket(
            UUID ticketId, UUID usuarioId) {
        Traza.marcarCasoDeUso("CU-19", ticketId.toString());
        return ResponseEntity.ok(new ConsultarTitularDelTicket200Response()
                .propio(titulares.getObject().esDe(ticketId, usuarioId, sesion().actual())));
    }

    @Autowired
    void conAtencion(
            ObjectProvider<CU161Bandeja> bandeja,
            ObjectProvider<CU161Atender> atender,
            ObjectProvider<CU162ResolverReclamoDeEntrega> resolver,
            ObjectProvider<CU160Conversar> conversar,
            ObjectProvider<AdjuntosDelTicket> adjuntos,
            ObjectProvider<CU153EmitirBoleto> boletos) {
        this.bandeja = bandeja;
        this.atender = atender;
        this.resolver = resolver;
        this.hilo =
                new RespuestasDelTicket(conversar, adjuntos, boletos, this::sesion, RutasDeMensajes::ipDeLaPeticion);
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<PaginaDeBandeja> listarBandejaDeSoporte(
            List<EstadoDeTicket> estados,
            PrioridadDeTicket prioridad,
            CategoriaDeTicket categoria,
            AsignacionDeTicket asignacion,
            Boolean soloVencidos,
            Integer limite,
            String cursor) {
        Traza.marcarCasoDeUso("CU-161", "bandeja");
        var filtro = new FiltroDeBandeja(
                estados == null
                        ? null
                        : estados.stream()
                                .filter(Objects::nonNull)
                                .map(EstadoDeTicket::getValue)
                                .sorted()
                                .toList(),
                prioridad == null ? null : prioridad.getValue(),
                categoria == null ? null : categoria.getValue(),
                asignacion == null ? "TODOS" : asignacion.getValue(),
                Boolean.TRUE.equals(soloVencidos));
        return ResponseEntity.ok(
                MapeoDeSoporte.bandeja(bandeja.getObject().listar(filtro, limite, cursor, sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    @PermisoAlternativo("RECLAMO_DE_ENTREGA_CONFIRMAR")
    public ResponseEntity<TicketEnAtencion> verTicketEnAtencion(UUID ticketId) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        soloConReclamo(ticketId);
        return ResponseEntity.ok(
                MapeoDeSoporte.enAtencion(bandeja.getObject().ver(ticketId, ipDeLaPeticion(), sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    @PermisoAlternativo("RECLAMO_DE_ENTREGA_CONFIRMAR")
    public ResponseEntity<PaginaDeMensajesDeTicket> listarMensajesEnAtencion(
            UUID ticketId, Long antesDeSecuencia, Long despuesDeSecuencia, Integer limite) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        soloConReclamo(ticketId);
        return hilo.mensajes(ticketId, Lado.SOPORTE, antesDeSecuencia, despuesDeSecuencia, limite);
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<MensajeDeTicket> responderTicket(UUID ticketId, EntradaMensajeDeTicket e) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        return hilo.escribir(ticketId, Lado.SOPORTE, e);
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<AdjuntoDeTicket> subirAdjuntoEnAtencion(UUID ticketId, MultipartFile archivo) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        return hilo.subir(ticketId, Lado.SOPORTE, archivo);
    }

    @Override
    @Permiso("TICKET_ATENDER")
    @PermisoAlternativo("RECLAMO_DE_ENTREGA_CONFIRMAR")
    public ResponseEntity<Resource> verAdjuntoEnAtencion(UUID ticketId, UUID adjuntoId) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        soloConReclamo(ticketId);
        return hilo.verAdjunto(ticketId, adjuntoId, Lado.SOPORTE);
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<Void> marcarLeidoEnAtencion(UUID ticketId, EntradaLectura e) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        return hilo.leer(ticketId, Lado.SOPORTE, e);
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<TicketEnAtencion> tomarTicket(UUID ticketId) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        return ResponseEntity.ok(MapeoDeSoporte.enAtencion(atender.getObject().tomar(ticketId, sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<TicketEnAtencion> reasignarTicket(UUID ticketId, EntradaReasignacion e) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        return ResponseEntity.ok(MapeoDeSoporte.enAtencion(
                atender.getObject().reasignar(ticketId, e.getOperadorId(), e.getMotivo(), sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<TicketEnAtencion> cambiarPrioridadDeTicket(UUID ticketId, EntradaPrioridad e) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        return ResponseEntity.ok(MapeoDeSoporte.enAtencion(atender.getObject()
                .priorizar(ticketId, e.getPrioridad().getValue(), e.getMotivo(), sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<TicketEnAtencion> cambiarEstadoDeTicket(UUID ticketId, EntradaEstado e) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        return ResponseEntity.ok(MapeoDeSoporte.enAtencion(atender.getObject()
                .cambiarEstado(ticketId, e.getEstado().getValue(), e.getMensaje(), sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<TicketEnAtencion> resolverReclamoDeEntrega(UUID ticketId, EntradaResolucionDeEntrega e) {
        Traza.marcarCasoDeUso("CU-162", ticketId.toString());
        var salida = CU162ResolverReclamoDeEntrega.Resolucion.valueOf(
                e.getResolucion().getValue());
        return ResponseEntity.ok(MapeoDeSoporte.enAtencion(
                resolver.getObject().proponer(ticketId, salida, e.getMotivo(), sesion().actual())));
    }

    // Confirmar libera o paga dinero: permiso propio, que no abre ninguna otra autorizacion.
    @Override
    @Permiso("RECLAMO_DE_ENTREGA_CONFIRMAR")
    public ResponseEntity<TicketEnAtencion> confirmarResolucionDeEntrega(
            UUID ticketId, EntradaConfirmacionDeEntrega e) {
        Traza.marcarCasoDeUso("CU-162", ticketId.toString());
        var resolucion = CU162ResolverReclamoDeEntrega.Resolucion.valueOf(
                e.getResolucion().getValue());
        var v = e.getDecision() == EntradaConfirmacionDeEntrega.DecisionEnum.CONFIRMAR
                ? confirmar.getObject().confirmar(ticketId, resolucion, e.getEvidenciaMfa(), sesion().actual())
                : confirmar
                        .getObject()
                        .rechazar(ticketId, e.getMotivo() == null ? "" : e.getMotivo(), sesion().actual());
        return ResponseEntity.ok(MapeoDeSoporte.enAtencion(v));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    @PermisoAlternativo("RECLAMO_DE_ENTREGA_CONFIRMAR")
    public ResponseEntity<PaginaDeNotas> listarNotasDeTicket(UUID ticketId, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        soloConReclamo(ticketId);
        return ResponseEntity.ok(MapeoDeSoporte.notas(
                bandeja.getObject().notas(ticketId, limite, cursor, ipDeLaPeticion(), sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<NotaDeTicket> anotarTicket(UUID ticketId, EntradaNota e) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        var v = atender.getObject().anotar(ticketId, e.getIdCliente(), e.getTexto(), sesion().actual());
        return ResponseEntity.status(v.repetida() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(MapeoDeSoporte.nota(v));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    @PermisoAlternativo("RECLAMO_DE_ENTREGA_CONFIRMAR")
    public ResponseEntity<PaginaDeHistorial> listarHistorialDeTicket(UUID ticketId, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-161", ticketId.toString());
        soloConReclamo(ticketId);
        return ResponseEntity.ok(MapeoDeSoporte.historial(
                bandeja.getObject().historial(ticketId, limite, cursor, ipDeLaPeticion(), sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<ListaDeOperadores> listarOperadoresDeSoporte() {
        Traza.marcarCasoDeUso("CU-161", "operadores");
        return ResponseEntity.ok(MapeoDeSoporte.operadores(bandeja.getObject().companeros(sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<OperadorDeSoporte> presentarmeComoOperador(EntradaOperador e) {
        Traza.marcarCasoDeUso("CU-161", "presentarme");
        return ResponseEntity.ok(
                MapeoDeSoporte.operador(atender.getObject().presentarse(e.getAlias(), sesion().actual())));
    }

    @Override
    @Permiso("TICKET_ATENDER")
    public ResponseEntity<BoletoDeTiempoReal> emitirBoletoDeAtencion() {
        Traza.marcarCasoDeUso("CU-161", "boleto");
        return hilo.boleto(AmbitoDeBoleto.SOPORTE_OPERADOR);
    }

    /** Quien solo confirma reclamos lee la ficha de los tickets que tienen uno: los demas, 404. */
    private void soloConReclamo(UUID ticketId) {
        var ctx = sesion().actual();
        if (!"TICKET_ATENDER".equals(ctx.rol()) && !sesion().permisos().contains("TICKET_ATENDER")) {
            confirmar.getObject().exigirReclamo(ticketId, ctx);
        }
    }
}
