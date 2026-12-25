package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.FondeoDelPozo;
import bo.aportaya.entregas.infraestructura.FondeoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * R10-05 · la {@code Idempotency-Key} del refondeo, dentro de la transaccion de {@link RegistroDelFondeo}: registra el
 * pedido y, si la clave ya se uso, dice que hacer. Con la MISMA entrega es el reintento: el fondeo como esta, sin medir,
 * escribir ni anunciar otra vez. Con OTRA entrega, AP-CU22-21.
 */
final class PedidoDeRefondeo {

    private PedidoDeRefondeo() {}

    /** Vacio si el pedido es nuevo (sigue el refondeo); presente si es el reintento del mismo pedido. */
    static Optional<RegistroDelFondeo.Salida> reintento(
            DSLContext dsl,
            FondeoRepositorio fondeos,
            String clave,
            FondeoRepositorio.Fondeo previo,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        var yaPedido = fondeos.pedidoDeRefondeoPrevio(dsl, clave, previo.entregaId(), ctx.usuarioId(), ahora);
        if (yaPedido.isEmpty()) {
            return Optional.empty();
        }
        if (!yaPedido.get().equals(previo.entregaId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(22, 21),
                    "Esa Idempotency-Key ya se uso para refondear otra entrega: cada pedido lleva la suya.");
        }
        return Optional.of(
                new RegistroDelFondeo.Salida(previo.entregaId(), previo.id(), previo.estado(), previo.cifras(), false));
    }

    /** El rastro del refondeo: cifras de antes y de despues, y quien lo pidio. Va al outbox, en la misma transaccion. */
    static void anunciar(
            DSLContext dsl,
            Outbox outbox,
            FondeoRepositorio.Fondeo antes,
            FondeoDelPozo.Resultado despues,
            ContextoSesion ctx,
            UUID autor) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "entregas.pozo_refondeado",
                        "entrega_fondo",
                        antes.entregaId(),
                        Map.of(
                                "fondeoId", antes.id().toString(),
                                "confirmadoAntes", antes.cifras().confirmado().toString(),
                                "confirmadoDespues", despues.confirmado().toString(),
                                "pendienteDespues", despues.pendiente().toString(),
                                "moneda", despues.pozo().moneda().name(),
                                "pedidoPor", autor == null ? "SISTEMA" : autor.toString()),
                        UUID.fromString(ctx.traza().id())));
    }
}
