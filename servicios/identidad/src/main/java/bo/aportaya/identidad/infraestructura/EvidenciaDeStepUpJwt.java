package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.ActoDeGobierno;
import bo.aportaya.identidad.dominio.puertos.EvidenciaDeStepUp;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

/**
 * La evidencia step-up de VERDAD, en todos los perfiles: el servidor TEST corre con el perfil {@code local}
 * y un doble que acepta cualquier cosa ahi es una puerta abierta (mismo criterio que {@link DesafioPorTipo}).
 *
 * <p>Valida, en orden y denegando ante cualquier duda (patron {@code SegundoFactorStepUp} de
 * nucleo-financiero): firma y vigencia con el mismo JWKS del token de acceso, {@code exp} sin margen,
 * {@code iss}, {@code sub} = quien actua, {@code proposito = ADMIN}, {@code acr = mfa}, la ATADURA al acto y por
 * ultimo el {@code jti} sin usar.
 *
 * <p><b>Atadura (R10-15, step-up v2)</b>: una evidencia con claim {@code acto} vale solo si es de ESTE servicio
 * ({@code aud = aportaya-identidad}), para ESTE acto y, si el acto recae sobre algo, para ESTE recurso; y no lleva
 * monto. Asi la evidencia de un retiro, de una entrega o de otro acto de gobierno no sirve aca. <b>Convivencia</b>: una
 * evidencia v1 (sin {@code acto}, con la audiencia legada) se acepta solo antes de {@code
 * aportaya.step-up.gobierno.v1-hasta}; despues, sin atadura no hay acto de gobierno. La fecha es CONFIGURACION (la
 * decide Pablo, P-18; runbook {@code docs/operacion/step-up-gobierno-identidad.md}), obligatoria y validada al arrancar:
 * {@code application.yml} no le da valor por omision, asi que sin {@code IDENTIDAD_STEP_UP_V1_HASTA} el contexto no
 * levanta (REV-13 B7), y vacia o sin zona la rechaza este constructor. No hay fecha embebida en el codigo (mismo
 * criterio que entregas, R10-16).
 *
 * <p>El {@code jti} se consume en {@code identidad.evidencia_step_up_consumida} con {@code UNIQUE (jti)} (decision
 * de Pablo 2026-11-24): un solo uso entre replicas y reinicios, no en memoria. El consumo va en la transaccion del
 * acto: si el acto revierte, la evidencia no se gasto.
 */
@Component
public class EvidenciaDeStepUpJwt implements EvidenciaDeStepUp {

    private static final Logger BITACORA = LoggerFactory.getLogger(EvidenciaDeStepUpJwt.class);
    private static final String ISS = "aportaya-identidad";
    private static final String PROPOSITO_ADMIN = "ADMIN";
    private static final String ACR_MFA = "mfa";

    private final JwtDecoder decodificador;
    private final EvidenciaStepUpConsumidaRepositorio consumidas;
    private final String audienciaLegada;
    private final OffsetDateTime v1Hasta;
    private final Clock reloj;

    @Autowired
    public EvidenciaDeStepUpJwt(
            JwtDecoder decodificador,
            EvidenciaStepUpConsumidaRepositorio consumidas,
            @Value("${aportaya.mfa.audiencia-evidencia:aportaya-nucleo-financiero}") String audienciaLegada,
            @Value("${aportaya.step-up.gobierno.v1-hasta}") String v1Hasta) {
        this(decodificador, consumidas, audienciaLegada, v1Hasta, Clock.systemUTC());
    }

    public EvidenciaDeStepUpJwt(
            JwtDecoder decodificador,
            EvidenciaStepUpConsumidaRepositorio consumidas,
            String audienciaLegada,
            String v1Hasta,
            Clock reloj) {
        this.decodificador = decodificador;
        this.consumidas = consumidas;
        this.audienciaLegada = audienciaLegada;
        this.reloj = reloj;
        if (v1Hasta == null || v1Hasta.isBlank()) {
            // Regla 90.3.4: sin la fecha no se arranca con un valor por omision silencioso.
            throw new IllegalStateException(
                    "aportaya.step-up.gobierno.v1-hasta es obligatoria (IDENTIDAD_STEP_UP_V1_HASTA)");
        }
        try {
            this.v1Hasta = OffsetDateTime.parse(v1Hasta);
        } catch (DateTimeParseException e) {
            throw new IllegalStateException(
                    "aportaya.step-up.gobierno.v1-hasta no es una fecha ISO-8601 con zona: " + v1Hasta, e);
        }
        BITACORA.info("Step-up de gobierno: la evidencia v1 sin atadura se acepta hasta {}", this.v1Hasta);
    }

    @Override
    public boolean consumir(UUID actorId, String evidencia, ActoDeGobierno acto, UUID recurso) {
        if (evidencia == null || evidencia.isBlank() || acto == null) {
            return false;
        }
        Jwt jwt;
        try {
            jwt = decodificador.decode(evidencia);
        } catch (JwtException firmaOVigenciaInvalida) {
            // Nunca el JWT en el log: es evidencia de identidad. Solo el motivo.
            BITACORA.warn("Evidencia step-up de gobierno rechazada: {}", firmaOVigenciaInvalida.getMessage());
            return false;
        }
        Instant ahora = reloj.instant();
        if (jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(ahora)) {
            return false;
        }
        boolean valida = ISS.equals(jwt.getClaimAsString("iss"))
                && actorId.toString().equals(jwt.getSubject())
                && PROPOSITO_ADMIN.equals(jwt.getClaimAsString("proposito"))
                && ACR_MFA.equals(jwt.getClaimAsString("acr"))
                && (jwt.hasClaim("acto") ? atada(jwt, acto, recurso) : v1EnConvivencia(jwt, acto, ahora));
        if (!valida) {
            return false;
        }
        UUID jti;
        try {
            jti = UUID.fromString(String.valueOf(jwt.getId()));
        } catch (IllegalArgumentException jtiNoEsUuid) {
            return false;
        }
        // Ultimo paso a proposito: todo lo anterior no escribe; el consumo es lo unico con efecto.
        return consumidas.consumir(
                jti,
                actorId,
                PROPOSITO_ADMIN,
                ahora.atOffset(ZoneOffset.UTC),
                jwt.getExpiresAt().atOffset(ZoneOffset.UTC));
    }

    /** v2: de este servicio, de este acto y de este recurso; sin monto (un acto de gobierno no mueve plata). */
    private static boolean atada(Jwt jwt, ActoDeGobierno acto, UUID recurso) {
        List<String> aud = jwt.getAudience();
        String recursoFirmado = jwt.getClaimAsString("recurso");
        boolean recursoCoincide = acto.conRecurso()
                ? recurso != null && recurso.toString().equals(recursoFirmado)
                : recursoFirmado == null;
        return aud != null
                && aud.contains(ActoDeGobierno.AUDIENCIA)
                && acto.name().equals(jwt.getClaimAsString("acto"))
                && recursoCoincide
                && !jwt.hasClaim("monto")
                && !jwt.hasClaim("moneda");
    }

    /** v1 (sin atadura): solo con la audiencia legada y antes del fin de la convivencia. */
    private boolean v1EnConvivencia(Jwt jwt, ActoDeGobierno acto, Instant ahora) {
        List<String> aud = jwt.getAudience();
        if (aud == null || !aud.contains(audienciaLegada)) {
            return false;
        }
        if (!ahora.isBefore(v1Hasta.toInstant())) {
            return false;
        }
        BITACORA.warn("Step-up v1 sin atadura aceptado en convivencia (hasta {}): acto={}", v1Hasta, acto);
        return true;
    }
}
