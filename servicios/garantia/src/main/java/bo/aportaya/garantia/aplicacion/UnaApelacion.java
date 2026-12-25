package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * H3.S6.M2 · una apelacion como la lee quien resuelve. No trae al imputado ni a quien resolvio el descargo: solo dice si
 * QUIEN PREGUNTA esta impedido. La regla la hacen cumplir {@link ApelacionDelDescargo} y el trigger R-GAR-17.
 */
public record UnaApelacion(
        UUID expedienteId,
        String codigoExpediente,
        String tipo,
        String severidad,
        Dinero montoInvolucrado,
        String estado,
        String argumento,
        OffsetDateTime presentadaEn,
        OffsetDateTime resolverAntesDe,
        String resolucion,
        OffsetDateTime resueltaEn,
        Optional<Impedimento> impedimento) {

    public enum Impedimento {
        ES_EL_IMPUTADO,
        RESOLVIO_EL_DESCARGO
    }

    static UnaApelacion de(LecturaDeExpedientes.Apelacion a, UUID quienPregunta) {
        return new UnaApelacion(
                a.expedienteId(),
                a.codigoExpediente(),
                a.tipo(),
                a.severidad(),
                a.montoInvolucrado(),
                a.estado(),
                a.argumento(),
                a.presentadaEn(),
                a.resolverAntesDe(),
                a.resolucion(),
                a.resueltaEn(),
                impedimento(a, quienPregunta));
    }

    /** En el mismo orden en que lo comprueba quien resuelve: primero el imputado (AP-CU25-05), despues AP-CU25-09. */
    private static Optional<Impedimento> impedimento(LecturaDeExpedientes.Apelacion a, UUID quienPregunta) {
        if (quienPregunta.equals(a.usuarioId())) {
            return Optional.of(Impedimento.ES_EL_IMPUTADO);
        }
        return quienPregunta.equals(a.descargoResueltoPor())
                ? Optional.of(Impedimento.RESOLVIO_EL_DESCARGO)
                : Optional.empty();
    }
}
