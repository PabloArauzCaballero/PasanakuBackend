package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.OperacionDelLibro;
import bo.aportaya.nucleofinanciero.infraestructura.OperacionesConfirmadasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-41 y CU-42 · las operaciones ya confirmadas, para la evaluacion que hace {@code cumplimiento}.
 *
 * <p>Solo la identidad de servicio {@code SERVICIO_CUMPLIMIENTO}: la ruta lo exige con {@code @Permiso} y esta clase lo
 * vuelve a exigir por el rol del contexto, como {@link ConsultarConsumoDeLimites}. Solo lectura; el tope de
 * filas por pagina lo valida el contrato.
 */
@Service
public class ConsultarOperacionesConfirmadas {

    private static final CodigoError SOLO_SERVICIO = CodigoError.de(41, 4);

    private final Datos datos;
    private final OperacionesConfirmadasRepositorio operaciones;

    public ConsultarOperacionesConfirmadas(Datos datos, OperacionesConfirmadasRepositorio operaciones) {
        this.datos = datos;
        this.operaciones = operaciones;
    }

    @Transactional(readOnly = true)
    public Optional<OperacionDelLibro> ver(UUID transaccionId, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, ConsultarConsumoDeLimites.SERVICIO_CUMPLIMIENTO, SOLO_SERVICIO);
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> operaciones.ver(dsl, transaccionId)));
    }

    /** Las operaciones en que esa persona participa desde ese instante; el titular de cada una va en su fila. */
    @Transactional(readOnly = true)
    public List<OperacionDelLibro> deLaPersona(
            UUID titularId, OffsetDateTime desde, long secuencia, int limite, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, ConsultarConsumoDeLimites.SERVICIO_CUMPLIMIENTO, SOLO_SERVICIO);
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> operaciones.deLaPersona(dsl, titularId, desde, secuencia, limite)));
    }

    @Transactional(readOnly = true)
    public List<OperacionDelLibro> despuesDe(long secuencia, int limite, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, ConsultarConsumoDeLimites.SERVICIO_CUMPLIMIENTO, SOLO_SERVICIO);
        return datos.conContexto(
                ctx, dsl -> Datos.comoSistema(dsl, () -> operaciones.despuesDe(dsl, secuencia, limite)));
    }
}
