package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import bo.aportaya.nucleofinanciero.dominio.puertos.SimuladorDeDesembolso;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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

    private final ConcurrentHashMap<UUID, Respuesta> operaciones = new ConcurrentHashMap<>();

    @Override
    public boolean habilitado() {
        return true;
    }

    @Override
    public void pedir(Salida salida) {
        operaciones.putIfAbsent(
                salida.clave(),
                new Respuesta(
                        salida.clave(),
                        UUID.randomUUID().toString(),
                        salida.importe(),
                        Estado.EN_CURSO,
                        Optional.empty(),
                        Optional.empty()));
    }

    @Override
    public Optional<Respuesta> consultar(UUID clave) {
        return Optional.ofNullable(operaciones.get(clave));
    }

    @Override
    public boolean terminar(UUID referencia, boolean pagado) {
        Estado estado = pagado ? Estado.PAGADA : Estado.RECHAZADA;
        var fin = operaciones.computeIfPresent(
                referencia,
                (clave, actual) -> actual.estado() == Estado.EN_CURSO
                        ? new Respuesta(
                                clave,
                                actual.referenciaDelBanco(),
                                actual.importe(),
                                estado,
                                pagado ? Optional.empty() : Optional.of(MotivoDeRechazo.SIN_EXPLICAR),
                                pagado ? Optional.of(OffsetDateTime.now(ZoneOffset.UTC)) : Optional.empty())
                        : actual);
        return fin != null && estado == fin.estado();
    }
}
