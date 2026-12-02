package bo.aportaya.nucleofinanciero.dominio.puertos;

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

    /** Una evidencia step-up de OPERADOR que paso todas las comprobaciones sin efecto (EJEC10, B-20). */
    record EvidenciaDeOperador(UUID jti) {}

    /**
     * La evidencia step-up de un operador (proposito {@code ADMIN}) para la segunda firma de un retiro, validada SIN
     * consumirla: el {@code jti} lo consume quien firma, dentro de la transaccion del acto y con el contexto fijado.
     * Por omision deniega: un adaptador que no la implementa no habilita ninguna firma.
     */
    default java.util.Optional<EvidenciaDeOperador> validarDeOperador(UUID usuarioId, String factor) {
        return java.util.Optional.empty();
    }
}
