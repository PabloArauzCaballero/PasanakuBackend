package bo.aportaya.identidad.infraestructura;

import java.security.SecureRandom;
import java.util.Locale;

/** El codigo de siempre: seis digitos de {@link SecureRandom}. Es el unico que existe en produccion. */
final class CodigoDeCorreoAleatorio implements GeneradorDeCodigoDeCorreo {

    private final SecureRandom azar = new SecureRandom();

    @Override
    public String nuevo() {
        return String.format(Locale.ROOT, "%06d", azar.nextInt(1_000_000));
    }
}
