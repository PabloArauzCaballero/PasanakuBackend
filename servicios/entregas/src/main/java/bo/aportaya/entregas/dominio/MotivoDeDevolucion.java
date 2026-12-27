package bo.aportaya.entregas.dominio;

import java.util.Set;

/**
 * Por que el banco devolvio la plata, en los codigos que ya usa el rechazo ({@link ReintentoDeDesembolso}). Un codigo que no
 * conocemos se guarda como {@code OTRO}: es texto ajeno y no viaja en eventos ni avisos.
 */
public final class MotivoDeDevolucion {

    public static final String OTRO = "OTRO";

    private MotivoDeDevolucion() {}

    public static String de(String codigoDelBanco) {
        return codigoDelBanco != null && ReintentoDeDesembolso.NO_EJECUTADA.contains(codigoDelBanco)
                ? codigoDelBanco
                : OTRO;
    }

    /** Los que no cambian esperando: a esa cuenta no se le vuelve a pagar. Incluye la cuenta que no admite abonos. */
    public static Set<String> impidenLaMismaCuenta() {
        return ReintentoDeDesembolso.NO_EJECUTADA;
    }
}
