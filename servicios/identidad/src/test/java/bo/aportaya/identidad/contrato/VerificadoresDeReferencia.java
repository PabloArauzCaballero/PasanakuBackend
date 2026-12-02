package bo.aportaya.identidad.contrato;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/**
 * COPIA DE REFERENCIA (doble declarado, regla 65) de los dos CONSUMIDORES del step-up v2, tomada de la rama de EJEC-10
 * {@code origin/claude/mvp-ejec10-entregas-stepup} @ {@code ced6d9ea}:
 *
 * <ul>
 *   <li>{@link Entregas}: cuerpo de {@code EvidenciaDeStepUpJwt.validar} + {@code atada} de
 *       {@code servicios/entregas/.../infraestructura/EvidenciaDeStepUpJwt.java}.
 *   <li>{@link Nucleo}: cuerpo de {@code EvidenciaDeOperadorJwt.validar} de
 *       {@code servicios/nucleo-financiero/.../infraestructura/EvidenciaDeOperadorJwt.java}.
 * </ul>
 *
 * <p>Las condiciones se copian sin cambios (salvo quitar el log); solo cambia el tipo de retorno a {@code
 * Optional<UUID>} (el {@code jti}). NO es el consumidor real: identidad no puede depender de entregas ni de nucleo. Si
 * EJEC-10 cambia su verificador en revision, esta copia hay que actualizarla y volver a correr la prueba de contrato. La
 * verificacion contra los servicios reales desplegados queda pendiente (REPORTE.md, "No cubierto").
 */
final class VerificadoresDeReferencia {

    /** Lo que el consumidor compara: su pedido real (acto, recurso, monto leido de SU base, moneda). */
    record Atadura(String acto, UUID recurso, BigDecimal monto, String moneda) {}

    private VerificadoresDeReferencia() {}

    /** {@code entregas} 2.5.0 · audiencia configurable, por omision {@code aportaya-entregas}. */
    static final class Entregas {
        private final JwtDecoder decodificador;
        private final String audiencia;

        Entregas(JwtDecoder decodificador) {
            this.decodificador = decodificador;
            this.audiencia = "aportaya-entregas";
        }

        Optional<UUID> validar(UUID actorId, String evidencia, Atadura esperada) {
            if (evidencia == null || evidencia.isBlank()) {
                return Optional.empty();
            }
            Jwt jwt;
            try {
                jwt = decodificador.decode(evidencia);
            } catch (JwtException firmaOVigenciaInvalida) {
                return Optional.empty();
            }
            Instant ahora = Instant.now();
            if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(ahora)) {
                return Optional.empty();
            }
            List<String> aud = jwt.getAudience();
            boolean valida = "aportaya-identidad".equals(jwt.getClaimAsString("iss"))
                    && aud != null
                    && aud.contains(audiencia)
                    && actorId.toString().equals(jwt.getSubject())
                    && "ADMIN".equals(jwt.getClaimAsString("proposito"))
                    && "mfa".equals(jwt.getClaimAsString("acr"))
                    && atada(jwt, esperada);
            if (!valida) {
                return Optional.empty();
            }
            try {
                return Optional.of(UUID.fromString(String.valueOf(jwt.getId())));
            } catch (IllegalArgumentException jtiNoEsUuid) {
                return Optional.empty();
            }
        }

        private static boolean atada(Jwt jwt, Atadura esperada) {
            if (esperada == null) {
                return false;
            }
            try {
                String monto = jwt.getClaimAsString("monto");
                return esperada.acto().equals(jwt.getClaimAsString("acto"))
                        && esperada.recurso().toString().equals(jwt.getClaimAsString("recurso"))
                        && monto != null
                        && new BigDecimal(monto).compareTo(esperada.monto()) == 0
                        && esperada.moneda().equals(jwt.getClaimAsString("moneda"));
            } catch (NumberFormatException montoIlegible) {
                return false;
            }
        }
    }

    /** {@code nucleo-financiero} 1.7.0 · audiencia fija {@code aportaya-nucleo-financiero}. */
    static final class Nucleo {
        private final JwtDecoder decodificador;

        Nucleo(JwtDecoder decodificador) {
            this.decodificador = decodificador;
        }

        Optional<UUID> validar(UUID actorId, String evidencia, Atadura esperada) {
            if (evidencia == null || evidencia.isBlank() || esperada == null) {
                return Optional.empty();
            }
            Jwt jwt;
            try {
                jwt = decodificador.decode(evidencia);
            } catch (JwtException firmaOVigenciaInvalida) {
                return Optional.empty();
            }
            if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())) {
                return Optional.empty();
            }
            List<String> aud = jwt.getAudience();
            String monto = jwt.getClaimAsString("monto");
            try {
                boolean valida = "aportaya-identidad".equals(jwt.getClaimAsString("iss"))
                        && aud != null
                        && aud.contains("aportaya-nucleo-financiero")
                        && actorId.toString().equals(jwt.getSubject())
                        && "ADMIN".equals(jwt.getClaimAsString("proposito"))
                        && "mfa".equals(jwt.getClaimAsString("acr"))
                        && esperada.acto().equals(jwt.getClaimAsString("acto"))
                        && esperada.recurso().toString().equals(jwt.getClaimAsString("recurso"))
                        && monto != null
                        && new BigDecimal(monto).compareTo(esperada.monto()) == 0
                        && esperada.moneda().equals(jwt.getClaimAsString("moneda"));
                return valida ? Optional.of(UUID.fromString(String.valueOf(jwt.getId()))) : Optional.empty();
            } catch (IllegalArgumentException jtiOMontoIlegible) {
                return Optional.empty();
            }
        }
    }
}
