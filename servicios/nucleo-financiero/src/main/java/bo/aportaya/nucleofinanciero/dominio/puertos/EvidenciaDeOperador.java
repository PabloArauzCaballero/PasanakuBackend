package bo.aportaya.nucleofinanciero.dominio.puertos;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * La evidencia step-up de un OPERADOR (proposito {@code ADMIN}) para la segunda firma de un retiro, validada SIN
 * efectos (EJEC10, B-20; R10-03 y R10-07 de REV-10). Vive aparte de {@link SegundoFactor} (el del participante que
 * retira) para que su validacion sea la REAL en todos los perfiles, tambien en {@code local}/{@code test}: antes el
 * servidor TEST rechazaba toda evidencia de operador y, desde el corte, no habria podido aprobar ningun retiro.
 *
 * <p>El {@code jti} lo consume quien firma, en la transaccion del acto y con el contexto fijado.
 */
public interface EvidenciaDeOperador {

    /** Lo que el segundo factor confirmo (contrato step-up v2): el acto, la orden y su monto con moneda. */
    record Atadura(String acto, UUID recurso, BigDecimal monto, String moneda) {}

    record Valida(UUID jti) {}

    /** Vacio ante cualquier duda, o si el acto, la orden o el monto no son los esperados. */
    Optional<Valida> validar(UUID actorId, String evidencia, Atadura esperada);
}
