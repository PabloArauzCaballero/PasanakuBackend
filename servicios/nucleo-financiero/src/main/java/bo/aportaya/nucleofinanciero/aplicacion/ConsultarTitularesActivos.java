package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.TitularesActivosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-34 · a quienes avisar un precio nuevo: las personas con billetera activa, por paginas. Solo la identidad de servicio
 * {@code SERVICIO_NOTIFICACIONES}: la ruta lo exige con {@code @Permiso} y esta clase lo vuelve a exigir.
 */
@Service
public class ConsultarTitularesActivos {

    public static final String SERVICIO = "SERVICIO_NOTIFICACIONES";

    private static final CodigoError SOLO_SERVICIO = CodigoError.de(34, 12);

    private final Datos datos;
    private final TitularesActivosRepositorio titulares;

    public ConsultarTitularesActivos(Datos datos, TitularesActivosRepositorio titulares) {
        this.datos = datos;
        this.titulares = titulares;
    }

    /** @param siguiente vacio en la ultima pagina */
    public record Pagina(List<UUID> titulares, Optional<UUID> siguiente) {}

    @Transactional(readOnly = true)
    public Pagina pagina(Optional<UUID> despuesDe, int limite, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO, SOLO_SERVICIO);
        // Una de mas: asi se sabe si queda otra pagina sin anunciar una vacia.
        List<UUID> filas = datos.conContexto(
                ctx, dsl -> Datos.comoSistema(dsl, () -> titulares.despuesDe(dsl, despuesDe, limite + 1)));
        if (filas.size() <= limite) {
            return new Pagina(filas, Optional.empty());
        }
        List<UUID> pagina = filas.subList(0, limite);
        return new Pagina(List.copyOf(pagina), Optional.of(pagina.getLast()));
    }
}
