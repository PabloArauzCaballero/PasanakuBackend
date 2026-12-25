package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/**
 * F1.L4.M17 · lo que el segundo factor de un retiro confirma: ESTE retiro y ningun otro. La evidencia step-up que emite
 * {@code identidad} lleva el claim {@code ligadura} = {@link #huella()} de la cuenta, el destino, el monto, la moneda y la
 * clave de idempotencia; aqui se recalcula con lo que el servidor realmente va a ejecutar y se compara.
 *
 * <p>Desde 3.0.0 la misma forma confirma los otros actos que mueven saldo ({@link Proposito}); en ellos {@code destinoId} es un
 * {@link DestinoDeConfirmacion}. El nombre de la clase se conserva: es el del pacto.
 *
 * <p>El algoritmo es un contrato entre servicios (contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json) y tiene un vector de
 * prueba fijo en los dos lados: cambiarlo en uno solo rompe el pacto, no la compilacion.
 */
public record LigaduraDeRetiro(Proposito proposito, UUID cuentaId, UUID destinoId, Dinero monto, String clave) {

    /** La de un retiro, como desde F1.L4.M17. */
    public LigaduraDeRetiro(UUID cuentaId, UUID destinoId, Dinero monto, String clave) {
        this(Proposito.RETIRO, cuentaId, destinoId, monto, clave);
    }

    public LigaduraDeRetiro {
        Objects.requireNonNull(proposito, "proposito");
        Objects.requireNonNull(cuentaId, "cuentaId");
        Objects.requireNonNull(destinoId, "destinoId");
        Objects.requireNonNull(monto, "monto");
        Objects.requireNonNull(clave, "clave");
    }

    /** El texto que se firma: campos en orden fijo, importe con dos decimales exactos y moneda ISO. */
    String canonico() {
        return String.join(
                "|",
                proposito.version(),
                cuentaId.toString(),
                destinoId.toString(),
                monto.monto().setScale(2, RoundingMode.UNNECESSARY).toPlainString(),
                monto.moneda().name(),
                clave);
    }

    /** SHA-256 en hexadecimal minuscula del texto canonico. */
    public String huella() {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(canonico().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("SHA-256 no disponible", imposible);
        }
    }
}
