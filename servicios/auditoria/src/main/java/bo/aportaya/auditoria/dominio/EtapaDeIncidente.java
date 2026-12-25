package bo.aportaya.auditoria.dominio;

import java.util.List;
import java.util.Optional;

/**
 * CU-159 · The stages of an operational incident, in order: DETECTADO, MITIGADO, POST_MORTEM, RESUELTO. Pure.
 *
 * <p>Only one step forward is allowed. Skipping a stage would leave no trace of when it was mitigated; going back
 * would rewrite history that the bitacora already holds. POST_MORTEM needs a root cause: a post mortem without one is
 * just a label.
 */
public final class EtapaDeIncidente {

    public static final String INICIAL = "DETECTADO";
    public static final String POST_MORTEM = "POST_MORTEM";
    public static final String RESUELTO = "RESUELTO";
    static final List<String> ORDEN = List.of(INICIAL, "MITIGADO", POST_MORTEM, RESUELTO);

    /** Why a requested step is rejected; empty when it is allowed. */
    public enum Rechazo {
        ETAPA_NO_ADMITIDA,
        CAUSA_RAIZ_REQUERIDA
    }

    private EtapaDeIncidente() {}

    /** The stage after {@code etapa}, empty for RESUELTO or an unknown value. */
    public static Optional<String> siguiente(String etapa) {
        int i = ORDEN.indexOf(etapa);
        return i < 0 || i == ORDEN.size() - 1 ? Optional.empty() : Optional.of(ORDEN.get(i + 1));
    }

    /** Whether {@code desde -> hacia} is allowed, given whether a root cause comes with it or is already stored. */
    public static Optional<Rechazo> evaluar(String desde, String hacia, boolean hayCausaRaiz) {
        if (!siguiente(desde).filter(hacia::equals).isPresent()) {
            return Optional.of(Rechazo.ETAPA_NO_ADMITIDA);
        }
        if (POST_MORTEM.equals(hacia) && !hayCausaRaiz) {
            return Optional.of(Rechazo.CAUSA_RAIZ_REQUERIDA);
        }
        return Optional.empty();
    }
}
