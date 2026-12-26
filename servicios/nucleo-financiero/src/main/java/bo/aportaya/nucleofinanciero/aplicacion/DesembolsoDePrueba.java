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
 * <p>El titular, solo su retiro; un operador, solo el de otra persona ({@link SimulacionDeOperacion}). Despues de comprobarlo se sigue como sistema, igual que el despacho programado: el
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
        // Quien termina es el titular, o quien administra el negocio; un operador entra por terminarDeOtraPersona.
        boolean delNegocio = negocios.exigirAdmin(ordenId, ctx);
        var retiro = ver(ordenId, delNegocio, ctx);
        if (abierto(retiro.estado())) {
            responder(ordenId, pagado, ctx);
            retiro = ver(ordenId, delNegocio, ctx);
        }
        exigirFinal(retiro.estado(), pagado);
        return retiro;
    }

    /**
     * Para un operador: quien llama ya comprobo que la orden existe, que no es suya y que quedo el rastro. Al proveedor solo se
     * le contesta por una orden abierta: guardaria la respuesta, y saldria con ella cuando otra persona la autorizara.
     *
     * @param estado el de la orden al tomarla. Una abierta no vuelve atras.
     */
    void terminarDeOtraPersona(UUID ordenId, String estado, boolean pagado, ContextoSesion ctx) {
        if (!abierto(estado)) {
            exigirFinal(estado, pagado);
            return;
        }
        var desenlace = responder(ordenId, pagado, ctx);
        exigirFinal(
                switch (desenlace) {
                    case PAGADO -> "PAGADA";
                    case RECHAZADO -> "RECHAZADA";
                    case EN_PROCESO -> "EN_PROCESO";
                },
                pagado);
    }

    private RetirosConProveedor.Desenlace responder(UUID ordenId, boolean pagado, ContextoSesion ctx) {
        var proveedor = simulador.orElseThrow(() -> new IllegalStateException("Sin proveedor de prueba."));
        ContextoSesion sistema = ContextoSesion.deSistema(PROCESO, ctx.traza());
        retiros.despachar(ordenId, sistema);
        proveedor.terminar(ordenId, pagado);
        return retiros.resolver(ordenId, sistema).desenlace();
    }

    private MiRetiro ver(UUID ordenId, boolean delNegocio, ContextoSesion ctx) {
        return delNegocio ? negocios.ver(ordenId, ctx) : consulta.verPropio(ordenId, ctx);
    }

    private static boolean abierto(String estado) {
        return "AUTORIZADA".equals(estado) || "EN_PROCESO".equals(estado);
    }

    private static void exigirFinal(String estado, boolean pagado) {
        if (!(pagado ? "PAGADA" : "RECHAZADA").equals(estado)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(11, 19), "Ese retiro esta " + estado + ": no admite esa respuesta.");
        }
    }
}
