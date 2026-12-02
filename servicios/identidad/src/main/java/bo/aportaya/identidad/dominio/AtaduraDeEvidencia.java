package bo.aportaya.identidad.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Step-up v2 (docs/auditoria-produccion/contratos/step-up-jwt.md §v2, R10-03): lo que el segundo factor de un OPERADOR
 * confirma. Con v1 la evidencia {@code ADMIN} decia "este operador paso un MFA"; con v2 dice "este operador confirma
 * ESTE acto sobre ESTE recurso por ESTE monto, en ESTE servicio". {@code identidad} firma estos valores tal cual los
 * recibe y cada consumidor los compara contra su pedido real (el monto lo lee de su base, nunca del cliente).
 *
 * <p>Se construye solo por {@link #de}, que valida todo-o-nada: o no viene ningun campo (v1, convivencia) o vienen los
 * cinco y son coherentes. Una atadura a medias no se firma: seria una evidencia que un consumidor podria leer como v1.
 *
 * @param monto cadena decimal exacta con dos decimales ({@code DECIMAL(14,2)}, regla 91.1.1): nunca float.
 */
public record AtaduraDeEvidencia(String audiencia, String acto, UUID recurso, BigDecimal monto, Moneda moneda) {

    /** AP-CU04-12 · la atadura pedida no es coherente con el contrato v2. */
    public static final CodigoError ATADURA_INVALIDA = CodigoError.de(4, 12);

    /** El unico proposito que admite atadura: los actos de operador (contrato §v2). */
    public static final String PROPOSITO = "ADMIN";

    /** Tabla del contrato §v2: cada acto se firma solo para la audiencia del servicio que lo ejecuta. */
    private static final Map<String, String> AUDIENCIA_DEL_ACTO = Map.of(
            "AUTORIZAR_ENTREGA", "aportaya-entregas",
            "EMITIR_DESEMBOLSO", "aportaya-entregas",
            "APROBAR_RETIRO", "aportaya-nucleo-financiero",
            "RECHAZAR_RETIRO", "aportaya-nucleo-financiero");

    /** {@code DECIMAL(14,2)} sin signo: el signo lo da la cuenta, no el numero (regla 91.2.2). */
    private static final Pattern MONTO = Pattern.compile("^\\d{1,12}\\.\\d{2}$");

    /**
     * Vacio si no vino ningun campo de atadura (pedido v1). Lanza {@code AP-CU04-12} si vino alguno y el conjunto no
     * es coherente: faltan campos, el proposito no es {@code ADMIN}, el acto no existe o no es de esa audiencia, el
     * recurso no es UUID, el monto no es una cadena decimal exacta o la moneda no esta en el catalogo.
     */
    public static Optional<AtaduraDeEvidencia> de(
            String proposito, String audiencia, String acto, String recurso, String monto, String moneda) {
        boolean alguno = audiencia != null || acto != null || recurso != null || monto != null || moneda != null;
        if (!alguno) {
            return Optional.empty();
        }
        if (audiencia == null || acto == null || recurso == null || monto == null || moneda == null) {
            throw invalida(
                    "Para confirmar una firma de operador hacen falta audiencia, acto, recurso, monto y moneda.");
        }
        if (!PROPOSITO.equals(proposito)) {
            throw invalida("Solo una firma de operador (ADMIN) se ata a un acto, un recurso y un monto.");
        }
        if (!audiencia.equals(AUDIENCIA_DEL_ACTO.get(acto))) {
            throw invalida("Ese acto no se firma para ese servicio.");
        }
        if (!MONTO.matcher(monto).matches()) {
            throw invalida("El monto va como cadena decimal con dos decimales, sin signo.");
        }
        UUID idDelRecurso;
        Moneda laMoneda;
        try {
            idDelRecurso = UUID.fromString(recurso);
            // UUID.fromString acepta formas cortas ("1-1-1-1-1"): solo vale la canonica, que es la que compara el
            // consumidor (recurso.toString().equals(claim)).
            if (!idDelRecurso.toString().equals(recurso)) {
                throw new IllegalArgumentException("no canonico");
            }
            laMoneda = Moneda.valueOf(moneda);
        } catch (IllegalArgumentException malFormado) {
            throw invalida("El recurso tiene que ser un UUID y la moneda un codigo ISO-4217 admitido.");
        }
        return Optional.of(new AtaduraDeEvidencia(audiencia, acto, idDelRecurso, new BigDecimal(monto), laMoneda));
    }

    /** El monto como se firma: la misma cadena exacta, con sus dos decimales. */
    public String montoFirmado() {
        return monto.toPlainString();
    }

    private static ErrorDeNegocio invalida(String mensaje) {
        return new ErrorDeNegocio(ATADURA_INVALIDA, mensaje);
    }
}
