package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.Ajenos;
import bo.aportaya.nucleofinanciero.dominio.AvisoDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.Restitucion;
import bo.aportaya.nucleofinanciero.infraestructura.AvisosDeRestitucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RestitucionesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-245 · el aviso que confirma {@code notificaciones}, el reclamo de quien debe y su resolucion por alguien sin parte. */
@Service
public class ReclamosDeRestitucion {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000246");
    private static final int MOTIVO_MINIMO = 20;

    private final Datos datos;
    private final AvisosDeRestitucionRepositorio avisos;
    private final RestitucionesRepositorio restituciones;
    private final ReversoRepositorio reversos;
    private final Reloj reloj;
    private final AvisoAlDeudor aviso;

    public ReclamosDeRestitucion(
            Datos datos,
            AvisosDeRestitucionRepositorio avisos,
            RestitucionesRepositorio restituciones,
            ReversoRepositorio reversos,
            Reloj reloj,
            AvisoAlDeudor aviso) {
        this.datos = datos;
        this.avisos = avisos;
        this.restituciones = restituciones;
        this.reversos = reversos;
        this.reloj = reloj;
        this.aviso = aviso;
    }

    /**
     * Pacto con {@code notificaciones} ({@code notificaciones.aviso_guardado}, tipo RESTITUCION_HABILITADA): la fecha limite la
     * calcula quien avisa con el plazo de descargo de la mora. Un aviso del futuro o sin plazo no vale.
     */
    @Transactional
    public boolean avisoGuardado(
            UUID reversoId, UUID usuarioId, OffsetDateTime guardadoEn, OffsetDateTime fechaLimite, Traza traza) {
        if (guardadoEn.isAfter(ahora()) || !fechaLimite.isAfter(guardadoEn)) {
            throw invalido("El aviso no puede ser del futuro ni quedar sin plazo.");
        }
        var ctx = ContextoSesion.deSistema(PROCESO, traza);
        return datos.conContexto(ctx, dsl -> avisos.guardado(dsl, reversoId, usuarioId, guardadoEn, fechaLimite));
    }

    /** Pacto con {@code publicidad}: quienes representan al negocio al que se le va a cobrar. */
    @Transactional
    public int representantesDelNegocio(UUID reversoId, UUID socioId, List<UUID> personas, Traza traza) {
        var ctx = ContextoSesion.deSistema(PROCESO, traza);
        return datos.conContexto(ctx, dsl -> {
            var caso = Datos.comoSistema(dsl, () -> {
                restituciones.bloquear(dsl, reversoId);
                return restituciones
                        .ver(dsl, reversoId, LocalDate.ofInstant(reloj.ahora(), Reloj.ZONA))
                        .orElseThrow(() -> invalido("Ese cobro no existe."));
            });
            return aviso.representantes(dsl, caso, socioId, personas, traza.id(), ahora());
        });
    }

    /**
     * Los negocios que hay que preguntarle a {@code publicidad} si todavia representa quien pregunta: los de sus avisos de
     * casos abiertos en los que no debe por lo suyo.
     */
    @Transactional(readOnly = true)
    public Set<UUID> negociosPorComprobar(Optional<UUID> reversoId, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> avisos.guardadosDe(dsl, ctx.usuarioId(), 50).stream()
                        .filter(a -> reversoId.map(a.reversoId()::equals).orElse(true))
                        .filter(a -> abierto(dsl, a.reversoId())
                                .filter(r -> !debePorLoSuyo(dsl, r, ctx.usuarioId()))
                                .isPresent())
                        .flatMap(a -> a.negocios().stream())
                        .collect(Collectors.toSet())));
    }

    /**
     * Reclama quien debe, dentro del plazo: por lo suyo, o por un negocio que todavia representa. Repetirlo devuelve el mismo
     * reclamo.
     */
    @Transactional
    public AvisoDeRestitucion reclamar(UUID reversoId, String motivo, Set<UUID> representados, ContextoSesion ctx) {
        exigirMotivo(motivo);
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    restituciones.bloquear(dsl, reversoId);
                    var caso = restituciones.ver(dsl, reversoId, hoy());
                    var suyo = avisos.delReverso(dsl, reversoId).stream()
                            .filter(a -> a.usuarioId().equals(ctx.usuarioId()))
                            .filter(a -> caso.filter(r -> leToca(dsl, r, a, representados))
                                    .isPresent())
                            .findFirst()
                            .orElseThrow(() -> invalido("No hay ningun cobro tuyo por reclamar ahi."));
                    if (suyo.estadoDelReclamo().isEmpty()
                            && !avisos.reclamar(dsl, suyo.id(), motivo.strip(), ahora())) {
                        throw invalido("El plazo para reclamar ya vencio o el aviso todavia no quedo guardado.");
                    }
                    return avisos.ver(dsl, suyo.id()).orElseThrow();
                }));
    }

    /** Lo que se le va a cobrar a quien pregunta, o al negocio que representa, mientras quede algo. */
    @Transactional(readOnly = true)
    public List<Pendiente> propios(Set<UUID> representados, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> avisos.guardadosDe(dsl, ctx.usuarioId(), 50).stream()
                        .flatMap(a -> abierto(dsl, a.reversoId()).filter(r -> leToca(dsl, r, a, representados)).stream()
                                .map(r -> new Pendiente(a, r.falta(), !debePorLoSuyo(dsl, r, a.usuarioId()))))
                        .toList()));
    }

    /** Antes de autorizar un cobro: a quien preguntarle a {@code publicidad} por cual negocio. Apagado, a nadie. */
    @Transactional(readOnly = true)
    public Map<UUID, Set<UUID>> representacionesDelReverso(UUID reversoId, ContextoSesion ctx) {
        if (!aviso.habilitado()) {
            return Map.of();
        }
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> avisos.delReverso(dsl, reversoId).stream()
                        .filter(a -> !a.negocios().isEmpty())
                        .collect(Collectors.toMap(AvisoDeRestitucion::usuarioId, AvisoDeRestitucion::negocios))));
    }

    /** En su propia transaccion: el pedido de avisar tiene que quedar aunque despues la autorizacion se rechace. */
    @Transactional
    public void volverAAvisar(UUID reversoId, Map<UUID, Set<UUID>> vigentes, ContextoSesion ctx) {
        if (!aviso.habilitado()) {
            return;
        }
        datos.conContexto(ctx, dsl -> {
            Datos.comoSistema(dsl, () -> {
                restituciones.bloquear(dsl, reversoId);
                restituciones
                        .ver(dsl, reversoId, hoy())
                        .ifPresent(r ->
                                aviso.volverAPedir(dsl, r, vigentes, ctx.traza().id()));
                return true;
            });
            return true;
        });
    }

    public record Pendiente(AvisoDeRestitucion aviso, Dinero porCobrar, boolean delNegocio) {}

    private Optional<Restitucion> abierto(DSLContext dsl, UUID reversoId) {
        return restituciones.ver(dsl, reversoId, hoy()).filter(r -> !r.cerrada());
    }

    private boolean debePorLoSuyo(DSLContext dsl, Restitucion r, UUID usuarioId) {
        return aviso.deudores(dsl, r.transaccionOriginalId()).contains(usuarioId);
    }

    private boolean leToca(DSLContext dsl, Restitucion r, AvisoDeRestitucion a, Set<UUID> representados) {
        return debePorLoSuyo(dsl, r, a.usuarioId()) || a.negocios().stream().anyMatch(representados::contains);
    }

    private LocalDate hoy() {
        return LocalDate.ofInstant(reloj.ahora(), Reloj.ZONA);
    }

    @Transactional(readOnly = true)
    public List<AvisoDeRestitucion> delReverso(UUID reversoId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> avisos.delReverso(dsl, reversoId)));
    }

    /** La transaccion del reverso de ese aviso, para preguntar afuera quien tiene parte. */
    @Transactional(readOnly = true)
    public UUID transaccionDe(UUID avisoId, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    var aviso = avisos.ver(dsl, avisoId).orElseThrow(() -> invalido("Ese reclamo no existe."));
                    return restituciones
                            .ver(dsl, aviso.reversoId(), LocalDate.ofInstant(reloj.ahora(), Reloj.ZONA))
                            .orElseThrow()
                            .transaccionOriginalId();
                }));
    }

    /** Aceptado: no se cobra. Rechazado: se puede cobrar. Lo decide alguien sin parte en el caso. */
    @Transactional
    public AvisoDeRestitucion resolver(
            UUID avisoId, boolean aceptado, String motivo, Ajenos comprobados, ContextoSesion ctx) {
        exigirMotivo(motivo);
        UUID original = transaccionDe(avisoId, ctx);
        return datos.conContexto(ctx, dsl -> {
            var aviso = Datos.comoSistema(dsl, () -> avisos.ver(dsl, avisoId).orElseThrow());
            restituciones.bloquear(dsl, aviso.reversoId());
            if (aviso.usuarioId().equals(ctx.usuarioId())
                    || restituciones.participoEnElReverso(dsl, aviso.reversoId(), ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(245, 4), "Tenes parte en ese caso: lo resuelve otra persona.");
            }
            SinInteres.EN_EL_REVERSO.exigir(reversos.titulares(dsl, original), comprobados, Set.of(ctx.usuarioId()));
            return Datos.comoSistema(dsl, () -> {
                if (!avisos.resolver(
                        dsl, avisoId, aceptado ? "ACEPTADO" : "RECHAZADO", ctx.usuarioId(), motivo.strip(), ahora())) {
                    throw new ErrorDeNegocio(CodigoError.de(245, 2), "Ese reclamo no existe o ya se resolvio.");
                }
                return avisos.ver(dsl, avisoId).orElseThrow();
            });
        });
    }

    private static void exigirMotivo(String motivo) {
        if (motivo == null || motivo.strip().length() < MOTIVO_MINIMO) {
            throw invalido("El motivo tiene que explicar que paso, no resumirlo.");
        }
    }

    private static ErrorDeNegocio invalido(String porQue) {
        return new ErrorDeNegocio(CodigoError.de(245, 7), porQue);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
