package bo.aportaya.kyc.web;

import java.util.UUID;
import org.mockito.Mockito;

/** Los tokens de alta sinteticos que usan las pruebas con {@link ConDoblesDeUsuariosApi}. */
final class TokensDeAltaDePrueba {

    private TokensDeAltaDePrueba() {}

    /** El token de alta sintetico que la prueba le da a una persona. */
    static String tokenDeAltaDe(UUID usuario) {
        return "token-de-alta-sintetico-de-" + usuario;
    }

    /** Declara valido el token de alta de cada una de esas personas, y solo para ella. */
    static void aceptarTokensDe(TokenDeAltaFirmado doble, UUID... usuarios) {
        for (UUID usuario : usuarios) {
            Mockito.when(doble.valido(tokenDeAltaDe(usuario), usuario)).thenReturn(true);
        }
    }
}
