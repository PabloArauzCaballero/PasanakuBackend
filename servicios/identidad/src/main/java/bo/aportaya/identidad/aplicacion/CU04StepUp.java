package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-04 · step-up: el segundo factor para UNA operacion sensible (retiro, cambio de cuenta, admin).
 *
 * <p>Dos pasos (docs/auditoria-produccion/contratos/step-up-jwt.md): abrir un desafio y presentar el
 * factor para recibir una evidencia firmada. El desafio es de quien lo abre, se consume en el primer
 * intento —acierte o no— y vence. La evidencia la valida {@code nucleo-financiero} con el JWKS
 * publico, sin llamar a este servicio.
 *
 * <p><b>Step-up v2</b> (contrato §v2, R10-03): un desafio de operador ({@code ADMIN}) puede abrirse ATADO a un
 * acto, un recurso y un monto con su moneda, para la audiencia del servicio que ejecuta el acto. La atadura se valida
 * al abrir, viaja con el desafio y se firma tal cual al verificar: no se puede cambiar entre los dos pasos. Sin atadura
 * se emite la evidencia v1 de siempre (convivencia, regla 96.4.1).
 *
 * <p>Los desafios abiertos viven en memoria con vencimiento, igual que {@code DesafioLocal}: con mas
 * de una replica de identidad hay que moverlos a {@code token_verificacion} (riesgo residual del PLAN).
 */
@Service
public class CU04StepUp {
    private static final Set<String> PROPOSITOS = Set.of("RETIRO", "CAMBIO_CUENTA", "ADMIN");
    private static final Duration VIDA_DEL_DESAFIO = Duration.ofMinutes(5);
    /** Contrato: {@code exp - iat <= PT5M}. Una configuracion mas larga no arranca (regla 90.3.4). */
    static final Duration VIGENCIA_MAXIMA_DE_LA_EVIDENCIA = Duration.ofMinutes(5);

    private final Datos datos;
    private final AccesoRepositorio accesos;
    private final DesafioDeFactor desafio;
    private final EmisorDeAcceso emisor;
    private final Duration vigenciaDeLaEvidencia;
    private final String audiencia;
    private final Duration enfriamientoDelFactor;
    private final Outbox outbox;
    private final Map<UUID, Abierto> abiertos = new ConcurrentHashMap<>();

    public CU04StepUp(
            Datos datos,
            AccesoRepositorio accesos,
            DesafioDeFactor desafio,
            EmisorDeAcceso emisor,
            Outbox outbox,
            @Value("${aportaya.mfa.vigencia-evidencia:PT5M}") Duration vigenciaDeLaEvidencia,
            @Value("${aportaya.mfa.audiencia-evidencia:aportaya-nucleo-financiero}") String audiencia,
            @Value("${aportaya.acceso.recuperacion.enfriamiento-factor:PT24H}") Duration enfriamientoDelFactor) {
        this.enfriamientoDelFactor = enfriamientoDelFactor;
        this.outbox = outbox;
        this.datos = datos;
        this.accesos = accesos;
        this.desafio = desafio;
        this.emisor = emisor;
        if (vigenciaDeLaEvidencia == null
                || vigenciaDeLaEvidencia.isZero()
                || vigenciaDeLaEvidencia.isNegative()
                || vigenciaDeLaEvidencia.compareTo(VIGENCIA_MAXIMA_DE_LA_EVIDENCIA) > 0) {
            throw new IllegalStateException("aportaya.mfa.vigencia-evidencia tiene que ser positiva y no mayor que "
                    + VIGENCIA_MAXIMA_DE_LA_EVIDENCIA + " (contrato step-up-jwt.md): " + vigenciaDeLaEvidencia);
        }
        this.vigenciaDeLaEvidencia = vigenciaDeLaEvidencia;
        this.audiencia = audiencia;
    }

    /** v1: el desafio sin atadura (convivencia). */
    @Transactional(readOnly = true)
    public Desafio abrir(String proposito, ContextoSesion ctx) {
        return abrir(proposito, Optional.empty(), ctx);
    }

    /** v2: con atadura, la evidencia que salga confirma ese acto, ese recurso y ese monto, y nada mas. */
    @Transactional(readOnly = true)
    public Desafio abrir(String proposito, Optional<AtaduraDeEvidencia> atadura, ContextoSesion ctx) {
        if (!PROPOSITOS.contains(proposito)) {
            throw new ErrorDeNegocio(CodigoError.de(4, 8), "Ese proposito no admite segundo factor.");
        }
        if (atadura.isPresent() && !AtaduraDeEvidencia.PROPOSITO.equals(proposito)) {
            throw new ErrorDeNegocio(
                    AtaduraDeEvidencia.ATADURA_INVALIDA,
                    "Solo una firma de operador (ADMIN) se ata a un acto, un recurso y un monto.");
        }
        String tipo = datos.conContexto(ctx, dsl -> accesos.factorActivo(dsl, ctx.usuarioId()))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(4, 6), "Tenes que enrolar tu segundo factor antes de continuar."));
        // ADR-038 §5: el factor recien reinscrito entra, pero no habilita acciones con step-up.
        OffsetDateTime desde = OffsetDateTime.now(ZoneOffset.UTC).minus(enfriamientoDelFactor);
        if (datos.conContexto(ctx, dsl -> accesos.factorReinscritoDesde(dsl, ctx.usuarioId(), desde))) {
            throw new ErrorDeNegocio(
                    CodigoError.de(4, 11),
                    "Tu factor se acaba de reinscribir. Esta accion se habilita pasado el plazo de seguridad.");
        }
        limpiarVencidos();
        UUID id = desafio.emitir(ctx.usuarioId(), tipo);
        Instant vence = Instant.now().plus(VIDA_DEL_DESAFIO);
        abiertos.put(id, new Abierto(ctx.usuarioId(), proposito, tipo, vence, atadura.orElse(null)));
        return new Desafio(id, vence);
    }

    @Transactional
    public Evidencia verificar(UUID desafioId, String valor, ContextoSesion ctx) {
        // Un solo uso, acierte o no: reintentar sobre el mismo desafio es lo que la fuerza bruta necesita. REV-13 B3:
        // solo lo consume SU DUENO; otro usuario que conozca el id no lo quema (remove(id, a) es atomico).
        Abierto a = abiertos.get(desafioId);
        if (a == null
                || !a.usuarioId().equals(ctx.usuarioId())
                || !abiertos.remove(desafioId, a)
                || Instant.now().isAfter(a.expiraEn())) {
            throw new ErrorDeNegocio(CodigoError.de(4, 8), "Ese desafio ya se uso, vencio o no es tuyo.");
        }
        if (!desafio.validar(ctx.usuarioId(), a.tipoDeFactor(), valor)) {
            throw new ErrorDeNegocio(CodigoError.de(4, 4), "Ese codigo ya no sirve. Pedi uno nuevo.");
        }
        var emitida = emisor.emitirEvidencia(
                ctx.usuarioId(),
                a.proposito(),
                desafioId,
                amr(a.tipoDeFactor()),
                vigenciaDeLaEvidencia,
                audiencia,
                a.atadura());
        UUID jti = jtiDe(emitida.token());
        if (AtaduraDeEvidencia.PROPOSITO.equals(a.proposito())) {
            // REV-13 B4: la emision de una evidencia de OPERADOR deja rastro, en la MISMA transaccion (outbox, regla
            // 98.3.3). auditoria ya escucha aportaya.identidad.usuario_interno_* y lo escribe en bitacora_evento.
            datos.conContexto(ctx, dsl -> {
                outbox.emitir(dsl, rastroDeEmision(ctx, desafioId, jti, a, emitida.expiraEn()));
                return null;
            });
        }
        return new Evidencia(emitida.token(), emitida.expiraEn(), jti);
    }

    /** El hecho que audita la emision: solo identificadores. Nunca el JWT, el monto ni la moneda (regla 90.2.1). */
    static final String EVENTO_EMITIDO = "identidad.usuario_interno_step_up_emitido";

    private static EventoDominio rastroDeEmision(
            ContextoSesion ctx, UUID desafioId, UUID jti, Abierto a, Instant expiraEn) {
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("version", "1");
        carga.put("accion", "STEP_UP_EMITIDO");
        carga.put("actorId", ctx.usuarioId().toString());
        carga.put("actorRol", ctx.rol());
        carga.put("origen", "PANEL_ADMIN");
        carga.put("afectadoId", ctx.usuarioId().toString());
        carga.put("motivo", "");
        carga.put("ocurridoEn", OffsetDateTime.now(ZoneOffset.UTC).toString());
        carga.put("desafioId", desafioId.toString());
        carga.put("jti", jti.toString());
        carga.put("contrato", a.atadura() == null ? "v1" : "v2");
        carga.put("expiraEn", expiraEn.toString());
        if (a.atadura() != null) {
            carga.put("acto", a.atadura().acto());
            carga.put("audiencia", a.atadura().audiencia());
            if (a.atadura().recurso() != null) {
                carga.put("recursoId", a.atadura().recurso().toString());
            }
        }
        return new EventoDominio(
                EVENTO_EMITIDO,
                "usuario",
                ctx.usuarioId(),
                carga,
                UUID.fromString(ctx.traza().id()));
    }

    private void limpiarVencidos() {
        Instant ahora = Instant.now();
        abiertos.values().removeIf(a -> ahora.isAfter(a.expiraEn()));
    }

    private static String amr(String tipoDeFactor) {
        return switch (tipoDeFactor) {
            case "TOTP" -> "totp";
            case "BIOMETRIA" -> "biometria";
            default -> "otp";
        };
    }

    private static UUID jtiDe(String jwt) {
        try {
            return UUID.fromString(
                    com.nimbusds.jwt.SignedJWT.parse(jwt).getJWTClaimsSet().getJWTID());
        } catch (java.text.ParseException imposible) {
            throw new IllegalStateException("La evidencia recien firmada no se puede leer", imposible);
        }
    }

    /** {@code atadura} nula = desafio v1. */
    private record Abierto(
            UUID usuarioId, String proposito, String tipoDeFactor, Instant expiraEn, AtaduraDeEvidencia atadura) {}

    public record Desafio(UUID id, Instant expiraEn) {}

    public record Evidencia(String jwt, Instant expiraEn, UUID jti) {}
}
