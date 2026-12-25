package bo.aportaya.identidad.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * CU-134 · lo que notificaciones cuenta de un aviso. Cuando queda avisada la persona, y desde cuando corre su plazo, se
 * decide aca y no en quien manda el mensaje.
 */
public record AvisoDeMedida(UUID mensajeId, Hecho hecho, Optional<String> fuente, OffsetDateTime ocurridoEn) {

    public enum Hecho {
        VISTO_EN_BANDEJA,
        CORREO_ACEPTADO,
        CORREO_RECHAZADO
    }

    /** Cual de las dos formas hizo correr el plazo. */
    public enum Via {
        BANDEJA,
        CORREO
    }

    public enum Situacion {
        FALTA_EL_TEXTO,
        SIN_CONFIRMAR,
        CORREO_RECHAZADO,
        RECHAZADO_CON_DECISION
    }

    /** Un caso que espera aviso. Sin la persona ni la causal: para eso se abre el expediente, con su rastro. */
    public record SinAviso(
            UUID expedienteId, boolean cautelar, OffsetDateTime esperaDesde, int dias, Situacion situacion) {}

    public static Situacion situacion(boolean decidida, boolean textoListo, Optional<String> ultimoHecho) {
        if (decidida) {
            return Situacion.RECHAZADO_CON_DECISION;
        }
        if (!textoListo) {
            return Situacion.FALTA_EL_TEXTO;
        }
        return ultimoHecho.filter(Hecho.CORREO_RECHAZADO.name()::equals).isPresent()
                ? Situacion.CORREO_RECHAZADO
                : Situacion.SIN_CONFIRMAR;
    }
}
