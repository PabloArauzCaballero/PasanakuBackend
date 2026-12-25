package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import bo.aportaya.nucleofinanciero.dominio.puertos.SimuladorDeDesembolso;
import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * El proveedor de desembolso de PRUEBA. Contesta como uno real: al instruirlo deja la operacion PENDIENTE y recien
 * {@link #terminar} dice si pago o rechazo. No mueve saldo: eso lo hace el camino de siempre al leer la respuesta.
 *
 * <p>Exige las DOS cosas: un perfil de prueba y {@code RETIRO_DESEMBOLSO_MODO=prueba}; con el flag en otro perfil el
 * proceso no arranca ({@link GuardiaDeSimulaciones}). Estado en memoria: tras un reinicio no conoce las referencias y el
 * despacho las vuelve a instruir, igual que con un proveedor que nunca las recibio.
 */
@Component
@Profile(PerfilDePrueba.SI)
@ConditionalOnProperty(name = "aportaya.retiro.desembolso.modo", havingValue = "prueba")
public class DesembolsosProveedorLocal implements ProveedorDeRetiros, SimuladorDeDesembolso {

    private final ConcurrentHashMap<UUID, Confirmacion> operaciones = new ConcurrentHashMap<>();

    @Override
    public boolean habilitado() {
        return true;
    }

    @Override
    public void instruir(UUID referencia, Dinero neto) {
        Objects.requireNonNull(neto, "neto");
        operaciones.putIfAbsent(referencia, new Confirmacion(referencia, UUID.randomUUID(), neto, "PENDIENTE", null));
    }

    @Override
    public Optional<Confirmacion> consultar(UUID referencia) {
        return Optional.ofNullable(operaciones.get(referencia));
    }

    @Override
    public boolean terminar(UUID referencia, boolean pagado) {
        String estado = pagado ? "CONFIRMADO" : "RECHAZADO";
        var fin = operaciones.computeIfPresent(
                referencia,
                (ref, actual) -> "PENDIENTE".equals(actual.estado())
                        ? new Confirmacion(
                                ref,
                                actual.transaccionProveedor(),
                                actual.monto(),
                                estado,
                                pagado ? OffsetDateTime.now(ZoneOffset.UTC) : null)
                        : actual);
        return fin != null && estado.equals(fin.estado());
    }
}
