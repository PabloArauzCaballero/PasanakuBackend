package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Lo que la persona confirmo: ESTE acto, ESTA billetera, ESTE destino, ESTE importe y ESTA clave. {@code identidad} firma la
 * {@link #huella()} y aca se rehace con lo que se va a hacer. El texto y el algoritmo son un contrato
 * (contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json).
 *
 * <p>La billetera la declara quien paga y este servicio no la comprueba: solo sirve para rehacer la firma. De que billetera sale
 * la plata lo decide {@code nucleo-financiero}, por la persona de la sesion.
 */
public record LigaduraDePago(
        ActoConfirmado acto, UUID cuentaBilleteraId, UUID destinoId, Dinero importe, String clave) {

    public String huella() {
        String texto = String.join(
                "|",
                acto.version(),
                cuentaBilleteraId.toString(),
                destinoId.toString(),
                importe.monto().setScale(2, RoundingMode.UNNECESSARY).toPlainString(),
                importe.moneda().name(),
                clave);
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("SHA-256 no disponible", imposible);
        }
    }
}
