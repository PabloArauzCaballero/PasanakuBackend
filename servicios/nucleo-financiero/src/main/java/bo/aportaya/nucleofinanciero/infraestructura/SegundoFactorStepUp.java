package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeEvidenciaMfa;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * El segundo factor de VERDAD: valida el JWT de evidencia step-up que emite
 * {@code identidad} (H2.S2, `docs/auditoria-produccion/contratos/step-up-jwt.md`).
 *
 * <p>Es el {@code SegundoFactor} de TODO ambiente, tambien {@code local} (con el que corre TEST), salvo que un perfil de
 * prueba encienda a proposito {@link SegundoFactorLocal} ({@link DobleDeSegundoFactor}). En {@code production} es el UNICO
 * candidato, se pida lo que se pida ({@code ArranqueProduccionTest}).
 *
 * <p><b>Que valida, en orden</b> (denegar por omision ante cualquier duda —
 * invariante 9):
 *
 * <ol>
 *   <li>Firma y vigencia ({@code exp}/{@code nbf}): las hace {@link JwtDecoder}, con
 *       el MISMO JWKS que valida el token de acceso (ADR-024) — la evidencia la firma
 *       la misma clave.
 *   <li>{@code iss = aportaya-identidad}.
 *   <li>{@code aud} contiene {@code aportaya-nucleo-financiero} (el token de acceso
 *       trae {@code aportaya}; son audiencias DISTINTAS a proposito).
 *   <li>{@code sub} coincide con el usuario de la sesion que pide el retiro — una
 *       evidencia valida de OTRO usuario no sirve para esta operacion.
 *   <li>{@code proposito}: el del acto que se ejecuta ({@code RETIRO} salvo en {@link #evidenciaPara}).
 *   <li>{@code acr = mfa}.
 *   <li>F1.L4.M17: el claim {@code ligadura} = huella de (cuenta, destino, monto, moneda, clave) coincide con el
 *       retiro que se ejecuta ({@link LigaduraDeRetiro}).
 *   <li>{@code jti} sin consumir — {@link ConsumoDeEvidenciaMfa}, un solo uso.
 * </ol>
 */
@Component
@Conditional(DobleDeSegundoFactor.Apagado.class)
public class SegundoFactorStepUp implements SegundoFactor {

    private static final Logger BITACORA = LoggerFactory.getLogger(SegundoFactorStepUp.class);

    private static final String ISS = "aportaya-identidad";
    private static final String AUD = "aportaya-nucleo-financiero";
    private static final String PROPOSITO_RETIRO = "RETIRO";
    private static final String ACR_MFA = "mfa";

    private static final String CLAIM_LIGADURA = "ligadura";

    private final JwtDecoder decodificador;
    private final ConsumoDeEvidenciaMfa consumo;
    private final boolean exigirLigadura;

    /** F1.L4.M17: por omision la evidencia de un retiro DEBE venir ligada a ese retiro; ver {@link #verificadoPara}. */
    @org.springframework.beans.factory.annotation.Autowired
    public SegundoFactorStepUp(
            JwtDecoder decodificador,
            ConsumoDeEvidenciaMfa consumo,
            @org.springframework.beans.factory.annotation.Value("${aportaya.retiro.exigir-step-up-ligado:true}")
                    boolean exigirLigadura) {
        this.decodificador = decodificador;
        this.consumo = consumo;
        this.exigirLigadura = exigirLigadura;
    }

    public SegundoFactorStepUp(JwtDecoder decodificador, ConsumoDeEvidenciaMfa consumo) {
        this(decodificador, consumo, true);
    }

    /**
     * La evidencia SIN retiro concreto (rutas donde cuenta y destino los fija el servidor, como el retiro del socio): una
     * evidencia ligada a otro retiro no sirve aca, porque esta ruta no puede comprobar lo que firmo.
     */
    @Override
    public boolean verificado(UUID usuarioId, String factor) {
        return jtiValido(usuarioId, factor, PROPOSITO_RETIRO, null, exigirLigadura)
                // Ultimo paso a proposito: todo lo anterior es gratis (sin escritura); el
                // consumo es lo unico con efecto, y solo se paga si el resto ya paso.
                .map(jti -> consumo.consumir(jti, usuarioId, PROPOSITO_RETIRO))
                .orElse(false);
    }

    /**
     * F1.L4.M17 (IDCU-DEFECTO/SEG-059): la evidencia vale para el retiro que firmo. Se recalcula la huella con lo que el
     * servidor va a ejecutar y se compara con el claim {@code ligadura} en tiempo constante; un monto, un destino, una
     * cuenta o una clave distintos la rechazan, y el {@code jti} no se consume (el titular puede reintentar con la
     * evidencia correcta). Sin el claim, solo pasa si {@code aportaya.retiro.exigir-step-up-ligado=false} (convivencia).
     */
    @Override
    public boolean verificadoPara(UUID usuarioId, String factor, LigaduraDeRetiro ligadura) {
        return jtiValido(usuarioId, factor, PROPOSITO_RETIRO, ligadura, exigirLigadura)
                .map(jti -> consumo.consumir(jti, usuarioId, PROPOSITO_RETIRO))
                .orElse(false);
    }

    /** La convivencia ({@code exigir-step-up-ligado=false}) es del retiro: lo nuevo nace exigiendo la ligadura. */
    @Override
    public java.util.Optional<Evidencia> evidenciaPara(UUID usuarioId, String factor, LigaduraDeRetiro ligadura) {
        return jtiValido(usuarioId, factor, ligadura.proposito().name(), ligadura, true)
                .map(jti -> new Evidencia(java.util.Optional.of(jti)));
    }

    @Override
    public java.util.Optional<Evidencia> evidenciaDeRetiro(UUID usuarioId, String factor, LigaduraDeRetiro ligadura) {
        return jtiValido(usuarioId, factor, PROPOSITO_RETIRO, ligadura, exigirLigadura)
                .map(jti -> new Evidencia(java.util.Optional.of(jti)));
    }

    private java.util.Optional<UUID> jtiValido(
            UUID usuarioId, String factor, String proposito, LigaduraDeRetiro esperada, boolean ligaduraObligatoria) {
        if (factor == null || factor.isBlank()) {
            return java.util.Optional.empty();
        }

        Jwt jwt;
        try {
            jwt = decodificador.decode(factor);
        } catch (JwtException firmaOVigenciaInvalida) {
            // Nunca el JWT en el log: es evidencia de identidad, dato sensible
            // (regla 90/`data-privacy-financial`). Solo el motivo de rechazo.
            BITACORA.warn("Evidencia MFA rechazada: {}", firmaOVigenciaInvalida.getMessage());
            return java.util.Optional.empty();
        }

        // El JwtDecoder comun aplica el skew de reloj de ADR-024 (PT60S,
        // aportaya.jwt.tolerancia) pensado para el token de ACCESO. La evidencia
        // step-up es prueba de un instante, no una sesion larga: el contrato fija el
        // limite exacto en `exp` sin margen (exp=+1s acepta, exp=-1s rechaza), asi
        // que se revalida a mano, mas estricto que lo que el decodificador ya dejo
        // pasar.
        if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())) {
            BITACORA.warn("Evidencia MFA rechazada: vencida (fuera del margen de step-up, no del de sesion)");
            return java.util.Optional.empty();
        }

        // getClaimAsString y no getIssuer(): `iss` acá es un identificador plano
        // (`aportaya-identidad`), no una URL, y getIssuer() fuerza esa conversion.
        if (!ISS.equals(jwt.getClaimAsString("iss"))) {
            return java.util.Optional.empty();
        }
        List<String> audiencia = jwt.getAudience();
        if (audiencia == null || !audiencia.contains(AUD)) {
            return java.util.Optional.empty();
        }
        if (!usuarioId.toString().equals(jwt.getSubject())) {
            return java.util.Optional.empty();
        }
        if (!proposito.equals(jwt.getClaimAsString("proposito"))) {
            return java.util.Optional.empty();
        }
        if (!ACR_MFA.equals(jwt.getClaimAsString("acr"))) {
            return java.util.Optional.empty();
        }

        String ligada = jwt.getClaimAsString(CLAIM_LIGADURA);
        if (esperada == null) {
            // Una evidencia ligada a un retiro concreto no se usa donde no hay retiro que comparar.
            if (ligada != null) {
                BITACORA.warn("Evidencia MFA rechazada: esta ligada a un retiro y la ruta no lo presenta");
                return java.util.Optional.empty();
            }
        } else if (ligada == null) {
            if (ligaduraObligatoria) {
                BITACORA.warn("Evidencia MFA rechazada: no esta ligada a este retiro");
                return java.util.Optional.empty();
            }
        } else if (!java.security.MessageDigest.isEqual(
                ligada.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                esperada.huella().getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            // Ni el monto, ni el destino, ni la cuenta, ni la clave van al log: solo que no coincide (regla 90.2.1).
            BITACORA.warn("Evidencia MFA rechazada: esta ligada a otro retiro");
            return java.util.Optional.empty();
        }

        String jtiCrudo = jwt.getId();
        if (jtiCrudo == null || jtiCrudo.isBlank()) {
            return java.util.Optional.empty();
        }
        UUID jti;
        try {
            jti = UUID.fromString(jtiCrudo);
        } catch (IllegalArgumentException jtiNoEsUuid) {
            return java.util.Optional.empty();
        }

        return java.util.Optional.of(jti);
    }
}
