package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.infraestructura.ReclamoDeEntregaRepositorio.Reclamo;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo que {@code publicidad} cuenta de un reclamo de entrega (CU-162), por el outbox y en la misma transaccion que lo
 * cambia. Lo leen {@code conversaciones} (abierto, cerrado) y {@code notificaciones} (abierto, terminado).
 */
@Component
public class EventosDelReclamo {

    public static final String A_FAVOR_DEL_NEGOCIO = "A_FAVOR_DEL_NEGOCIO";
    public static final String A_FAVOR_DEL_CLIENTE = "A_FAVOR_DEL_CLIENTE";
    public static final String ENTREGADA_CON_CODIGO = "ENTREGADA_CON_CODIGO";

    private static final String AGREGADO = "reclamo_entrega";

    private final VinculosDelSocioRepositorio vinculos;
    private final Outbox outbox;
    private final Reloj reloj;

    public EventosDelReclamo(VinculosDelSocioRepositorio vinculos, Outbox outbox, Reloj reloj) {
        this.vinculos = vinculos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    void abierto(DSLContext dsl, Compra c, Reclamo r, OffsetDateTime responderHasta, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "publicidad.reclamo_de_entrega_abierto",
                        AGREGADO,
                        r.id(),
                        Map.ofEntries(
                                Map.entry("reclamoId", r.id().toString()),
                                Map.entry("compraId", c.id().toString()),
                                Map.entry("ocurridoEn", reloj.ahora().toString()),
                                Map.entry("socioId", c.socioId().toString()),
                                Map.entry("clienteId", c.compradaPor().toString()),
                                Map.entry("abiertoPor", r.abiertoPor().toString()),
                                Map.entry("motivo", String.valueOf(r.motivo())),
                                Map.entry(
                                        "monto",
                                        String.valueOf(c.monto()
                                                .setScale(2, RoundingMode.UNNECESSARY)
                                                .toPlainString())),
                                Map.entry("moneda", String.valueOf(c.moneda())),
                                Map.entry("responderHasta", responderHasta.toString()),
                                Map.entry("version", "1")),
                        UUID.fromString(ctx.traza().id())));
    }

    /** Lo que contesto quien compro desde su compra: entra al hilo de soporte. */
    void respondido(DSLContext dsl, Compra c, Reclamo r, String motivo, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "publicidad.reclamo_de_entrega_respondido",
                        AGREGADO,
                        r.id(),
                        Map.of(
                                "reclamoId", r.id().toString(),
                                "compraId", c.id().toString(),
                                "ocurridoEn", reloj.ahora().toString(),
                                "motivo", String.valueOf(motivo)),
                        UUID.fromString(ctx.traza().id())));
    }

    /** El cliente mostro su codigo: se cierra sin decision. */
    void cerradoPorEntrega(DSLContext dsl, Compra c, Reclamo r, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "publicidad.reclamo_de_entrega_cerrado",
                        AGREGADO,
                        r.id(),
                        Map.of(
                                "reclamoId", r.id().toString(),
                                "compraId", c.id().toString(),
                                "ocurridoEn", reloj.ahora().toString(),
                                "causa", ENTREGADA_CON_CODIGO),
                        UUID.fromString(ctx.traza().id())));
        terminado(dsl, c, r, ENTREGADA_CON_CODIGO, ctx);
    }

    /** Recien cuando la plata ya se movio (o la entrega se confirmo). */
    void terminado(DSLContext dsl, Compra c, Reclamo r, String resultado, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "publicidad.reclamo_de_entrega_terminado",
                        AGREGADO,
                        r.id(),
                        Map.of(
                                "reclamoId", r.id().toString(),
                                "compraId", c.id().toString(),
                                "ocurridoEn", reloj.ahora().toString(),
                                "clienteId", c.compradaPor().toString(),
                                "destinatariosDelNegocio",
                                        vinculos.quienesAtiendenVentas(dsl, c.socioId(), c.sucursalId()).stream()
                                                .limit(AvisosDeCompra.DESTINATARIOS_POR_EVENTO)
                                                .map(UUID::toString)
                                                .toList(),
                                "resultado", String.valueOf(resultado)),
                        UUID.fromString(ctx.traza().id())));
    }
}
