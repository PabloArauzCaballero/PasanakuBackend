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
import java.util.LinkedHashMap;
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

    private final VinculosDelSocioRepositorio vinculos;
    private final Outbox outbox;
    private final Reloj reloj;

    public EventosDelReclamo(VinculosDelSocioRepositorio vinculos, Outbox outbox, Reloj reloj) {
        this.vinculos = vinculos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    void abierto(DSLContext dsl, Compra c, Reclamo r, OffsetDateTime responderHasta, ContextoSesion ctx) {
        var cuerpo = base(r, c);
        cuerpo.put("socioId", c.socioId().toString());
        cuerpo.put("clienteId", c.compradaPor().toString());
        cuerpo.put("abiertoPor", r.abiertoPor().toString());
        cuerpo.put("motivo", r.motivo());
        cuerpo.put("monto", c.monto().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        cuerpo.put("moneda", c.moneda());
        cuerpo.put("responderHasta", responderHasta.toString());
        cuerpo.put("version", "1");
        emitir(dsl, "publicidad.reclamo_de_entrega_abierto", r.id(), cuerpo, ctx);
    }

    /** El cliente mostro su codigo: se cierra sin decision. */
    void cerradoPorEntrega(DSLContext dsl, Compra c, Reclamo r, ContextoSesion ctx) {
        var cuerpo = base(r, c);
        cuerpo.put("causa", ENTREGADA_CON_CODIGO);
        emitir(dsl, "publicidad.reclamo_de_entrega_cerrado", r.id(), cuerpo, ctx);
        terminado(dsl, c, r, ENTREGADA_CON_CODIGO, ctx);
    }

    /** Recien cuando la plata ya se movio (o la entrega se confirmo). */
    void terminado(DSLContext dsl, Compra c, Reclamo r, String resultado, ContextoSesion ctx) {
        var cuerpo = base(r, c);
        cuerpo.put("clienteId", c.compradaPor().toString());
        cuerpo.put(
                "destinatariosDelNegocio",
                vinculos.quienesAtiendenVentas(dsl, c.socioId(), c.sucursalId()).stream()
                        .limit(AvisosDeCompra.DESTINATARIOS_POR_EVENTO)
                        .map(UUID::toString)
                        .toList());
        cuerpo.put("resultado", resultado);
        emitir(dsl, "publicidad.reclamo_de_entrega_terminado", r.id(), cuerpo, ctx);
    }

    private Map<String, Object> base(Reclamo r, Compra c) {
        var cuerpo = new LinkedHashMap<String, Object>();
        cuerpo.put("reclamoId", r.id().toString());
        cuerpo.put("compraId", c.id().toString());
        cuerpo.put("ocurridoEn", reloj.ahora().toString());
        return cuerpo;
    }

    private void emitir(DSLContext dsl, String tipo, UUID reclamo, Map<String, Object> cuerpo, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        tipo,
                        "reclamo_entrega",
                        reclamo,
                        cuerpo,
                        UUID.fromString(ctx.traza().id())));
    }
}
