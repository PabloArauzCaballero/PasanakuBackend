package bo.aportaya.plataforma.dominio;

import java.util.Objects;

/**
 * Un servicio del que depende la decision no contesto (red, circuito abierto, 5xx), y la decision no puede tomarse
 * sin su dato: la operacion falla cerrada y el cliente puede reintentar (regla 98.2.4).
 *
 * <p>Sale como {@code 503 Service Unavailable} con su codigo {@code AP-CU<NN>-<nn>} y {@code Retry-After}. No es una
 * regla de negocio incumplida (eso es {@link ErrorDeNegocio}, 422): la persona no hizo nada mal y no hay que cambiarle
 * nada, solo esperar. Mas especifico que {@link ErrorDeDominio}: el manejador comun lo prioriza por tipo.
 */
public class ServicioNoDisponible extends ErrorDeDominio {

    private static final long serialVersionUID = 1L;

    private final transient CodigoError codigo;
    private final int reintentarEnSegundos;

    public ServicioNoDisponible(CodigoError codigo, String mensaje, int reintentarEnSegundos) {
        super(mensaje);
        this.codigo = Objects.requireNonNull(codigo, "codigo");
        if (reintentarEnSegundos < 1) {
            throw new IllegalArgumentException("reintentarEnSegundos debe ser >= 1");
        }
        this.reintentarEnSegundos = reintentarEnSegundos;
    }

    public CodigoError codigo() {
        return codigo;
    }

    /** Cuanto conviene esperar antes de reintentar; viaja en {@code Retry-After}. */
    public int reintentarEnSegundos() {
        return reintentarEnSegundos;
    }
}
