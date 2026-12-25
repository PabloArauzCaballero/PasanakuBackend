package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.RecaudoDiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cuantas excepciones de conciliacion siguen abiertas en un grupo y un periodo (CU-72 de {@code transparencia},
 * F4.L5.M52, R-BIL-12). Transparencia no lee este esquema (regla 98.1.1): pregunta y recibe un numero.
 *
 * <p>Solo la identidad de servicio {@code SERVICIO_TRANSPARENCIA} (o el propio backend): la ruta lo exige con
 * {@code @Permiso} y esta clase lo repite por el rol del contexto (AP-CU72-09). El periodo es acotado (AP-CU72-10).
 */
@Service
public class ConsultarExcepcionesDelGrupo {

    static final String SERVICIO_TRANSPARENCIA = "SERVICIO_TRANSPARENCIA";
    static final Duration PERIODO_MAXIMO = Duration.ofDays(366);

    private final Datos datos;
    private final RecaudoDiarioRepositorio recaudos;

    public ConsultarExcepcionesDelGrupo(Datos datos, RecaudoDiarioRepositorio recaudos) {
        this.datos = datos;
        this.recaudos = recaudos;
    }

    @Transactional(readOnly = true)
    public int abiertas(UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta, ContextoSesion ctx) {
        if (!ctx.esSistema() && !SERVICIO_TRANSPARENCIA.equals(ctx.rol())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(72, 9),
                    "Esta operacion solo la ejecuta el servicio " + SERVICIO_TRANSPARENCIA + ".");
        }
        if (!hasta.isAfter(desde) || Duration.between(desde, hasta).compareTo(PERIODO_MAXIMO) > 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(72, 10), "El periodo debe ser un intervalo positivo de a lo sumo 366 dias.");
        }
        return datos.conContexto(ctx, dsl -> recaudos.excepcionesAbiertasDelGrupo(dsl, grupoId, desde, hasta));
    }
}
