package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.OrdenesPorSimular.Clase;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Un operador hace de proveedor de prueba con la recarga o el retiro de otra persona. Primero se toma la orden (existe, no es
 * suya, queda el rastro) y despues sigue exactamente lo que ya hace su titular con {@link PagoDeRecargaDePrueba} y
 * {@link DesembolsoDePrueba}: no hay otro camino que mueva saldo. Sin transaccion propia: el proveedor se llama fuera.
 */
@Service
public class SimulacionDeOperacion {

    private final OrdenesPorSimular ordenes;
    private final PagoDeRecargaDePrueba recargas;
    private final DesembolsoDePrueba retiros;
    private final InteresEnLaBilletera interes;

    public SimulacionDeOperacion(
            OrdenesPorSimular ordenes,
            PagoDeRecargaDePrueba recargas,
            DesembolsoDePrueba retiros,
            InteresEnLaBilletera interes) {
        this.ordenes = ordenes;
        this.recargas = recargas;
        this.retiros = retiros;
        this.interes = interes;
    }

    public boolean simulaRecargas() {
        return recargas.disponible();
    }

    public boolean simulaRetiros() {
        return retiros.disponible();
    }

    /** Repetirla devuelve lo mismo y no acredita dos veces. */
    public void acreditarRecarga(UUID ordenId, String ip, ContextoSesion ctx) {
        ordenes.tomar(Clase.RECARGA, ordenId, "PAGADA", ip, ctx);
        recargas.pagar(ordenId, ReglasDeEjecucion.comoOperacion(ctx));
    }

    /** La orden queda rechazada: ni saldo ni asiento. */
    public void rechazarRecarga(UUID ordenId, String ip, ContextoSesion ctx) {
        // Antes de mover nada queda lo que se PIDIO; que quedo rechazada se anota recien cuando paso.
        var orden = ordenes.tomar(Clase.RECARGA, ordenId, "RECHAZO_PEDIDO", ip, ctx);
        recargas.rechazar(ordenId, ReglasDeEjecucion.comoOperacion(ctx));
        ordenes.anotarResultado(Clase.RECARGA, orden, "RECHAZADA", ip, ctx);
    }

    /** El retiro queda pagado o rechazado; uno que ya termino de otra manera no cambia (AP-CU11-19). */
    public void terminarRetiro(UUID ordenId, boolean pagado, String ip, ContextoSesion ctx) {
        ordenes.negocioDelRetiro(ordenId, ctx)
                .ifPresent(negocio -> interes.exigirNegocioAjenoAlSimular(negocio, ctx.usuarioId()));
        var orden = ordenes.tomar(Clase.RETIRO, ordenId, pagado ? "PAGADA" : "RECHAZADA", ip, ctx);
        retiros.terminarDeOtraPersona(ordenId, orden.estado(), pagado, ctx);
    }
}
