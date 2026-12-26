package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * {@code publicidad.compra_actualizada}: lo que le paso a una compra, para avisar a quien compro y a quienes atienden las
 * ventas de esa sucursal. Sale por el outbox en la MISMA transaccion que cambia la compra. Sin importes, producto ni codigo de
 * entrega: un aviso se lee con el telefono bloqueado. Pacto {@code publicidad-notificaciones-compra-actualizada}.
 */
@Component
public class AvisosDeCompra {

    /** El tope por evento del pacto. Con mas personas salen varios: a nadie se lo deja sin aviso. */
    static final int DESTINATARIOS_POR_EVENTO = 20;

    /** En el orden en que pueden pasar: esa posicion es la {@code version} del evento, y una compra nunca vuelve atras. */
    public enum Hecho {
        /** Hace rato que no se sabe si su saldo se aparto: que quien compro no compre de nuevo. */
        EN_CONFIRMACION,
        APARTADA,
        /** Se supo sola, sin que quien compro reintentara: la compra sigue. */
        CONFIRMADA,
        ENTREGADA,
        PAGO_RECHAZADO,
        PAGO_ACREDITADO,
        CANCELADA,
        VENCIDA,
        /** Se supo que no se aparto nada: sin cargo. */
        NO_REALIZADA,
        PAGO_REVERTIDO
    }

    private final VinculosDelSocioRepositorio vinculos;
    private final Outbox outbox;
    private final Reloj reloj;

    public AvisosDeCompra(VinculosDelSocioRepositorio vinculos, Outbox outbox, Reloj reloj) {
        this.vinculos = vinculos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** Dentro de la transaccion que cambio la compra, y con el rol de sistema. */
    public void decir(DSLContext dsl, Compra compra, Hecho hecho, ContextoSesion ctx) {
        List<UUID> negocio = vinculos.quienesAtiendenVentas(dsl, compra.socioId(), compra.sucursalId());
        int desde = 0;
        do {
            int hasta = Math.min(negocio.size(), desde + DESTINATARIOS_POR_EVENTO);
            emitir(dsl, compra, hecho, negocio.subList(desde, hasta), ctx);
            desde = hasta;
        } while (desde < negocio.size());
    }

    private void emitir(DSLContext dsl, Compra compra, Hecho hecho, List<UUID> negocio, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "publicidad.compra_actualizada",
                        "compra_a_aliado",
                        compra.id(),
                        Map.of(
                                "compraId", compra.id().toString(),
                                "socioId", compra.socioId().toString(),
                                "compradorId", compra.compradaPor().toString(),
                                "destinatariosDelNegocio",
                                        negocio.stream().map(UUID::toString).toList(),
                                "hecho", hecho.name(),
                                "version", hecho.ordinal() + 1,
                                "ocurridoEn", reloj.ahora().toString()),
                        UUID.fromString(ctx.traza().id())));
    }
}
