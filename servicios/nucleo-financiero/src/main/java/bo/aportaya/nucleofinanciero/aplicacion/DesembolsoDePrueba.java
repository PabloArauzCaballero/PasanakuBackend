package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.MiRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.SimuladorDeDesembolso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * «Simular desembolso»: el proveedor de prueba pasa a decir que pago o que rechazo, y el retiro termina por el camino de
 * siempre ({@link RetirosConProveedor}). Lo unico simulado es la respuesta del proveedor.
 *
 * <p>Solo el titular y solo su retiro. Despues de comprobarlo se sigue como sistema, igual que el despacho programado: el
 * pago lo registra el proveedor, no la persona.
 */
@Service
public class DesembolsoDePrueba {

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000014");

    private final ConsultarMisRetiros consulta;
    private final RetiroDeUnNegocio negocios;
    private final RetirosConProveedor retiros;
    private final Optional<SimuladorDeDesembolso> simulador;

    public DesembolsoDePrueba(
            ConsultarMisRetiros consulta,
            RetiroDeUnNegocio negocios,
            RetirosConProveedor retiros,
            ObjectProvider<SimuladorDeDesembolso> simulador) {
        this.consulta = consulta;
        this.negocios = negocios;
        this.retiros = retiros;
        this.simulador = Optional.ofNullable(simulador.getIfAvailable());
    }

    /** Falso donde no hay doble: ahi la operacion no existe. */
    public boolean disponible() {
        return simulador.isPresent();
    }

    public MiRetiro terminar(UUID ordenId, boolean pagado, ContextoSesion ctx) {
        var proveedor = simulador.orElseThrow(() -> new IllegalStateException("Sin proveedor de prueba."));
        var delNegocio = negocios.exigirAdmin(ordenId, ctx);
        var retiro = delNegocio ? negocios.ver(ordenId, ctx) : consulta.verPropio(ordenId, ctx);
        String pedido = pagado ? "PAGADA" : "RECHAZADA";
        if ("AUTORIZADA".equals(retiro.estado()) || "EN_PROCESO".equals(retiro.estado())) {
            ContextoSesion sistema = ContextoSesion.deSistema(PROCESO, ctx.traza());
            retiros.despachar(ordenId, sistema);
            proveedor.terminar(ordenId, pagado);
            retiros.resolver(ordenId, sistema);
            retiro = delNegocio ? negocios.ver(ordenId, ctx) : consulta.verPropio(ordenId, ctx);
        }
        if (!pedido.equals(retiro.estado())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(11, 19), "Ese retiro ya esta " + retiro.estado() + ": no cambia de final.");
        }
        return retiro;
    }
}
