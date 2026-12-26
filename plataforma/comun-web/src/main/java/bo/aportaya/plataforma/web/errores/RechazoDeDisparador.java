package bo.aportaya.plataforma.web.errores;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Deja en la bitacora que regla rechazo una escritura desde un disparador ({@code RAISE EXCEPTION}, {@code P0001}).
 *
 * <p>No trae nombre de restriccion: su texto empieza con la regla ({@code R-XXX-nn}) y sigue con valores de la fila. Se
 * anota solo el codigo y desde donde se escribio; el resto del texto nunca (regla 90.2.1).
 */
final class RechazoDeDisparador {

    static final String SQLSTATE = "P0001";

    private static final Logger BITACORA = LoggerFactory.getLogger(RechazoDeDisparador.class);
    private static final Pattern REGLA = Pattern.compile("^(?:[A-Z]+: +)?(R-[A-Z]{3}-[0-9]{2})(?![0-9A-Za-z])");

    /**
     * Las que cuidan el libro y lo que solo se agrega. Ninguna entrada deberia hacerlas saltar: si saltan, la falla es
     * nuestra y se anota como error.
     */
    private static final Set<String> NUESTRAS = Set.of("R-AUD-01", "R-AUD-05", "R-AUD-12", "R-BIL-01", "R-REP-03");

    private RechazoDeDisparador() {}

    /** Lo anota si es de un disparador; {@code false} si no lo es y lo tiene que anotar quien llama. */
    static boolean anotado(String sqlState, String mensajeDelDriver, RuntimeException e) {
        if (!SQLSTATE.equals(sqlState)) {
            return false;
        }
        String regla = reglaDe(mensajeDelDriver);
        if (NUESTRAS.contains(regla)) {
            BITACORA.error("salto una regla que ninguna entrada deberia tocar: regla={} {}", regla, RastroSeguro.de(e));
        } else {
            BITACORA.warn("una regla de la base rechazo la escritura: regla={} {}", regla, RastroSeguro.de(e));
        }
        return true;
    }

    static String reglaDe(String mensajeDelDriver) {
        Matcher m = REGLA.matcher(mensajeDelDriver == null ? "" : mensajeDelDriver);
        return m.find() ? m.group(1) : "desconocida";
    }
}
