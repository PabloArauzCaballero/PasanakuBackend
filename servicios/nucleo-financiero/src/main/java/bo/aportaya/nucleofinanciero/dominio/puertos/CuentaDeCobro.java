package bo.aportaya.nucleofinanciero.dominio.puertos;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto: la cuenta de cobro de quien pide, que es de {@code entregas} (CU-18). Un retiro solo sale hacia ella.
 *
 * <p>Se pregunta en CADA retiro y no se guarda como verdad: si la cuenta cambio o la rechazaron hace un minuto, una copia
 * local diria que si (regla 98.4.2). Tres respuestas: la cuenta, no tiene ninguna, y <b>no se pudo saber</b>. La tercera
 * nunca se confunde con las otras: sin respuesta no se retiene nada.
 */
public interface CuentaDeCobro {

    /** La de la sesion en curso: la persona sale de su token, nunca de un parametro. */
    Respuesta deQuienPide();

    sealed interface Respuesta permits Cuenta, SinCuenta, NoVerificable {}

    /** Solo el enmascarado: ni el numero, ni el titular, ni su documento salen de {@code entregas}. */
    record Cuenta(
            UUID id,
            String entidadFinanciera,
            String enmascarado,
            String moneda,
            String estado,
            Optional<OffsetDateTime> disponibleDesde)
            implements Respuesta {

        public boolean verificada() {
            return "VERIFICADA".equals(estado);
        }

        public boolean enEspera(OffsetDateTime ahora) {
            return disponibleDesde.filter(ahora::isBefore).isPresent();
        }
    }

    record SinCuenta() implements Respuesta {}

    /** {@code causa} es para la bitacora, sin datos de la persona. */
    record NoVerificable(String causa) implements Respuesta {}
}
