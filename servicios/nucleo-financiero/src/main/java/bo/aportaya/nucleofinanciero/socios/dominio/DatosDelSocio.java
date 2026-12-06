package bo.aportaya.nucleofinanciero.socios.dominio;

import java.text.Normalizer;
import java.util.Locale;
import java.util.UUID;

/**
 * Puerto: la razon social y el NIT del socio, que son de publicidad (ADR-065). Se piden con el token de QUIEN opera
 * ({@code verExpedienteDeSocio} para el operador, {@code verPerfilDelPortal} para el ADMIN): publicidad decide si esa
 * persona los puede ver. Brecha B-L2-2: {@code consultarRepresentacion} no los trae.
 *
 * <p>Tres respuestas: identificado, no existe (404) y no se pudo saber — esta ultima nunca se toma como «coincide»:
 * quien registra recibe 503 y no se escribe nada (falla cerrado).
 */
public interface DatosDelSocio {

    Respuesta consultar(UUID socioId, QuienOpera quien, String tokenDeQuienPide);

    sealed interface Respuesta permits Identificado, NoExiste, NoVerificable {}

    record Identificado(String razonSocial, String nit) implements Respuesta {

        /**
         * El titular declarado es el socio: misma razon social (sin distinguir mayusculas, acentos ni espacios de mas) y
         * mismo NIT (solo sus digitos). Cualquier otra diferencia es otro titular (422 AP-CU149-05).
         */
        public boolean esTitular(String titularNombre, String titularDocumento) {
            return normalizado(razonSocial).equals(normalizado(titularNombre))
                    && !digitos(nit).isEmpty()
                    && digitos(nit).equals(digitos(titularDocumento));
        }

        static String normalizado(String texto) {
            if (texto == null) {
                return "";
            }
            String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
            return sinAcentos.strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        }

        static String digitos(String texto) {
            return texto == null ? "" : texto.replaceAll("\\D", "");
        }
    }

    record NoExiste() implements Respuesta {}

    record NoVerificable(String causa) implements Respuesta {}
}
