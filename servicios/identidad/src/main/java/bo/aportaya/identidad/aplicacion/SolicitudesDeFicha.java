package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ActoDeGobierno;
import bo.aportaya.identidad.dominio.SolicitudDeFicha;
import bo.aportaya.identidad.dominio.SolicitudDeFicha.CuentaSinFicha;
import bo.aportaya.identidad.infraestructura.SolicitudesDeFichaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-08 · cargar la ficha a una cuenta interna que no la tiene: una persona la pide, otra la aprueba y ninguna es la de la
 * cuenta. Aprobar crea la ficha; la base (R-SEG-38) vuelve a exigir las dos personas.
 */
@Service
public class SolicitudesDeFicha {

    private final Datos datos;
    private final SolicitudesDeFichaRepositorio fichas;
    private final ReglasDeGobierno reglas;
    private final Outbox outbox;
    private final Reloj reloj;

    public SolicitudesDeFicha(
            Datos datos, SolicitudesDeFichaRepositorio fichas, ReglasDeGobierno reglas, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.fichas = fichas;
        this.reglas = reglas;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    public record Tablero(List<CuentaSinFicha> sinFicha, List<SolicitudDeFicha> pendientes) {}

    public record Pedido(UUID usuarioId, String departamento, String cargo, String motivo, String evidenciaMfa) {}

    @Transactional(readOnly = true)
    public Tablero tablero(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> new Tablero(fichas.sinFicha(dsl, ahora()), fichas.pendientes(dsl)));
    }

    /** Pedirlo de nuevo con una pendiente devuelve esa. */
    @Transactional
    public SolicitudDeFicha pedir(Pedido pedido, ContextoSesion ctx) {
        reglas.exigirStepUp(ctx, pedido.evidenciaMfa(), ActoDeGobierno.ACTUALIZAR_USUARIO_INTERNO, pedido.usuarioId());
        return datos.conContexto(ctx, dsl -> {
            ReglasDeGobierno.noSobreSiMismo(ctx, pedido.usuarioId());
            if (!fichas.leFaltaLaFicha(dsl, pedido.usuarioId(), ahora())) {
                throw noCorresponde();
            }
            return fichas.insertar(
                            dsl,
                            pedido.usuarioId(),
                            pedido.departamento().strip(),
                            pedido.cargo().strip(),
                            pedido.motivo().strip(),
                            ctx.usuarioId(),
                            ahora())
                    .flatMap(id -> fichas.una(dsl, id))
                    .or(() -> fichas.pendienteDe(dsl, pedido.usuarioId()))
                    .orElseThrow();
        });
    }

    @Transactional
    public SolicitudDeFicha aprobar(UUID id, String motivo, String evidenciaMfa, ContextoSesion ctx) {
        reglas.exigirStepUp(ctx, evidenciaMfa, ActoDeGobierno.APROBAR_SOLICITUD_DE_ROL, id);
        return resolver(id, "APROBADA", motivo, ctx);
    }

    @Transactional
    public SolicitudDeFicha rechazar(UUID id, String motivo, String evidenciaMfa, ContextoSesion ctx) {
        reglas.exigirStepUp(ctx, evidenciaMfa, ActoDeGobierno.RECHAZAR_SOLICITUD_DE_ROL, id);
        return resolver(id, "RECHAZADA", motivo, ctx);
    }

    private SolicitudDeFicha resolver(UUID id, String estado, String motivo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            SolicitudDeFicha s =
                    fichas.una(dsl, id).filter(SolicitudDeFicha::pendiente).orElseThrow(SolicitudesDeFicha::noVigente);
            ReglasDeGobierno.noSobreSiMismo(ctx, s.usuarioId());
            if (s.pedidaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(8, 4), "Quien pidio la ficha no la resuelve: lo tiene que hacer otra persona.");
            }
            boolean aprueba = "APROBADA".equals(estado);
            if (aprueba && !fichas.leFaltaLaFicha(dsl, s.usuarioId(), ahora())) {
                throw noCorresponde();
            }
            if (!fichas.resolver(dsl, id, estado, ctx.usuarioId(), motivo.strip(), ahora())) {
                throw noVigente();
            }
            if (aprueba) {
                fichas.crearFicha(dsl, s);
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "identidad.usuario_interno_actualizado",
                                "usuario_interno",
                                s.usuarioId(),
                                Map.of(
                                        "usuarioId",
                                        s.usuarioId().toString(),
                                        "motivo",
                                        motivo.strip(),
                                        "estado",
                                        "ACTIVO"),
                                BitacoraDeAccesos.correlacionDe(ctx)));
            }
            return fichas.una(dsl, id).orElseThrow();
        });
    }

    private static ErrorDeNegocio noCorresponde() {
        return new ErrorDeNegocio(
                CodigoError.de(8, 26),
                "Esa cuenta no necesita ficha: ya la tiene, no tiene un cargo interno o no esta activa.");
    }

    private static ErrorDeNegocio noVigente() {
        return new ErrorDeNegocio(CodigoError.de(8, 27), "Esa solicitud de ficha ya no esta pendiente.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
