package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.Firmeza;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ConstanciasDeAviso;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lee los hechos de un expediente y le pregunta a {@link Firmeza} si ya se puede sancionar. Corre dentro de la
 * transaccion del caso de uso que sanciona (la lectura y la escritura ven el mismo estado).
 */
@Component
public class FirmezaDelExpediente {

    private final ExpedienteRepositorio expedientes;
    private final ApelacionRepositorio apelaciones;
    private final ConstanciasDeAviso constancias = new ConstanciasDeAviso();

    public FirmezaDelExpediente(ExpedienteRepositorio expedientes, ApelacionRepositorio apelaciones) {
        this.expedientes = expedientes;
        this.apelaciones = apelaciones;
    }

    /** Hasta cuando puede presentar su descargo. Vacio: no consta el aviso y el plazo no corre (R-GAR-21). */
    public Optional<OffsetDateTime> limiteDeDescargo(DSLContext dsl, UUID expedienteId) {
        return constancias.limite(dsl, expedienteId, Tipo.DESCARGO_HABILITADO);
    }

    /** Hasta cuando puede apelar el rechazo. Vacio: no hay rechazo avisado y el plazo no corre (R-GAR-21). */
    public Optional<OffsetDateTime> limiteDeApelacion(DSLContext dsl, UUID expedienteId) {
        return constancias.limite(dsl, expedienteId, Tipo.DESCARGO_RESUELTO);
    }

    /** Su apelacion se rechazo con el plazo frenado y falta avisarle (R-GAR-22). */
    public boolean rechazoPorAvisar(DSLContext dsl, UUID expedienteId) {
        return apelaciones.rechazoPorAvisar(dsl, expedienteId);
    }

    public Situacion de(DSLContext dsl, ExpedienteRepositorio.Expediente expediente, OffsetDateTime ahora) {
        return Firmeza.de(hechosDe(dsl, expediente), ahora);
    }

    /** Los hechos guardados del expediente (H3.S7.M3: tambien los lee {@link ResolucionDelAtraso}). */
    public Firmeza.Hechos hechosDe(DSLContext dsl, ExpedienteRepositorio.Expediente expediente) {
        var descargo = apelaciones.descargoDe(dsl, expediente.id());
        var apelacion = apelaciones.apelacionDe(dsl, expediente.id());
        return new Firmeza.Hechos(
                expedientes.estadoCorriente(dsl, expediente.id()),
                limiteDeDescargo(dsl, expediente.id()).orElse(null),
                descargo.map(ApelacionRepositorio.VistaDelDescargo::estado).orElse(null),
                limiteDeApelacion(dsl, expediente.id()).orElse(null),
                apelacion
                        .map(a -> rechazoPorAvisar(dsl, expediente.id())
                                ? "EN_REVISION" // hasta que conste que se entero cuenta como sin resolver: no deja
                                // firme
                                : a.estado())
                        .orElse(null));
    }

    public Situacion de(DSLContext dsl, UUID expedienteId, OffsetDateTime ahora) {
        return expedientes.ver(dsl, expedienteId).map(e -> de(dsl, e, ahora)).orElse(Situacion.TERMINADO);
    }
}
