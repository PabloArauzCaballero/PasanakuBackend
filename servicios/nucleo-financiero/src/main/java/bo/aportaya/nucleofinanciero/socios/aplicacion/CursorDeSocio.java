package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.socios.dominio.MovimientoDeSocio.Cursor;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.UUID;

/**
 * El cursor opaco de las listas del socio: {@code (instante, id)} del ultimo devuelto, en base64url. Opaco para que el
 * cliente no arme uno a mano; uno ilegible es entrada invalida (422), nunca un 500 ni una pagina «desde el principio».
 */
final class CursorDeSocio {

    private CursorDeSocio() {}

    static String escribir(Cursor cursor) {
        String crudo = cursor.registradoEn().toString() + "|" + cursor.id();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(crudo.getBytes(StandardCharsets.UTF_8));
    }

    static Cursor leer(String opaco) {
        try {
            String crudo = new String(Base64.getUrlDecoder().decode(opaco), StandardCharsets.UTF_8);
            int corte = crudo.indexOf('|');
            return new Cursor(
                    OffsetDateTime.parse(crudo.substring(0, corte)), UUID.fromString(crudo.substring(corte + 1)));
        } catch (RuntimeException ilegible) {
            throw new ErrorDeNegocio(
                    CodigoError.de(148, 4), "El cursor no es valido: pedi la lista desde el principio.");
        }
    }
}
