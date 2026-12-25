package bo.aportaya.identidad.dominio;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * F1.L4.M17 · lo que el segundo factor de UN retiro confirma: ESTA cuenta, ESTE destino, ESTE monto con su moneda y ESTA clave
 * de idempotencia. Identidad firma la {@link #huella()} en el claim {@code ligadura} de la evidencia y
 * {@code nucleo-financiero} la recalcula con el retiro que va a ejecutar: un monto, un destino o una clave distintos la
 * rechazan (contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json).
 *
 * <p>Desde 2.7.0 la misma forma sirve a los otros actos de una persona que mueven plata: PAGO_QR, TRANSFERENCIA y COMPRA. En
 * ellos {@code destinoId} es el {@code destinoDeConfirmacion} que entrega nucleo-financiero. El nombre de la clase se conserva.
 *
 * <p>Desde 2.9.0, CUENTA_DESTINO: la persona dice en que cuenta cobra. No mueve plata (monto 0.00); los cinco campos los arma y
 * los verifica {@code entregas}.
 * <p>Desde 2.27.0, tambien PAGO_CUOTA ({@code destinoId} = la obligacion; la verifica {@code aportes}), PAGO_AUTOMATICO (la
 * participacion) y COMPRA_EN_MERCADO ({@code destinoId} = la oferta).
 *
 * <p>El texto canonico y el algoritmo son un contrato entre los dos servicios, con el mismo vector de prueba fijo de los dos
 * lados: {@code retiro-v1|cuenta|destino|monto|moneda|clave}, SHA-256 en hexadecimal minuscula. El importe viaja como cadena
 * decimal exacta con dos decimales (regla 91.1.1): nunca float.
 */
public record LigaduraDeRetiro(
        String proposito, UUID cuentaId, UUID destinoId, BigDecimal monto, Moneda moneda, String clave) {

    /**
     * El primer campo del texto canonico, por proposito: lo firmado para uno nunca vale para otro. El de RETIRO no cambio.
     * Cambiar cualquiera exige version nueva y convivencia (regla 98.1.3).
     */
    private static final Map<String, String> VERSION_POR_PROPOSITO = Map.of(
            "RETIRO", "retiro-v1",
            "PAGO_QR", "pago-qr-v1",
            "TRANSFERENCIA", "transferencia-v1",
            "COMPRA", "compra-v1",
            "PAGO_CUOTA", "cuota-v1",
            "PAGO_AUTOMATICO", "pago-automatico-v1",
            "COMPRA_EN_MERCADO", "mercado-v1",
            "CUENTA_DESTINO", "cuenta-destino-v1");

    /** Los propositos de una persona que mueven plata, o deciden adonde va, y se ligan a cuenta, destino, monto, moneda y clave. */
    public static final Set<String> PROPOSITOS = VERSION_POR_PROPOSITO.keySet();

    /** Nacieron ligados: sin ligadura no se abren. Solo RETIRO conserva la convivencia con la evidencia v1. */
    public static boolean obligatoriaPara(String proposito) {
        return PROPOSITOS.contains(proposito) && !"RETIRO".equals(proposito);
    }

    private static final Map<String, String> AUDIENCIA_POR_PROPOSITO = Map.of(
            "PAGO_CUOTA", "aportaya-aportes",
            "PAGO_AUTOMATICO", "aportaya-aportes",
            "CUENTA_DESTINO", "aportaya-entregas");

    /**
     * A que servicio va dirigida la evidencia: al que ejecuta el acto. La cuota, tambien la automatica, es de {@code aportes}; la
     * cuenta donde se cobra, de {@code entregas}; lo demas, el que diga la configuracion (nucleo-financiero).
     */
    public static String audienciaDe(String proposito, String deLosDemas) {
        return AUDIENCIA_POR_PROPOSITO.getOrDefault(proposito, deLosDemas);
    }

    private static final Pattern MONTO = Pattern.compile("^\\d{1,12}\\.\\d{2}$");

    /** La clave de idempotencia del retiro: la misma que viaja en la cabecera {@code Idempotency-Key}. */
    private static final Pattern CLAVE = Pattern.compile("^[A-Za-z0-9._:-]{1,80}$");

    public LigaduraDeRetiro {
        if (proposito == null
                || !PROPOSITOS.contains(proposito)
                || cuentaId == null
                || destinoId == null
                || monto == null
                || moneda == null
                || clave == null
                || !MONTO.matcher(monto.toPlainString()).matches()
                || !CLAVE.matcher(clave).matches()) {
            throw invalida(
                    "La ligadura de un retiro lleva cuenta, destino, monto exacto con dos decimales, moneda y clave.");
        }
    }

    /**
     * Todo-o-nada: sin ningun campo no hay ligadura (convivencia); con alguno, tienen que venir los cinco y ser coherentes.
     */
    public static java.util.Optional<LigaduraDeRetiro> de(
            String proposito, String cuenta, String destino, String monto, String moneda, String clave) {
        boolean alguno = cuenta != null || destino != null || monto != null || moneda != null || clave != null;
        if (!alguno) {
            return java.util.Optional.empty();
        }
        if (proposito == null || !PROPOSITOS.contains(proposito)) {
            throw invalida("Ese proposito no se liga a una cuenta, un destino y un monto.");
        }
        if (cuenta == null || destino == null || monto == null || moneda == null || clave == null) {
            throw invalida("La ligadura de un retiro lleva cuenta, destino, monto, moneda y clave, los cinco.");
        }
        Moneda laMoneda;
        try {
            laMoneda = Moneda.valueOf(moneda);
        } catch (IllegalArgumentException malFormada) {
            throw invalida("La moneda tiene que ser un codigo ISO-4217 admitido.");
        }
        if (!MONTO.matcher(monto).matches()) {
            throw invalida("El monto va como cadena decimal con dos decimales, sin signo.");
        }
        return java.util.Optional.of(new LigaduraDeRetiro(
                proposito, canonico(cuenta), canonico(destino), new BigDecimal(monto), laMoneda, clave));
    }

    private static UUID canonico(String id) {
        try {
            UUID u = UUID.fromString(id);
            if (u.toString().equals(id)) {
                return u;
            }
        } catch (IllegalArgumentException malFormado) {
            // cae al rechazo de abajo
        }
        throw invalida("La cuenta y el destino tienen que ser UUID.");
    }

    String canonico() {
        return String.join(
                "|",
                VERSION_POR_PROPOSITO.get(proposito),
                cuentaId.toString(),
                destinoId.toString(),
                monto.toPlainString(),
                moneda.name(),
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

    private static ErrorDeNegocio invalida(String mensaje) {
        return new ErrorDeNegocio(AtaduraDeEvidencia.ATADURA_INVALIDA, mensaje);
    }
}
