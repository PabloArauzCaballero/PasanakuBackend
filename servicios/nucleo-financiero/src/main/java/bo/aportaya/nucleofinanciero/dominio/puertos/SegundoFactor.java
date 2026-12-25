package bo.aportaya.nucleofinanciero.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * Quien dice que el titular presento su segundo factor.
 *
 * <p>R-BIL-09 exige MFA del titular para retirar, y esa comprobacion **no la puede
 * hacer este servicio**: las credenciales y los factores viven en {@code identidad}, y
 * leer su esquema es el invariante 11. Tampoco alcanza con creerle al token: ADR-024
 * fija los reclamos del JWT —{@code sub}, {@code rol}, {@code permisos},
 * {@code nivel_diligencia}, {@code dispositivo}, {@code exp}, {@code jti}— y ninguno
 * dice si hubo segundo factor.
 *
 * <p>Por eso es un puerto: la comprobacion es una llamada a otro servicio, se hace
 * FUERA de la transaccion (invariante 6) y hoy la resuelve el adaptador local. Cuando
 * {@code identidad} publique la operacion en su contrato, se cambia el adaptador y no
 * este archivo.
 */
public interface SegundoFactor {

    /**
     * Cierto si {@code factor} es un segundo factor valido de {@code usuarioId} ahora.
     *
     * @param factor lo que el titular presento. Nulo o vacio nunca es valido.
     */
    boolean verificado(UUID usuarioId, String factor);

    /**
     * F1.L4.M17 · lo mismo, pero para ESTE retiro: la evidencia tiene que estar ligada a la cuenta, el destino, el monto, la
     * moneda y la clave de idempotencia que se van a ejecutar. Por omision delega en {@link #verificado} (los dobles de
     * desarrollo no firman nada); el adaptador real compara el claim {@code ligadura}.
     */
    default boolean verificadoPara(
            UUID usuarioId, String factor, bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro ligadura) {
        return verificado(usuarioId, factor);
    }

    /**
     * Valida SIN gastarla la evidencia de un acto ligado, y siempre exige la ligadura. Quien ejecuta el acto la gasta en su
     * misma transaccion: si el acto no ocurre, la evidencia no se pierde; si ocurre, no vuelve a servir.
     *
     * @return vacio si no vale para esa ligadura; por omision, nunca vale.
     */
    default Optional<Evidencia> evidenciaPara(
            UUID usuarioId, String factor, bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro ligadura) {
        return Optional.empty();
    }

    /**
     * Lo mismo para un retiro, con su convivencia ({@code aportaya.retiro.exigir-step-up-ligado}). Por omision delega en {@link
     * #verificadoPara}: un doble que no firma nada no tiene que gastar.
     */
    default Optional<Evidencia> evidenciaDeRetiro(
            UUID usuarioId, String factor, bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro ligadura) {
        return verificadoPara(usuarioId, factor, ligadura)
                ? Optional.of(new Evidencia(Optional.empty()))
                : Optional.empty();
    }

    /** @param jti lo que se marca como usado; vacio solo en el doble de desarrollo, que no firma nada. */
    record Evidencia(Optional<UUID> jti) {}
}
