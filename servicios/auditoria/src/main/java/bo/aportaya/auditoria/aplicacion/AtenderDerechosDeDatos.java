package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.RespuestaFija;
import bo.aportaya.auditoria.dominio.RetencionLegal;
import bo.aportaya.auditoria.dominio.SolicitudDeDatos;
import bo.aportaya.auditoria.dominio.TipoDeSolicitud;
import bo.aportaya.auditoria.infraestructura.AnonimizacionRepositorio;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.PoliticaRetencionRepositorio;
import bo.aportaya.auditoria.infraestructura.SolicitudDatosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.exception.DataAccessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-07 · la cola de Cumplimiento: ver, contestar y, para un borrado, proponerlo y que lo confirme otra persona (R-SEG-23).
 *
 * <p>Confirmar un borrado deja el plan listo y la solicitud **en proceso**. Se da por cumplida recien con la constancia de que se
 * ejecuto, y eso lo exige la base. La segunda firma nace apagada
 * ({@code BORRADO_DE_DATOS_HABILITADO}) hasta que la ejecucion del borrado exista. Lo que la ley obliga a conservar no entra al plan (R-SEG-06).
 */
@Service
public class AtenderDerechosDeDatos {

    static final CodigoError RETENCION_VIGENTE = CodigoError.de(7, 3);
    static final CodigoError NO_RESOLUBLE = CodigoError.de(7, 5);
    static final CodigoError MISMA_PERSONA = CodigoError.de(7, 6);
    static final CodigoError RESPUESTA_NO_CORRESPONDE = CodigoError.de(7, 7);
    static final CodigoError BORRADO_APAGADO = CodigoError.de(7, 8);
    static final CodigoError YA_TIENE_BORRADO = CodigoError.de(7, 9);

    private final Datos datos;
    private final SolicitudDatosRepositorio solicitudes;
    private final PoliticaRetencionRepositorio politicas;
    private final AnonimizacionRepositorio anonimizaciones;
    private final BitacoraRepositorio bitacora;
    private final Outbox outbox;
    private final Reloj reloj;
    private final boolean borradoHabilitado;

    public AtenderDerechosDeDatos(
            Datos datos,
            SolicitudDatosRepositorio solicitudes,
            PoliticaRetencionRepositorio politicas,
            AnonimizacionRepositorio anonimizaciones,
            BitacoraRepositorio bitacora,
            Outbox outbox,
            Reloj reloj,
            @Value("${auditoria.derechos.borrado-habilitado}") boolean borradoHabilitado) {
        this.datos = datos;
        this.solicitudes = solicitudes;
        this.politicas = politicas;
        this.anonimizaciones = anonimizaciones;
        this.bitacora = bitacora;
        this.borradoHabilitado = borradoHabilitado;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** Sin lo que escribio la persona ni quien es: para eso hay que abrir la solicitud, y eso deja rastro. */
    @Transactional(readOnly = true)
    public Pagina cola(boolean abiertas, Optional<Cursor> desde, int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var items = solicitudes.cola(
                    dsl,
                    abiertas,
                    desde.map(Cursor::limite).orElse(null),
                    desde.map(Cursor::id).orElse(null),
                    limite);
            return new Pagina(
                    items,
                    items.size() == limite
                            ? Optional.of(new Cursor(
                                    items.getLast().limite(), items.getLast().id()))
                            : Optional.empty());
        });
    }

    @Transactional
    public Detalle abrir(UUID id, ContextoSesion ctx, String ipOrigen) {
        return datos.conContexto(ctx, dsl -> {
            var s = solicitudes.ver(dsl, id).orElseThrow(AtenderDerechosDeDatos::noResoluble);
            RastroDeLectura.registrar(
                    dsl,
                    ctx.usuarioId(),
                    s.titularId(),
                    "FICHA_PARTICIPANTE",
                    "CU-07: atender un derecho sobre datos personales",
                    ipOrigen,
                    ahora());
            boolean esPropia = s.titularId().equals(ctx.usuarioId());
            return new Detalle(
                    s,
                    esPropia,
                    s.borrado()
                            .map(b -> b.propuestoPor().equals(ctx.usuarioId()))
                            .orElse(false),
                    s.esBorrado() && !esPropia
                            ? s.ultimaActividad()
                                    .map(d -> repartir(dsl, d))
                                    .map(RetencionLegal.Desenlace::retenidasPorLey)
                                    .orElse(List.of())
                            : List.of(),
                    borradoHabilitado);
        });
    }

    /**
     * Contesta y cierra. Lo que lee la persona es un texto fijo que se elige ({@link RespuestaFija}); la nota queda adentro. Un borrado
     * solo se puede rechazar por aca: cumplirlo exige las dos firmas y su constancia.
     */
    @Transactional
    public SolicitudDeDatos responder(
            UUID id, RespuestaFija respuesta, Optional<String> notaInterna, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var s = abierta(dsl, id, ctx);
            var tipo = TipoDeSolicitud.valueOf(s.tipo());
            if (!respuesta.sirvePara(tipo) || s.borrado().isPresent()) {
                throw new ErrorDeNegocio(
                        RESPUESTA_NO_CORRESPONDE,
                        s.esBorrado()
                                ? "Un pedido de borrar los datos se cumple con dos firmas y la constancia de que se hizo."
                                : "Esa respuesta no corresponde a lo que pidio.");
            }
            exigir(solicitudes.cerrar(
                    dsl,
                    id,
                    respuesta,
                    respuesta.para(tipo),
                    notaInterna.map(String::strip).filter(n -> !n.isEmpty()),
                    ctx.usuarioId(),
                    ahora()));
            return solicitudes.ver(dsl, id).orElseThrow();
        });
    }

    @Transactional
    public SolicitudDeDatos proponerBorrado(UUID id, LocalDate ultimaActividad, String motivo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var s = abierta(dsl, id, ctx);
            if (!s.esBorrado() || ultimaActividad.isAfter(hoy())) {
                throw new ErrorDeNegocio(
                        RESPUESTA_NO_CORRESPONDE, "Ese pedido no es de borrar datos, o la fecha todavia no llego.");
            }
            exigir(solicitudes.proponerBorrado(dsl, id, ultimaActividad, motivo.strip(), ctx.usuarioId(), ahora()));
            return solicitudes.ver(dsl, id).orElseThrow();
        });
    }

    /** La segunda firma: deja el plan listo. La solicitud sigue en proceso hasta que conste que se ejecuto. */
    @Transactional
    public SolicitudDeDatos confirmarBorrado(UUID id, ContextoSesion ctx) {
        if (!borradoHabilitado) {
            throw new ErrorDeNegocio(
                    BORRADO_APAGADO,
                    "Todavia no se puede aprobar un borrado. El pedido queda abierto: se puede contestar o rechazar.");
        }
        return datos.conContexto(ctx, dsl -> {
            var s = conPropuestaAjena(dsl, id, ctx);
            var desenlace = repartir(dsl, s.ultimaActividad().orElseThrow());
            exigir(solicitudes.confirmarBorrado(dsl, id, ctx.usuarioId(), ahora()));
            UUID procesoId = planificar(dsl, s, desenlace);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "auditoria.anonimizacion_planificada",
                            "solicitud_datos_personales",
                            procesoId,
                            Map.of("usuarioId", s.titularId().toString(), "derecho", s.tipo()),
                            UUID.fromString(ctx.traza().id())));
            return solicitudes.ver(dsl, id).orElseThrow();
        });
    }

    @Transactional
    public SolicitudDeDatos descartarBorrado(UUID id, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var propuesta = conPropuestaAjena(dsl, id, ctx).borrado().orElseThrow();
            exigir(solicitudes.descartarBorrado(dsl, id));
            RastroDeDerechos.descarte(bitacora, dsl, id, propuesta.propuestoPor(), ctx, ahora());
            return solicitudes.ver(dsl, id).orElseThrow();
        });
    }

    /** Quien propuso el borrado, para que la capa web compare las dos firmas ({@code CuatroOjos}). */
    @Transactional(readOnly = true)
    public UUID propuestoPor(UUID id, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> solicitudes
                .ver(dsl, id)
                .flatMap(SolicitudDeDatos::borrado)
                .orElseThrow(AtenderDerechosDeDatos::noResoluble)
                .propuestoPor());
    }

    private SolicitudDeDatos abierta(DSLContext dsl, UUID id, ContextoSesion ctx) {
        var s = solicitudes
                .ver(dsl, id)
                .filter(SolicitudDeDatos::abierta)
                .orElseThrow(AtenderDerechosDeDatos::noResoluble);
        if (ctx.esSistema() || s.titularId().equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(MISMA_PERSONA, "Tu propio pedido lo atiende otra persona.");
        }
        return s;
    }

    private SolicitudDeDatos conPropuestaAjena(DSLContext dsl, UUID id, ContextoSesion ctx) {
        var s = abierta(dsl, id, ctx);
        var borrado = s.borrado().orElseThrow(AtenderDerechosDeDatos::noResoluble);
        if (borrado.propuestoPor().equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(
                    MISMA_PERSONA, "El borrado lo confirma o lo descarta otra persona que quien lo propuso.");
        }
        return s;
    }

    private RetencionLegal.Desenlace repartir(DSLContext dsl, LocalDate ultimaActividad) {
        return RetencionLegal.resolver(politicas.vigentes(dsl, hoy()), ultimaActividad, hoy());
    }

    /** El catalogo decide la estrategia y la base tiene la ultima palabra (R-SEG-06): si no entra, se deshace todo. */
    private UUID planificar(DSLContext dsl, SolicitudDeDatos s, RetencionLegal.Desenlace desenlace) {
        try {
            return anonimizaciones.planificar(
                    dsl,
                    s.titularId(),
                    s.id(),
                    desenlace.estrategia().name(),
                    desenlace.borrables(),
                    desenlace.retenidasPorLey());
        } catch (DataAccessException e) {
            if (String.valueOf(e.getMessage()).contains("uq_proceso_anonimizacion_usuario_id")) {
                throw new ErrorDeNegocio(
                        YA_TIENE_BORRADO, "Esa persona ya tiene un borrado registrado: no se puede aprobar otro.");
            }
            if (String.valueOf(e.getMessage()).contains("R-SEG-06")) {
                throw new ErrorDeNegocio(
                        RETENCION_VIGENTE, "La ley obliga a conservar esos datos: todavia no se pueden borrar.");
            }
            throw e;
        }
    }

    private LocalDate hoy() {
        return reloj.ahora().atZone(Reloj.ZONA).toLocalDate();
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private static void exigir(boolean hecho) {
        if (!hecho) {
            throw noResoluble();
        }
    }

    private static ErrorDeNegocio noResoluble() {
        return new ErrorDeNegocio(NO_RESOLUBLE, "Esa solicitud no existe o ya cambio: volve a mirarla.");
    }

    /** Desde donde sigue la pagina: el vencimiento y la solicitud de la ultima fila. */
    public record Cursor(OffsetDateTime limite, UUID id) {}

    public record Pagina(List<SolicitudDeDatos> items, Optional<Cursor> proximo) {}

    /**
     * @param esPropia quien mira es quien la pidio: no la puede atender
     * @param propuestoPorVos quien mira propuso el borrado: no lo puede confirmar
     * @param retenidasPorLey lo que quedaria guardado con la fecha propuesta, con su base legal
     */
    public record Detalle(
            SolicitudDeDatos solicitud,
            boolean esPropia,
            boolean propuestoPorVos,
            List<String> retenidasPorLey,
            boolean borradoHabilitado) {}
}
