package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.OrigenDeSalidas;
import bo.aportaya.entregas.infraestructura.PagosAPersonaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 125 · aplica {@code cumplimiento.salidas_actualizadas}
 * (contratos/pactos/cumplimiento-nucleo-financiero-salidas-actualizadas.json): mientras la persona no tenga salidas, el pozo que
 * le toca no se paga. La entrega queda como estaba, con su dinero reservado, y el barrido la paga una vez cuando se levante.
 *
 * <p>Una vez por evento y en el orden en que se decidio. La orden que ya esta en el proveedor sigue su curso.
 */
@Service
public class AplicarSalidasDePersona {

    public static final String CONSUMIDOR = "entregas.salidas-de-persona";

    /** El proceso que atiende el evento: fijo, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000004a3");

    public enum Resultado {
        APLICADO,
        ANTERIOR,
        DUPLICADO
    }

    /** {@code decididaEn} se compara con lo ultimo de ese origen: cada servicio cuenta con su reloj. */
    public record SalidasActualizadas(
            UUID eventoId,
            UUID correlationId,
            OrigenDeSalidas origen,
            UUID usuarioId,
            boolean habilitadas,
            OffsetDateTime decididaEn) {}

    private final Datos datos;
    private final PagosAPersonaRepositorio pagos;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("entregas");

    public AplicarSalidasDePersona(Datos datos, PagosAPersonaRepositorio pagos, Reloj reloj) {
        this.datos = datos;
        this.pagos = pagos;
        this.reloj = reloj;
    }

    @Transactional
    public Resultado aplicar(SalidasActualizadas e) {
        var sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            boolean aplicado = pagos.aplicar(
                    dsl,
                    e.usuarioId(),
                    e.origen(),
                    e.habilitadas(),
                    e.decididaEn(),
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            return aplicado ? Resultado.APLICADO : Resultado.ANTERIOR;
        });
    }
}
