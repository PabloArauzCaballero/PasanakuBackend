package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.dominio.FactorPorCorreoDeOperador;
import bo.aportaya.identidad.dominio.LigaduraDeRetiro;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio.Abierto;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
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
 * <p>F1.L4.M16: los desafios abiertos viven en la base ({@code desafio_step_up}, y el codigo de correo como hash en
 * {@code token_verificacion}), no en un mapa del proceso: el desafio que abre una replica lo verifica otra, y un reinicio
 * no lo pierde. El reloj se inyecta.
 *
 * <p>F1.L4.M17: en un retiro el desafio puede abrirse LIGADO a ese retiro (cuenta, destino, monto, moneda y clave); la
 * evidencia lleva la huella en el claim {@code ligadura} y {@code nucleo-financiero} la compara con lo que ejecuta.
 */
@Service
public class CU04StepUp {
    private static final Set<String> PROPOSITOS = Stream.concat(
                    LigaduraDeRetiro.PROPOSITOS.stream(), Stream.of("CAMBIO_CUENTA", "ADMIN"))
            .collect(Collectors.toUnmodifiableSet());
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
    private final DesafiosDeStepUpRepositorio desafios;
    private final Reloj reloj;
    private final CorreoDeAccesoRepositorio correos;
    private final FactorPorCorreoDeOperador correoDeOperador;
    private final UsuarioRepositorio usuarios = new UsuarioRepositorio();

    public CU04StepUp(
            Datos datos,
            AccesoRepositorio accesos,
            DesafioDeFactor desafio,
            EmisorDeAcceso emisor,
            Outbox outbox,
            @Value("${aportaya.mfa.vigencia-evidencia:PT5M}") Duration vigenciaDeLaEvidencia,
            @Value("${aportaya.mfa.audiencia-evidencia:aportaya-nucleo-financiero}") String audiencia,
            @Value("${aportaya.acceso.recuperacion.enfriamiento-factor:PT24H}") Duration enfriamientoDelFactor,
            DesafiosDeStepUpRepositorio desafios,
            Reloj reloj,
            CorreoDeAccesoRepositorio correos) {
        this(
                datos,
                accesos,
                desafio,
                emisor,
                outbox,
                vigenciaDeLaEvidencia,
                audiencia,
                enfriamientoDelFactor,
                desafios,
                reloj,
                correos,
                FactorPorCorreoDeOperador.APAGADO);
    }

    @Autowired
    public CU04StepUp(
            Datos datos,
            AccesoRepositorio accesos,
            DesafioDeFactor desafio,
            EmisorDeAcceso emisor,
            Outbox outbox,
            @Value("${aportaya.mfa.vigencia-evidencia:PT5M}") Duration vigenciaDeLaEvidencia,
            @Value("${aportaya.mfa.audiencia-evidencia:aportaya-nucleo-financiero}") String audiencia,
            @Value("${aportaya.acceso.recuperacion.enfriamiento-factor:PT24H}") Duration enfriamientoDelFactor,
            DesafiosDeStepUpRepositorio desafios,
            Reloj reloj,
            CorreoDeAccesoRepositorio correos,
            FactorPorCorreoDeOperador correoDeOperador) {
        this.correoDeOperador = correoDeOperador;
        this.correos = correos;
        this.desafios = desafios;
        this.reloj = reloj;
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
    @ConTurno
    @Transactional
    public Desafio abrir(String proposito, ContextoSesion ctx) {
        return abrir(proposito, Optional.empty(), Optional.empty(), ctx);
    }

    /** v2: con atadura, la evidencia que salga confirma ese acto, ese recurso y ese monto, y nada mas. */
    @ConTurno
    @Transactional
    public Desafio abrir(String proposito, Optional<AtaduraDeEvidencia> atadura, ContextoSesion ctx) {
        return abrir(proposito, atadura, Optional.empty(), ctx);
    }

    /** F1.L4.M17: con ligadura, la evidencia de un retiro confirma ESE retiro (cuenta, destino, monto, moneda y clave). */
    @ConTurno
    @Transactional
    public Desafio abrir(
            String proposito,
            Optional<AtaduraDeEvidencia> atadura,
            Optional<LigaduraDeRetiro> ligadura,
            ContextoSesion ctx) {
        if (!PROPOSITOS.contains(proposito)) {
            throw new ErrorDeNegocio(CodigoError.de(4, 8), "Ese proposito no admite segundo factor.");
        }
        EsperaTrasRecuperarClave.exigirCumplida(datos, accesos, proposito, enfriamientoDelFactor, reloj.ahora(), ctx);
        if (atadura.isPresent() && !AtaduraDeEvidencia.PROPOSITO.equals(proposito)) {
            throw new ErrorDeNegocio(
                    AtaduraDeEvidencia.ATADURA_INVALIDA,
                    "Solo una firma de operador (ADMIN) se ata a un acto, un recurso y un monto.");
        }
        if (ligadura.filter(l -> !l.proposito().equals(proposito)).isPresent()) {
            throw new ErrorDeNegocio(
                    AtaduraDeEvidencia.ATADURA_INVALIDA, "La ligadura es de otro proposito que el del desafio.");
        }
        if (ligadura.isEmpty() && LigaduraDeRetiro.obligatoriaPara(proposito)) {
            throw new ErrorDeNegocio(
                    AtaduraDeEvidencia.ATADURA_INVALIDA,
                    "Para confirmar un pago hacen falta la cuenta, el destino, el monto, la moneda y la clave.");
        }
        String tipo = datos.conContexto(ctx, dsl -> accesos.factorActivo(dsl, ctx.usuarioId()))
                .or(() -> factorDeCorreoDelOperador(ctx))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(4, 6), "Tenes que enrolar tu segundo factor antes de continuar."));
        Instant ahora = reloj.ahora();
        EsperaTrasReinscribir.exigirCumplida(datos, accesos, enfriamientoDelFactor, ahora, ctx);
        // F1.L4.M16: una sola resolucion de factor y de entrega para el login y el step-up. Antes el step-up llamaba la
        // sobrecarga SIN destino y el titular nunca recibia el codigo por correo.
        String destino = "CORREO".equals(tipo)
                ? datos.conContexto(ctx, dsl -> correos.correoVerificadoDe(dsl, ctx.usuarioId()))
                        .orElse(null)
                : null;
        UUID id = "CORREO".equals(tipo)
                ? desafio.emitir(ctx.usuarioId(), tipo, destino)
                : desafio.emitir(ctx.usuarioId(), tipo);
        Instant vence = ahora.plus(VIDA_DEL_DESAFIO);
        // La politica de fila de desafio_step_up solo admite al sistema: la persona no lee ni escribe sus desafios. Lo
        // escribe
        // el proceso, solo lo que dura la sentencia y siempre a nombre de quien esta en la sesion (como los codigos).
        datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    desafios.abrir(
                            dsl,
                            id,
                            ctx.usuarioId(),
                            proposito,
                            tipo,
                            ahora,
                            vence,
                            atadura.orElse(null),
                            ligadura.map(LigaduraDeRetiro::huella).orElse(null));
                    return null;
                }));
        return new Desafio(id, vence, tipo);
    }

    /**
     * D39 (solo TEST, interruptor encendido): el operador que no enrolo TOTP firma con el codigo de su correo
     * verificado. Apagado, o sin correo verificado, no hay factor y rige el 4.6 de siempre.
     */
    private Optional<String> factorDeCorreoDelOperador(ContextoSesion ctx) {
        if (!correoDeOperador.encendido()) {
            return Optional.empty();
        }
        return datos.conContexto(
                ctx,
                dsl -> usuarios.perfilDe(dsl, ctx.usuarioId()).esOperador()
                                && correos.correoVerificadoDe(dsl, ctx.usuarioId())
                                        .isPresent()
                        ? Optional.of("CORREO")
                        : Optional.<String>empty());
    }

    /**
     * {@code noRollbackFor}: el desafio se consume en el PRIMER intento aunque el codigo sea malo. Si el rechazo deshiciera
     * esa escritura, un codigo equivocado dejaria el desafio vivo y la fuerza bruta podria reintentar sobre el mismo.
     */
    @ConTurno
    @Transactional(noRollbackFor = ErrorDeNegocio.class)
    public Evidencia verificar(UUID desafioId, String valor, ContextoSesion ctx) {
        // Un solo uso, acierte o no: reintentar sobre el mismo desafio es lo que la fuerza bruta necesita. REV-13 B3:
        // solo lo consume SU DUENO; otro usuario que conozca el id no lo quema. El UPDATE condicional de la base decide
        // (de dos presentaciones simultaneas, entre replicas tambien, gana una).
        Abierto a = datos.conContexto(
                        ctx,
                        dsl -> Datos.comoSistema(
                                dsl, () -> desafios.consumir(dsl, desafioId, ctx.usuarioId(), reloj.ahora())))
                .orElseThrow(
                        () -> new ErrorDeNegocio(CodigoError.de(4, 8), "Ese desafio ya se uso, vencio o no es tuyo."));
        // Tambien al cerrar: un desafio abierto antes de recuperar la clave no firma nada despues.
        var recuperada = EsperaTrasRecuperarClave.exigirCumplida(
                datos, accesos, a.proposito(), enfriamientoDelFactor, reloj.ahora(), ctx);
        if (!desafio.validar(ctx.usuarioId(), a.tipoDeFactor(), valor)) {
            throw new ErrorDeNegocio(CodigoError.de(4, 4), "Ese codigo ya no sirve. Pedi uno nuevo.");
        }
        var emitida = emisor.emitirEvidencia(
                ctx.usuarioId(),
                a.proposito(),
                desafioId,
                amr(a.tipoDeFactor()),
                vigenciaDeLaEvidencia,
                LigaduraDeRetiro.audienciaDe(a.proposito(), audiencia),
                a.atadura(),
                a.huellaDeLigadura(),
                recuperada);
        UUID jti = jtiDe(emitida.token());
        if (AtaduraDeEvidencia.PROPOSITO.equals(a.proposito())) {
            // REV-13 B4: la emision de una evidencia de OPERADOR deja rastro, en la MISMA transaccion (outbox, regla
            // 98.3.3). auditoria ya escucha aportaya.identidad.usuario_interno_* y lo escribe en bitacora_evento.
            datos.conContexto(ctx, dsl -> {
                outbox.emitir(dsl, RastroDeStepUp.emision(ctx, desafioId, jti, a, emitida.expiraEn(), reloj.ahora()));
                return null;
            });
        }
        return new Evidencia(emitida.token(), emitida.expiraEn(), jti);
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

    public record Desafio(UUID id, Instant expiraEn, String tipoDeFactor) {
        /** Sin tipo de factor conocido (la app lo muestra como codigo generico). */
        public Desafio(UUID id, Instant expiraEn) {
            this(id, expiraEn, null);
        }
    }

    public record Evidencia(String jwt, Instant expiraEn, UUID jti) {}
}
