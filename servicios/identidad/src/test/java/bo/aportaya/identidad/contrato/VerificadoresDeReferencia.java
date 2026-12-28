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
 * {@code origin/claude/mvp-ejec10-entregas-stepup} @ {@code ced6d9ea}, re-verificada sin cambios en {@code 93fccb49}
 * (entregas 2.6.0, nucleo 1.7.0; {@code git diff ced6d9ea 93fccb49} vacio para los dos verificadores). R10-26
 * (relevo c): el de entregas se actualizo a {@code f72f4580} (P-25: rama de acto SIN monto en {@code atada}); el de
 * nucleo no cambio entre {@code 93fccb49} y {@code f72f4580}:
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

    /**
     * Lo que el consumidor compara: su pedido real (acto, recurso, monto leido de SU base, moneda). {@code monto} y
     * {@code moneda} nulos = acto sin plata (P-25, {@code ExigenciaDeStepUp.exigirSinMonto}).
     */
    record Atadura(String acto, UUID recurso, BigDecimal monto, String moneda) {}

    /**
     * Los actos que cada consumidor exige en EJEC-10 @ 93fccb49: entregas {@code ExigenciaDeStepUp.Acto} y nucleo
     * {@code StepUpDeAprobacion} ({@code autorizar ? "APROBAR_RETIRO" : "RECHAZAR_RETIRO"}); f72f4580 suma el acto sin
     * plata de entregas ({@link #ACTOS_SIN_MONTO_DE_LOS_CONSUMIDORES}). Si un consumidor agrega un
     * acto, esta lista y {@code AtaduraDeEvidencia} cambian juntas (R10-22).
     */
    static final java.util.Map<String, String> ACTOS_DE_LOS_CONSUMIDORES = java.util.Map.of(
            "AUTORIZAR_ENTREGA", "aportaya-entregas",
            "EMITIR_DESEMBOLSO", "aportaya-entregas",
            "ANULAR_DESEMBOLSO", "aportaya-entregas",
            // P-25 · f72f4580 · ExigenciaDeStepUp.Acto.VERIFICAR_CUENTA_DESTINO, sin monto (exigirSinMonto).
            "VERIFICAR_CUENTA_DESTINO", "aportaya-entregas",
            "APROBAR_RETIRO", "aportaya-nucleo-financiero",
            "RECHAZAR_RETIRO", "aportaya-nucleo-financiero",
            // conversaciones · reclamo de entrega, con monto (doble declarado: el consumidor se programa aparte).
            "CONFIRMAR_RECLAMO_DE_ENTREGA", "aportaya-conversaciones",
            // garantia · SegundoFactorDeAnulacionPorJwt.ACTO, con el monto del expediente.
            "CONFIRMAR_ANULACION_DE_EXPEDIENTE", "aportaya-garantia",
            // E6 · notificaciones GobernarProveedores.ACTO, sin monto (EvidenciaDeStepUpJwt lo rechaza si lo trae).
            "CAMBIAR_PROVEEDOR_DE_MENSAJERIA", "aportaya-notificaciones");

    /** P-25 · los actos que el consumidor exige SIN monto ni moneda ({@code exigirSinMonto} en f72f4580). */
    static final java.util.Map<String, String> ACTOS_SIN_MONTO_DE_LOS_CONSUMIDORES = java.util.Map.of(
            "VERIFICAR_CUENTA_DESTINO", "aportaya-entregas",
            "CAMBIAR_PROVEEDOR_DE_MENSAJERIA", "aportaya-notificaciones");

    private VerificadoresDeReferencia() {}

    /** {@code entregas} @ f72f4580 · audiencia configurable, por omision {@code aportaya-entregas}. */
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
                boolean actoYRecurso = esperada.acto().equals(jwt.getClaimAsString("acto"))
                        && esperada.recurso().toString().equals(jwt.getClaimAsString("recurso"));
                if (esperada.monto() == null) {
                    // P-25 · un acto sin plata (verificar una cuenta): la evidencia no trae monto ni moneda. Si los
                    // trae, se firmo para otra cosa.
                    return actoYRecurso && monto == null && jwt.getClaimAsString("moneda") == null;
                }
                return actoYRecurso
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
