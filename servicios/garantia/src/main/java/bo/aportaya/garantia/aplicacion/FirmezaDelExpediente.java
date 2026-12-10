package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.Firmeza;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Lee los hechos de un expediente y le pregunta a {@link Firmeza} si ya se puede sancionar. Corre dentro de la
 * transaccion del caso de uso que sanciona (la lectura y la escritura ven el mismo estado).
 */
@Component
public class FirmezaDelExpediente {

    private final ExpedienteRepositorio expedientes;
    private final ApelacionRepositorio apelaciones;
    private final Duration plazoDeApelacion;

    public FirmezaDelExpediente(
            ExpedienteRepositorio expedientes,
            ApelacionRepositorio apelaciones,
            @Value("${aportaya.incumplimiento.plazo-de-apelacion}") Duration plazoDeApelacion) {
        this.expedientes = expedientes;
        this.apelaciones = apelaciones;
        this.plazoDeApelacion = plazoDeApelacion;
    }

    public Duration plazoDeApelacion() {
        return plazoDeApelacion;
    }

    public Situacion de(DSLContext dsl, ExpedienteRepositorio.Expediente expediente, OffsetDateTime ahora) {
        return Firmeza.de(hechosDe(dsl, expediente), plazoDeApelacion, ahora);
    }

    /** Los hechos guardados del expediente (H3.S7.M3: tambien los lee {@link ResolucionDelAtraso}). */
    public Firmeza.Hechos hechosDe(DSLContext dsl, ExpedienteRepositorio.Expediente expediente) {
        var descargo = apelaciones.descargoDe(dsl, expediente.id());
        var apelacion = apelaciones.apelacionDe(dsl, expediente.id());
        return new Firmeza.Hechos(
                expedientes.estadoCorriente(dsl, expediente.id()),
                expediente.fechaLimiteSubsanacion(),
                descargo.map(ApelacionRepositorio.VistaDelDescargo::estado).orElse(null),
                descargo.map(ApelacionRepositorio.VistaDelDescargo::resueltoEn).orElse(null),
                apelacion.map(ApelacionRepositorio.VistaDeLaApelacion::estado).orElse(null));
    }

    public Situacion de(DSLContext dsl, UUID expedienteId, OffsetDateTime ahora) {
        return expedientes.ver(dsl, expedienteId).map(e -> de(dsl, e, ahora)).orElse(Situacion.TERMINADO);
    }
}
