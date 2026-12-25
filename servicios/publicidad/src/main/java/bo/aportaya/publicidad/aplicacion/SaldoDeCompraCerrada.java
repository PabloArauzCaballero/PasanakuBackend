package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.infraestructura.ComprasAMediasRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Una compra RECHAZADA no puede tener saldo apartado. Nucleo puede terminar un pedido viejo despues del cierre sin que nadie
 * reciba esa respuesta: por eso se le vuelve a preguntar a la hora y al dia. Lo que aparezca queda anotado en la compra y se
 * devuelve con reintento; mientras no salga, cuenta como trabada. Sin nada pendiente, {@code proximo_intento_en} es nulo.
 */
final class SaldoDeCompraCerrada {

    static final Duration PRIMERA_REVISION = Duration.ofHours(1);
    static final Duration ULTIMA_REVISION = Duration.ofDays(1);

    private final CU139ComprarAAliado cu;
    private final ComprasAMediasRepositorio aMedias;
    private final BilleteraDeCompras billetera;

    SaldoDeCompraCerrada(CU139ComprarAAliado cu, ComprasAMediasRepositorio aMedias, BilleteraDeCompras billetera) {
        this.cu = cu;
        this.aMedias = aMedias;
        this.billetera = billetera;
    }

    /** Al cerrarla sin respuesta, en la misma transaccion. */
    void vigilar(DSLContext dsl, UUID compraId) {
        aMedias.postergar(dsl, compraId, 0, cu.ahora().plus(PRIMERA_REVISION));
    }

    /** Se supo de un saldo apartado para una compra ya cerrada: queda escrito ANTES de pedir que se devuelva. */
    void anotar(DSLContext dsl, UUID compraId, UUID retencionId, Duration espera) {
        aMedias.saldoPorDevolver(dsl, compraId, retencionId, cu.ahora().plus(espera), cu.ahora());
    }

    /** {@code limite}: desde ahi, un saldo que no se conoce ya se habria liberado solo. */
    void revisar(Compra compra, OffsetDateTime limite, Duration espera, ContextoSesion ctx) {
        if (compra.retencionId().isPresent()) {
            devolver(compra.id(), compra.retencionId().get(), ctx);
            return;
        }
        var consulta = billetera.consultar(compra.id());
        switch (consulta.hallazgo()) {
            case APARTADA -> {
                UUID retencion = consulta.retencionId().orElseThrow();
                cu.enTransaccion(ctx, dsl -> {
                    anotar(dsl, compra.id(), retencion, espera);
                    return true;
                });
                devolver(compra.id(), retencion, ctx);
            }
            case DEVUELTA -> terminar(compra.id(), ctx);
            case NINGUNA ->
                cu.enTransaccion(
                        ctx, dsl -> aMedias.revisarPorUltimaVez(dsl, compra.id(), cu.ahora(), ULTIMA_REVISION));
            case NO_DISPONIBLE -> {
                if (cu.ahora().isBefore(limite)) {
                    throw CU139ComprarAAliado.noDisponible(Respuesta.de(Resultado.NO_DISPONIBLE, consulta.codigo()));
                }
                terminar(compra.id(), ctx);
            }
        }
    }

    /** Repetible: una retencion se libera una sola vez. Un rechazo no es una devolucion: tambien se reintenta. */
    void devolver(UUID compraId, UUID retencionId, ContextoSesion ctx) {
        Respuesta r = billetera.liberar(retencionId, CU139ComprarAAliado.derivada("liberar", compraId));
        if (r.resultado() != Resultado.HECHO && r.resultado() != Resultado.YA_CERRADA) {
            throw CU139ComprarAAliado.noDisponible(r);
        }
        terminar(compraId, ctx);
    }

    private void terminar(UUID compraId, ContextoSesion ctx) {
        cu.enTransaccion(ctx, dsl -> aMedias.postergar(dsl, compraId, 0, null));
    }
}
