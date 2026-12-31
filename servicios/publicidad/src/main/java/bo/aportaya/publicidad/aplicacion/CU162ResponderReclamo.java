package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.dominio.ReclamoDeCompra;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.infraestructura.ReclamoDeEntregaRepositorio;
import bo.aportaya.publicidad.infraestructura.ReclamoDeEntregaRepositorio.Reclamo;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-162 · quien compro cuenta desde su compra que no la recibio. Una sola vez, mientras no haya decision; el texto
 * sale por el outbox hacia {@code conversaciones}, que lo suma al hilo como un mensaje suyo. No mueve dinero.
 *
 * <p>El plazo vencido no se rechaza: la persona sigue pudiendo escribir en el hilo mientras nadie decidio.
 */
@Service
public class CU162ResponderReclamo {

    private final CU139ComprarAAliado cu;
    private final CompraAAliadoRepositorio compras;
    private final ReclamoDeEntregaRepositorio reclamos;
    private final EventosDelReclamo eventos;

    public CU162ResponderReclamo(
            CU139ComprarAAliado cu,
            CompraAAliadoRepositorio compras,
            ReclamoDeEntregaRepositorio reclamos,
            EventosDelReclamo eventos) {
        this.cu = cu;
        this.compras = compras;
        this.reclamos = reclamos;
        this.eventos = eventos;
    }

    /** Repetir el mismo texto devuelve como quedo, sin un segundo evento. */
    public ReclamoDeCompra responder(UUID compraId, String motivo, ContextoSesion ctx) {
        String texto = motivo.strip();
        if (texto.isEmpty()) {
            throw new ConsultarMisCompras.Conflicto(CodigoError.de(162, 13), "Conta que paso para poder revisarlo.");
        }
        return cu.enTransaccion(ctx, dsl -> {
            Compra c = compras.bloqueada(dsl, compraId)
                    .filter(x -> x.compradaPor().equals(ctx.usuarioId()))
                    .orElseThrow(ConsultarMisCompras.NoEncontrado::new);
            // Sin congelar todavia no existe para nadie mas que el negocio.
            Reclamo r = reclamos.ver(dsl, compraId)
                    .filter(x -> x.responderHasta().isPresent())
                    .orElseThrow(ConsultarMisCompras.NoEncontrado::new);
            if (r.respuesta().isPresent()) {
                if (!r.respuesta().get().equals(texto)) {
                    throw new ConsultarMisCompras.Conflicto(
                            CodigoError.de(162, 11), "Ya nos contaste que paso. Soporte lo esta revisando.");
                }
            } else if (reclamos.responder(dsl, compraId, texto, cu.ahora())) {
                eventos.respondido(dsl, c, r, texto, ctx);
            } else {
                throw new ConsultarMisCompras.Conflicto(CodigoError.de(162, 12), "Este reclamo ya se resolvio.");
            }
            return reclamos.ver(dsl, compraId).orElseThrow().paraQuienCompro();
        });
    }
}
