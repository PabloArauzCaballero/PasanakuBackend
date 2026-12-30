package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.LiberacionDeDevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LiberacionDeDevolucionRepositorio.Permiso;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio.Rastro;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio;
import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Las dos firmas del permiso de una sola devolucion de un negocio frenado (R-BIL-65). Pide una persona de Cumplimiento y aprueba
 * otra; ninguna es, ni fue en doce meses, parte del negocio, y eso se pregunta antes de abrir la transaccion. No mueve plata ni
 * levanta el freno: la devolucion la sigue autorizando CU-14. Nace apagado.
 */
@Service
public class LiberarDevolucion {

    private static final CodigoError NO_SE_PUEDE = CodigoError.de(14, 16);
    private static final CodigoError OTRA_PERSONA = CodigoError.de(14, 17);
    private static final Duration PREGUNTAR = Duration.ofSeconds(5);
    static final int MOTIVO_MINIMO = 20;

    public record Estado(UUID solicitudId, UUID socioId, String estado) {}

    public record Destino(UUID billeteraId, String tipo, Dinero monto) {}

    public record Detalle(UUID solicitudId, UUID socioId, String estado, Dinero monto, List<Destino> destinos) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final LiberacionDeDevolucionRepositorio permisos;
    private final SolicitudReversoRepositorio solicitudes;
    private final ReversoRepositorio reversos;
    private final VinculosDelNegocio vinculos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final RastroDelLibro rastro;
    private final boolean habilitado;

    public LiberarDevolucion(
            Datos datos,
            PlatformTransactionManager transacciones,
            LiberacionDeDevolucionRepositorio permisos,
            SolicitudReversoRepositorio solicitudes,
            ReversoRepositorio reversos,
            VinculosDelNegocio vinculos,
            Outbox outbox,
            Reloj reloj,
            RastroDelLibro rastro,
            @Value("${aportaya.socios.devolucion-unica.habilitada}") boolean habilitado) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.permisos = permisos;
        this.solicitudes = solicitudes;
        this.reversos = reversos;
        this.vinculos = vinculos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.rastro = rastro;
        this.habilitado = habilitado;
    }

    public Estado pedir(UUID solicitudId, String motivo, ContextoSesion ctx) {
        exigirHabilitado();
        if (motivo == null || motivo.trim().length() < MOTIVO_MINIMO) {
            throw new ErrorDeNegocio(NO_SE_PUEDE, "El motivo tiene que explicar por que sale esta devolucion.");
        }
        UUID negocio = enTransaccion(ctx, dsl -> negocioDe(dsl, solicitudId));
        exigirAjena(negocio, ctx.usuarioId(), new QuienTieneParte(vinculos, PREGUNTAR));
        return enTransaccion(ctx, dsl -> {
            if (permisos.pedir(dsl, solicitudId, negocio, motivo.trim(), ctx.usuarioId(), ahora())) {
                anotar(dsl, solicitudId, "PEDIDO", ctx);
                return new Estado(solicitudId, negocio, "PEDIDO");
            }
            var previo = permisos.deLaSolicitud(dsl, solicitudId).orElseThrow();
            if (!previo.pedidaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(NO_SE_PUEDE, "Esa devolucion ya tiene un permiso pedido.");
            }
            return estado(previo);
        });
    }

    public Estado aprobar(UUID solicitudId, ContextoSesion ctx) {
        exigirHabilitado();
        var antes = enTransaccion(ctx, dsl -> exigirPedido(dsl, solicitudId));
        var parte = new QuienTieneParte(vinculos, PREGUNTAR);
        exigirAjena(antes.socioId(), ctx.usuarioId(), parte);
        exigirAjena(antes.socioId(), antes.pedidaPor(), parte);
        return enTransaccion(ctx, dsl -> {
            negocioDe(dsl, solicitudId);
            var permiso = exigirPedido(dsl, solicitudId);
            if (permiso.pedidaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(OTRA_PERSONA, "La segunda firma tiene que ser de otra persona.");
            }
            if (permiso.aprobadaPor() != null) {
                if (permiso.aprobadaPor().equals(ctx.usuarioId())) {
                    return estado(permiso);
                }
                throw new ErrorDeNegocio(NO_SE_PUEDE, "Ese permiso ya fue aprobado.");
            }
            permisos.aprobar(dsl, permiso.id(), ctx.usuarioId(), ahora());
            anotar(dsl, solicitudId, "APROBADO", ctx);
            return new Estado(solicitudId, permiso.socioId(), "APROBADO");
        });
    }

    /** Lo que se esta por firmar: cuanto sale del negocio y a que billeteras vuelve. Deja rastro de quien miro. */
    public Detalle ver(UUID solicitudId, String ip, ContextoSesion ctx) {
        exigirHabilitado();
        return enTransaccion(ctx, dsl -> {
            UUID negocio = negocioDe(dsl, solicitudId);
            var solicitud = solicitudes.ver(dsl, solicitudId).orElseThrow();
            var patas = reversos.original(dsl, solicitud.transaccionOriginalId())
                    .orElseThrow()
                    .patas();
            var sale = patas.stream()
                    .filter(p -> "DEBITO".equals(p.sentidoInverso()))
                    .filter(p -> permisos.negocioFrenado(dsl, p.cuentaId()).isPresent())
                    .map(ReversoRepositorio.Movimiento::monto)
                    .reduce(Dinero::mas)
                    .orElseThrow();
            var destinos = patas.stream()
                    .filter(p -> "CREDITO".equals(p.sentidoInverso()))
                    .map(p -> new Destino(p.cuentaId(), permisos.tipoDe(dsl, p.cuentaId()), p.monto()))
                    .toList();
            String estado = permisos.deLaSolicitud(dsl, solicitudId)
                    .map(p -> estado(p).estado())
                    .orElse("SIN_PEDIR");
            rastro.dejar(
                    dsl,
                    List.of(solicitud.transaccionOriginalId()),
                    Rastro.lectura("Devolucion de un negocio por permitir (CU-14)"),
                    1,
                    ip,
                    ctx);
            return new Detalle(solicitudId, negocio, estado, sale, destinos);
        });
    }

    /**
     * Antes de gastar el permiso: que quienes lo firmaron sigan sin parte en el negocio. Se pregunta fuera de la transaccion
     * que mueve la plata. Sin permiso aprobado no hay nada que comprobar: el consumo lo rechaza solo. Si el negocio ya no
     * esta frenado, el reverso no usa el permiso y no se pregunta por nadie.
     */
    public void exigirFirmasAjenas(UUID solicitudId, ContextoSesion ctx) {
        if (!habilitado) {
            return;
        }
        var aprobado = enTransaccion(ctx, dsl -> permisos.deLaSolicitud(dsl, solicitudId)
                .filter(p -> p.aprobadaPor() != null && !p.usada())
                .filter(p -> permisos.estaFrenado(dsl, p.socioId())));
        aprobado.ifPresent(p -> {
            var parte = new QuienTieneParte(vinculos, PREGUNTAR);
            exigirAjena(p.socioId(), p.pedidaPor(), parte);
            exigirAjena(p.socioId(), p.aprobadaPor(), parte);
        });
    }

    /** El unico negocio frenado del que saldria plata con ese reverso, que ademas sigue esperando autorizacion. */
    private UUID negocioDe(DSLContext dsl, UUID solicitudId) {
        var solicitud = solicitudes
                .ver(dsl, solicitudId)
                .filter(s -> s.pendiente())
                .orElseThrow(() -> new ErrorDeNegocio(NO_SE_PUEDE, "Esa devolucion no esta esperando."));
        List<UUID> negocios = reversos.original(dsl, solicitud.transaccionOriginalId()).stream()
                .flatMap(o -> o.patas().stream())
                .filter(p -> "DEBITO".equals(p.sentidoInverso()))
                .flatMap(p -> permisos.negocioFrenado(dsl, p.cuentaId()).stream())
                .distinct()
                .toList();
        if (negocios.size() != 1) {
            throw new ErrorDeNegocio(NO_SE_PUEDE, "Esa devolucion no necesita permiso.");
        }
        return negocios.getFirst();
    }

    private Permiso exigirPedido(DSLContext dsl, UUID solicitudId) {
        return permisos.deLaSolicitud(dsl, solicitudId)
                .orElseThrow(() -> new ErrorDeNegocio(NO_SE_PUEDE, "Falta que otra persona pida el permiso."));
    }

    private static void exigirAjena(UUID negocio, UUID persona, QuienTieneParte parte) {
        if (parte.en(negocio, persona)) {
            throw new ErrorDeNegocio(
                    OTRA_PERSONA, "Tenes o tuviste parte en ese negocio: lo tiene que firmar otra persona.");
        }
    }

    private void exigirHabilitado() {
        if (!habilitado) {
            throw new ErrorDeNegocio(NO_SE_PUEDE, "Esta funcion no esta habilitada.");
        }
    }

    private static Estado estado(Permiso p) {
        String estado = p.usada() ? "USADO" : p.aprobadaPor() == null ? "PEDIDO" : "APROBADO";
        return new Estado(p.solicitudId(), p.socioId(), estado);
    }

    private <T> T enTransaccion(ContextoSesion ctx, java.util.function.Function<DSLContext, T> accion) {
        return transaccion.execute(t -> datos.conContexto(ctx, accion::apply));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    /** El rastro de cada firma, en la misma transaccion. Sin importes ni el motivo. */
    private void anotar(DSLContext dsl, UUID solicitudId, String firma, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.devolucion_permitida",
                        "solicitud_reverso",
                        solicitudId,
                        Map.of("firma", firma, "firmadaPor", ctx.usuarioId().toString()),
                        UUID.fromString(ctx.traza().id())));
    }
}
