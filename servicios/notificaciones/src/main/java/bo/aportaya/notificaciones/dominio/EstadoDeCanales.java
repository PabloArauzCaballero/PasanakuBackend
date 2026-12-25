package bo.aportaya.notificaciones.dominio;

import bo.aportaya.notificaciones.dominio.EleccionDeProveedor.Candidato;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * L11 · Why a channel does not send, instead of a bare «no disponible». Pure.
 *
 * <ul>
 *   <li>{@code SIN_CONFIGURAR}: no provider row declares the channel.
 *   <li>{@code SIMULADO}: there are rows, but the adapter that would carry the channel is the simulator: nothing leaves.
 *   <li>{@code INACTIVO}: a real adapter is connected but every row for the channel is inactive.
 *   <li>{@code ACTIVO}: a real adapter and at least one active row.
 * </ul>
 *
 * <p>IN_APP is not listed: the inbox is internal and does not go through a provider.
 */
public final class EstadoDeCanales {

    private EstadoDeCanales() {}

    public enum Estado {
        SIN_CONFIGURAR,
        SIMULADO,
        INACTIVO,
        ACTIVO
    }

    public record DeCanal(Canal canal, Estado estado, int activos, int inactivos) {}

    /** {@code reales}: the channels whose adapter is a real integration in this environment. */
    public static List<DeCanal> de(List<Candidato> proveedores, Set<Canal> reales) {
        return Arrays.stream(Canal.values())
                .filter(c -> c != Canal.IN_APP)
                .map(c -> estado(c, proveedores, reales.contains(c)))
                .toList();
    }

    private static DeCanal estado(Canal canal, List<Candidato> proveedores, boolean real) {
        List<Candidato> suyos = proveedores.stream()
                .filter(p -> p.canalesSoportados().contains(canal.name()))
                .toList();
        int activos = (int) suyos.stream().filter(Candidato::activo).count();
        int inactivos = suyos.size() - activos;
        Estado estado;
        if (suyos.isEmpty()) {
            estado = Estado.SIN_CONFIGURAR;
        } else if (!real) {
            estado = Estado.SIMULADO;
        } else if (activos == 0) {
            estado = Estado.INACTIVO;
        } else {
            estado = Estado.ACTIVO;
        }
        return new DeCanal(canal, estado, activos, inactivos);
    }
}
