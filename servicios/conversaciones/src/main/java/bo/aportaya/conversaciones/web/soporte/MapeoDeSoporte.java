package bo.aportaya.conversaciones.web.soporte;

import bo.aportaya.conversaciones.aplicacion.soporte.CU161RespuestasGuardadas;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte;
import bo.aportaya.conversaciones.web.chat.MapeoDeChat;
import bo.aportaya.conversaciones.web.generado.modelo.AdjuntoDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.AtencionDeSoporte;
import bo.aportaya.conversaciones.web.generado.modelo.CategoriaDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.EncuestaDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.EstadoDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.EventoDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.LadoDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.ListaDeOperadores;
import bo.aportaya.conversaciones.web.generado.modelo.ListaDeRespuestas;
import bo.aportaya.conversaciones.web.generado.modelo.MensajeDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.NotaDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.OperadorDeSoporte;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeBandeja;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeHistorial;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeMensajesDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeNotas;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeTickets;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeVersiones;
import bo.aportaya.conversaciones.web.generado.modelo.PrioridadDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.ReclamoDeEntrega;
import bo.aportaya.conversaciones.web.generado.modelo.ReferenciaDeTicket;
import bo.aportaya.conversaciones.web.generado.modelo.ResolucionDeEntrega;
import bo.aportaya.conversaciones.web.generado.modelo.RespuestaGuardada;
import bo.aportaya.conversaciones.web.generado.modelo.Ticket;
import bo.aportaya.conversaciones.web.generado.modelo.TicketEnAtencion;
import bo.aportaya.conversaciones.web.generado.modelo.VersionDeRespuesta;
import java.time.DayOfWeek;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

/** Traduce las vistas de soporte al contrato 0.2.0. No decide nada: lo que la persona no ve ya no viene en su vista. */
public final class MapeoDeSoporte {

    private MapeoDeSoporte() {}

    public static Ticket ticket(VistasDeSoporte.VistaTicket v) {
        var t = new Ticket();
        t.setTicketId(v.id());
        t.setCodigo(v.codigo());
        t.setCategoria(CategoriaDeTicket.fromValue(v.categoria()));
        t.setAsunto(v.asunto());
        t.setEstado(EstadoDeTicket.fromValue(v.estado()));
        t.setReferencia(referencia(v.referencia()));
        t.setUltimaSecuencia(v.ultimaSecuencia());
        t.setNoLeidos(v.noLeidos());
        t.setAbiertoEn(v.abiertoEn());
        t.setUltimoMovimientoEn(v.ultimoMovimientoEn());
        t.setResueltoEn(v.resueltoEn());
        t.setCerradoEn(v.cerradoEn());
        t.setReclamoDeEntrega(reclamo(v.reclamo()));
        t.setEncuesta(encuesta(v.encuesta()));
        t.setSePuedeCalificar(v.sePuedeCalificar());
        return t;
    }

    public static PaginaDeTickets tickets(VistasDeSoporte.Pagina<VistasDeSoporte.VistaTicket> p) {
        var salida = new PaginaDeTickets();
        salida.setElementos(p.elementos().stream().map(MapeoDeSoporte::ticket).toList());
        salida.setProximoCursor(p.proximoCursor());
        return salida;
    }

    public static TicketEnAtencion enAtencion(VistasDeSoporte.VistaEnAtencion v) {
        var c = v.comun();
        var t = new TicketEnAtencion();
        t.setTicketId(c.id());
        t.setCodigo(c.codigo());
        t.setPersonaId(v.personaId());
        t.setCategoria(CategoriaDeTicket.fromValue(c.categoria()));
        t.setAsunto(c.asunto());
        t.setPrioridad(PrioridadDeTicket.fromValue(v.prioridad()));
        t.setEstado(EstadoDeTicket.fromValue(c.estado()));
        t.setAsignadoAMi(v.operador() != null && v.operador().soyYo());
        t.setOperador(v.operador() == null ? null : operador(v.operador()));
        t.setReferencia(referencia(c.referencia()));
        t.setUltimaSecuencia(c.ultimaSecuencia());
        t.setVersion(v.version());
        t.setNoLeidos(c.noLeidos());
        t.setAbiertoEn(c.abiertoEn());
        t.setUltimoMovimientoEn(c.ultimoMovimientoEn());
        t.setVencePrimeraRespuestaEn(v.vencePrimeraRespuestaEn());
        t.setPrimeraRespuestaEn(v.primeraRespuestaEn());
        t.setVenceResolucionEn(v.venceResolucionEn());
        t.setProximoVencimientoEn(v.proximoVencimientoEn());
        t.setVencido(v.vencido());
        t.setCuentaSuspendida(v.cuentaSuspendida());
        t.setReferenciaVerificada(v.referenciaVerificada());
        t.setResueltoEn(c.resueltoEn());
        t.setCerradoEn(c.cerradoEn());
        t.setReclamoDeEntrega(reclamo(c.reclamo()));
        t.setEncuesta(encuesta(c.encuesta()));
        return t;
    }

    private static EncuestaDeTicket encuesta(VistasDeSoporte.VistaEncuesta v) {
        if (v == null) {
            return null;
        }
        var e = new EncuestaDeTicket();
        e.setPuntaje(v.puntaje());
        e.setComentario(v.comentario());
        e.setCreadaEn(v.creadaEn());
        return e;
    }

    public static RespuestaGuardada respuesta(VistasDeSoporte.VistaRespuesta v) {
        var r = new RespuestaGuardada();
        r.setRespuestaId(v.id());
        r.setTitulo(v.titulo());
        r.setTexto(v.texto());
        r.setCategoria(v.categoria() == null ? null : CategoriaDeTicket.fromValue(v.categoria()));
        r.setVersion(v.version());
        r.setActualizadaPor(operador(v.autor()));
        r.setActualizadaEn(v.actualizadaEn());
        return r;
    }

    public static ListaDeRespuestas respuestas(List<VistasDeSoporte.VistaRespuesta> v) {
        var salida = new ListaDeRespuestas();
        salida.setElementos(v.stream().map(MapeoDeSoporte::respuesta).toList());
        return salida;
    }

    public static PaginaDeVersiones versiones(CU161RespuestasGuardadas.PaginaDeVersiones p) {
        var salida = new PaginaDeVersiones();
        salida.setElementos(p.elementos().stream().map(MapeoDeSoporte::version).toList());
        salida.setHayMas(p.hayMas());
        return salida;
    }

    private static VersionDeRespuesta version(VistasDeSoporte.VistaVersion v) {
        var r = new VersionDeRespuesta();
        r.setVersion(v.version());
        r.setTitulo(v.titulo());
        r.setTexto(v.texto());
        r.setCategoria(v.categoria() == null ? null : CategoriaDeTicket.fromValue(v.categoria()));
        r.setActiva(v.activa());
        r.setAutor(operador(v.autor()));
        r.setOcurridoEn(v.ocurridoEn());
        return r;
    }

    private static ReclamoDeEntrega reclamo(VistasDeSoporte.VistaReclamo v) {
        if (v == null) {
            return null;
        }
        var r = new ReclamoDeEntrega();
        r.setReclamoId(v.id());
        r.setSocioId(v.socioId());
        r.setMotivo(v.motivo());
        r.setMonto(v.monto());
        r.setMoneda(v.moneda());
        r.setEstado(ReclamoDeEntrega.EstadoEnum.fromValue(v.estado()));
        r.setVenceRespuestaEn(v.venceRespuestaEn());
        r.setRespondidoEn(v.respondidoEn());
        r.setResolucion(v.resolucion() == null ? null : ResolucionDeEntrega.fromValue(v.resolucion()));
        r.setTerminadoEn(v.terminadoEn());
        return r;
    }

    public static PaginaDeBandeja bandeja(VistasDeSoporte.Pagina<VistasDeSoporte.VistaEnAtencion> p) {
        var salida = new PaginaDeBandeja();
        salida.setElementos(
                p.elementos().stream().map(MapeoDeSoporte::enAtencion).toList());
        salida.setProximoCursor(p.proximoCursor());
        return salida;
    }

    public static MensajeDeTicket mensaje(VistasDeSoporte.VistaMensaje v) {
        var m = new MensajeDeTicket();
        m.setMensajeId(v.id());
        m.setTicketId(v.ticketId());
        m.setSecuencia(v.secuencia());
        m.setLado(LadoDeTicket.fromValue(v.lado()));
        m.setEsMio(v.esMio());
        m.setIdCliente(v.idCliente());
        m.setTexto(v.texto());
        m.setAdjunto(v.adjunto() == null ? null : adjunto(v.adjunto()));
        m.setEnviadoEn(v.enviadoEn());
        return m;
    }

    public static PaginaDeMensajesDeTicket mensajes(VistasDeSoporte.PaginaDeMensajes p) {
        var salida = new PaginaDeMensajesDeTicket();
        salida.setElementos(p.elementos().stream().map(MapeoDeSoporte::mensaje).toList());
        salida.setHayAnteriores(p.hayAnteriores());
        salida.setHayPosteriores(p.hayPosteriores());
        return salida;
    }

    public static AdjuntoDeTicket adjunto(VistasDeSoporte.VistaAdjunto v) {
        var a = new AdjuntoDeTicket();
        a.setAdjuntoId(v.id());
        a.setTipoDetectado(AdjuntoDeTicket.TipoDetectadoEnum.fromValue(v.tipoDetectado()));
        a.setBytes(v.bytes());
        return a;
    }

    /** Sin cache en ningun lado y sin que el navegador adivine otro tipo: es una foto de una persona. */
    public static ResponseEntity<Resource> foto(VistasDeSoporte.FotoDelTicket f) {
        return MapeoDeChat.binario(f.datos(), f.bytes(), f.tipo());
    }

    public static NotaDeTicket nota(VistasDeSoporte.VistaNota v) {
        var n = new NotaDeTicket();
        n.setNotaId(v.id());
        n.setTexto(v.texto());
        n.setAutor(operador(v.autor()));
        n.setEsMia(v.autor().soyYo());
        n.setCreadaEn(v.creadaEn());
        return n;
    }

    public static PaginaDeNotas notas(VistasDeSoporte.Pagina<VistasDeSoporte.VistaNota> p) {
        var salida = new PaginaDeNotas();
        salida.setElementos(p.elementos().stream().map(MapeoDeSoporte::nota).toList());
        salida.setProximoCursor(p.proximoCursor());
        return salida;
    }

    public static PaginaDeHistorial historial(VistasDeSoporte.Pagina<VistasDeSoporte.VistaEvento> p) {
        var salida = new PaginaDeHistorial();
        salida.setElementos(p.elementos().stream().map(MapeoDeSoporte::evento).toList());
        salida.setProximoCursor(p.proximoCursor());
        return salida;
    }

    public static OperadorDeSoporte operador(VistasDeSoporte.VistaOperador v) {
        var o = new OperadorDeSoporte();
        o.setOperadorId(v.id());
        o.setAlias(v.alias());
        o.setSoyYo(v.soyYo());
        return o;
    }

    public static ListaDeOperadores operadores(List<VistasDeSoporte.VistaOperador> lista) {
        var salida = new ListaDeOperadores();
        salida.setElementos(lista.stream().map(MapeoDeSoporte::operador).toList());
        return salida;
    }

    public static AtencionDeSoporte atencion(VistasDeSoporte.Atencion a) {
        var salida = new AtencionDeSoporte();
        salida.setDias(a.dias().stream().map(MapeoDeSoporte::dia).toList());
        salida.setDesde(a.desde().toString());
        salida.setHasta(a.hasta().toString());
        salida.setZonaHoraria(a.zona());
        salida.setAbiertoAhora(a.abiertoAhora());
        salida.setPrimeraRespuestaMinutos(a.primeraRespuestaMinutos());
        return salida;
    }

    private static EventoDeTicket evento(VistasDeSoporte.VistaEvento v) {
        var e = new EventoDeTicket();
        e.setVersion(v.version());
        e.setTipo(EventoDeTicket.TipoEnum.fromValue(v.tipo()));
        e.setActor(v.actor() == null ? null : operador(v.actor()));
        e.setPorLaPersona(v.porLaPersona());
        e.setDe(v.de());
        e.setA(v.a());
        e.setMotivo(v.motivo());
        e.setOcurridoEn(v.ocurridoEn());
        return e;
    }

    private static ReferenciaDeTicket referencia(VistasDeSoporte.Referencia r) {
        if (r == null) {
            return null;
        }
        var salida = new ReferenciaDeTicket();
        salida.setTipo(ReferenciaDeTicket.TipoEnum.fromValue(r.tipo()));
        salida.setId(r.id());
        return salida;
    }

    private static AtencionDeSoporte.DiasEnum dia(DayOfWeek d) {
        return switch (d) {
            case MONDAY -> AtencionDeSoporte.DiasEnum.LUNES;
            case TUESDAY -> AtencionDeSoporte.DiasEnum.MARTES;
            case WEDNESDAY -> AtencionDeSoporte.DiasEnum.MIERCOLES;
            case THURSDAY -> AtencionDeSoporte.DiasEnum.JUEVES;
            case FRIDAY -> AtencionDeSoporte.DiasEnum.VIERNES;
            case SATURDAY -> AtencionDeSoporte.DiasEnum.SABADO;
            case SUNDAY -> AtencionDeSoporte.DiasEnum.DOMINGO;
        };
    }
}
