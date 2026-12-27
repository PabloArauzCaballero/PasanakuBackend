package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** El pago de retiros contra el proveedor ficticio local; mismas guardas que las recargas. */
@Component
@ConditionalOnProperty(name = "aportaya.retiro.desembolso.modo", havingValue = "proveedor", matchIfMissing = true)
public class RetirosProveedorSimulado implements ProveedorDeRetiros {

    private final ClienteProveedorSimulado cliente;

    public RetirosProveedorSimulado(
            @Value("${aportaya.proveedor.modo:deshabilitado}") String modo,
            @Value("${aportaya.ambiente:desarrollo}") String ambiente,
            @Value("${aportaya.proveedor.url:http://127.0.0.1:4020}") URI base,
            @Value("${aportaya.proveedor.api-key:}") String apiKey,
            @Value("${aportaya.proveedor.firma-secreto:}") String secreto,
            @Value("${aportaya.proveedor.timeout:PT5S}") Duration timeout) {
        this.cliente = new ClienteProveedorSimulado("RETIRO", modo, ambiente, base, apiKey, secreto, timeout);
    }

    @Override
    public boolean habilitado() {
        return cliente.habilitado();
    }

    /** El simulador no sabe de cuentas: a un banco real el adaptador le resuelve el destino. */
    @Override
    public void pedir(Salida salida) {
        cliente.enviar(salida.clave(), salida.importe());
    }

    @Override
    public Optional<Respuesta> consultar(UUID operacionId) {
        return cliente.consultar(operacionId).map(r -> {
            Estado estado =
                    switch (r.estado()) {
                        case "CONFIRMADO" -> Estado.PAGADA;
                        case "RECHAZADO" -> Estado.RECHAZADA;
                        default -> Estado.EN_CURSO;
                    };
            return new Respuesta(
                    r.referencia(),
                    r.transaccionProveedor().toString(),
                    r.monto(),
                    estado,
                    estado == Estado.RECHAZADA ? Optional.of(MotivoDeRechazo.SIN_EXPLICAR) : Optional.empty(),
                    Optional.ofNullable(r.liquidadaEn()));
        });
    }
}
