package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.aplicacion.chat.AccesoPorBase.Participacion;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaAdjunto;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaConversacion;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaMensaje;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaPreferencias;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaReaccion;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.AdjuntoDelChat;
import bo.aportaya.conversaciones.dominio.chat.MensajeDelChat;
import bo.aportaya.conversaciones.dominio.chat.Silencio;
import bo.aportaya.conversaciones.dominio.puertos.NombresVisibles;
import bo.aportaya.conversaciones.infraestructura.chat.AdjuntoRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.ParticipanteRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.ReaccionRepositorio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Arma lo que ve quien pregunta: el visto es reciproco (C3), el entregado y el idCliente solo en los propios, y un
 * mensaje borrado, retirado o purgado viaja sin contenido ni adjunto.
 */
@Component
public class ArmadoDeVistas {

    private final MensajeRepositorio mensajes;
    private final ReaccionRepositorio reacciones;
    private final AdjuntoRepositorio adjuntos;
    private final ParticipanteRepositorio participantes;
    private final NombresVisibles nombres;

    public ArmadoDeVistas(
            MensajeRepositorio mensajes,
            ReaccionRepositorio reacciones,
            AdjuntoRepositorio adjuntos,
            ParticipanteRepositorio participantes,
            NombresVisibles nombres) {
        this.mensajes = mensajes;
        this.reacciones = reacciones;
        this.adjuntos = adjuntos;
        this.participantes = participantes;
        this.nombres = nombres;
    }

    public List<VistaMensaje> mensajes(DSLContext dsl, Participacion p, UUID actor, List<MensajeDelChat> lista) {
        var ids = lista.stream().map(MensajeDelChat::id).toList();
        var conteos = reacciones.deMensajes(dsl, ids, actor);
        var deMensaje = adjuntos.deMensajes(dsl, ids);
        var lectura = participantes.lecturaDelOtroLado(dsl, p.conversacion().id(), p.lado());
        return lista.stream()
                .map(m -> vista(m, p.lado(), actor, conteos, deMensaje, lectura, false))
                .toList();
    }

    public VistaMensaje mensaje(DSLContext dsl, Participacion p, UUID actor, MensajeDelChat m, boolean repetido) {
        var lectura = participantes.lecturaDelOtroLado(dsl, p.conversacion().id(), p.lado());
        return vista(
                m,
                p.lado(),
                actor,
                reacciones.deMensajes(dsl, List.of(m.id()), actor),
                adjuntos.deMensajes(dsl, List.of(m.id())),
                lectura,
                repetido);
    }

    /**
     * Lo que ve el moderador (CU-158): nadie es «mio», sin entregado ni visto, y el contenido solo si el contrato lo
     * deja viajar (VISIBLE o EN_REVISION). Nunca datos de contacto.
     */
    public List<VistaMensaje> paraModerar(DSLContext dsl, UUID moderador, List<MensajeDelChat> lista) {
        var ids = lista.stream().map(MensajeDelChat::id).toList();
        var conteos = reacciones.deMensajes(dsl, ids, moderador);
        var deMensaje = adjuntos.deMensajes(dsl, ids);
        var sinLectura = new ParticipanteRepositorio.Lectura(0, 0, true);
        return lista.stream()
                .map(m -> vista(m, m.lado().otro(), moderador, conteos, deMensaje, sinLectura, false))
                .toList();
    }

    public VistaConversacion conversacion(
            DSLContext dsl, Participacion p, UUID actor, String logo, OffsetDateTime ahora, boolean creada) {
        var c = p.conversacion();
        var fila = participantes.ver(dsl, c.id(), actor);
        var preferencias = new VistaPreferencias(
                Silencio.deLaFila(
                        fila.map(ParticipanteRepositorio.Participacion::silenciadaHasta)
                                .orElse(null),
                        ahora),
                fila.map(ParticipanteRepositorio.Participacion::silenciadaHasta)
                        .filter(h -> h.isAfter(ahora))
                        .orElse(null),
                fila.map(ParticipanteRepositorio.Participacion::vistoDesactivado)
                        .orElse(false));
        var ultimo = mensajes.pagina(dsl, c.id(), actor, null, null, 1).stream()
                .findFirst()
                .map(m -> mensaje(dsl, p, actor, m, false))
                .orElse(null);
        return new VistaConversacion(
                c.id(),
                c.socioId(),
                c.nombreSocio(),
                logo,
                nombres.nombreVisible(c.clienteId()),
                c.publicacionOrigenId(),
                p.lado(),
                c.estado(),
                c.bloqueadaPor(p.lado()),
                c.bloqueadaPor(p.lado().otro()),
                preferencias,
                p.lado() == Lado.SOCIO ? c.carpetaId() : null,
                c.ultimaSecuencia(),
                c.ultimaVersion(),
                participantes.noLeidos(dsl, c.id(), actor, p.lado()),
                ultimo,
                c.ultimoMensajeEn(),
                c.creadaEn(),
                creada);
    }

    private static VistaMensaje vista(
            MensajeDelChat m,
            Lado miLado,
            UUID actor,
            Map<UUID, List<ReaccionRepositorio.Conteo>> conteos,
            Map<UUID, AdjuntoDelChat> deMensaje,
            ParticipanteRepositorio.Lectura lectura,
            boolean repetido) {
        boolean mio = m.autorId().equals(actor);
        boolean contenido = m.conContenido();
        var a = contenido ? deMensaje.get(m.id()) : null;
        var adjunto = a == null
                ? null
                : new VistaAdjunto(
                        a.id(), a.tipoDetectado(), a.bytes(), a.duracionMs(), a.ancho(), a.alto(), a.estado());
        boolean propioDelLado = m.lado() == miLado;
        return new VistaMensaje(
                m.id(),
                m.conversacionId(),
                m.secuencia(),
                m.version(),
                mio ? m.idCliente() : null,
                m.lado(),
                mio,
                m.tipo(),
                contenido ? m.texto() : null,
                adjunto,
                contenido ? m.latitud() : null,
                contenido ? m.longitud() : null,
                contenido ? m.etiquetaUbicacion() : null,
                m.estadoVisible(),
                propioDelLado ? lectura.entregadaPorElOtro() >= m.secuencia() : null,
                propioDelLado ? !lectura.vistoApagado() && lectura.leidaPorElOtro() >= m.secuencia() : null,
                conteos.getOrDefault(m.id(), List.of()).stream()
                        .map(c -> new VistaReaccion(c.reaccion(), c.cantidad(), c.mia()))
                        .toList(),
                m.enviadoEn(),
                repetido);
    }
}
