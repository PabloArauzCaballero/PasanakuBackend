package bo.aportaya.nucleofinanciero.socios.infraestructura;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * El numero de la cuenta del negocio no se guarda (R-SEG-01): se guarda HMAC-SHA256 con pimienta (64 hex, lo exige
 * {@code ck_instrumento_sin_pan}) y el enmascarado de los ultimos cuatro. Con el hash la base detecta la misma cuenta en
 * dos socios (R-BIL-35) sin poder reconstruirla. Sin pimienta configurada no se registra nada (falla cerrado, 503):
 * un hash sin secreto es reversible por fuerza bruta sobre 6 a 20 digitos.
 */
@Component
public class HuellaDeCuenta {

    private final byte[] pimienta;

    public HuellaDeCuenta(@Value("${aportaya.socios.cuentas.pimienta:${SOCIOS_CUENTAS_PIMIENTA:}}") String pimienta) {
        this.pimienta = pimienta == null ? new byte[0] : pimienta.strip().getBytes(StandardCharsets.UTF_8);
    }

    /** Vacio si no hay pimienta: quien llama responde 503 y no escribe. */
    public Optional<String> de(String numeroCuenta) {
        if (pimienta.length == 0) {
            return Optional.empty();
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pimienta, "HmacSHA256"));
            byte[] crudo = mac.doFinal(soloDigitos(numeroCuenta).getBytes(StandardCharsets.UTF_8));
            return Optional.of(HexFormat.of().formatHex(crudo));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 no disponible", e);
        }
    }

    /** {@code ****1234}: nunca mas de cuatro digitos a la vista (ck_instrumento_sin_pan prohibe nueve seguidos). */
    public static String enmascarado(String numeroCuenta) {
        String digitos = soloDigitos(numeroCuenta);
        return "****" + digitos.substring(Math.max(0, digitos.length() - 4));
    }

    static String soloDigitos(String numero) {
        return numero == null ? "" : numero.replaceAll("\\D", "");
    }
}
