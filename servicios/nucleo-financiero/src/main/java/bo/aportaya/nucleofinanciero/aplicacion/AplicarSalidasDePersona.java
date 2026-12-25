package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.OrigenDeSalidas;
import bo.aportaya.nucleofinanciero.infraestructura.SalidasDePersonaRepositorio;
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
 * Aplica {@code cumplimiento.salidas_actualizadas}: si una persona puede sacar dinero de sus billeteras
 * (contratos/pactos/cumplimiento-nucleo-financiero-salidas-actualizadas.json).
 *
 * <p>Una vez por evento y en el orden en que se decidio: uno viejo que llega tarde no pisa al nuevo. No hace falta que la
 * persona ya tenga billetera. Lo que entra a la billetera no cambia. En la misma transaccion avisa si sus plazos de pago quedan
 * detenidos ({@link PlazosDePersonas}).
 */
@Service
public class AplicarSalidasDePersona {

    public static final String CONSUMIDOR = "nucleo-financiero.salidas-de-persona";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e6");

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
    private final SalidasDePersonaRepositorio salidas;
    private final PlazosDePersonas plazos;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("nucleo_financiero");

    public AplicarSalidasDePersona(
            Datos datos, SalidasDePersonaRepositorio salidas, PlazosDePersonas plazos, Reloj reloj) {
        this.datos = datos;
        this.salidas = salidas;
        this.plazos = plazos;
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
            var cambio = salidas.aplicar(
                    dsl,
                    e.usuarioId(),
                    e.origen(),
                    e.habilitadas(),
                    e.decididaEn(),
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            if (!cambio.aplicado()) {
                return Resultado.ANTERIOR;
            }
            // Solo si cambio el total: con dos origenes, que uno la libere no reanuda nada mientras el otro la detenga.
            cambio.plazoDecididoEn()
                    .ifPresent(cuando -> plazos.avisar(dsl, e.usuarioId(), cambio.puede(), cuando, e.correlationId()));
            return Resultado.APLICADO;
        });
    }
}
