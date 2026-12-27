package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.dominio.PoliticaDeClave;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.CandadoDePersona;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.identidad.infraestructura.LlavesDeFactor;
import bo.aportaya.identidad.infraestructura.RecuperacionesRepositorio;
import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.identidad.infraestructura.VerificadorTotp;
import bo.aportaya.identidad.socios.aplicacion.AceptacionDeSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La invitacion de un solo uso del operador: primer acceso (P-1) y los dos cierres de la recuperacion
 * asistida (P-4). CU-09 §10-§11.
 *
 * <p>Tres operaciones publicas, todas con el token de la persona y ninguna con sesion:
 * {@link #consultar} (no consume), {@link #iniciarFactor} (no consume) y {@link #completar} (consume, en
 * una sola transaccion con la clave, el factor, el corte de sesiones y la bitacora). Si algo falla, el
 * token no se consume; lo que si se cuenta es el intento fallido de un codigo o de la clave actual, y por
 * eso {@code completar} no lanza para rechazar: devuelve el resultado y el controlador lo traduce DESPUES
 * del commit (mismo patron que CU-04).
 *
 * <p>Vencido, usado, falso o de otro proposito responden lo mismo (AP-CU09-04): no se distingue.
 *
 * <p>MKT Ola 2 (CU-145): tambien acepta la invitacion del socio ({@code INVITACION_SOCIO}), con las mismas reglas
 * que el primer acceso del operador (clave elegida y TOTP obligatorio). El token de socio se busca por su propia
 * lectura ({@link AceptacionDeSocio}) cuando la del operador no lo encuentra.
 */
@Service
public class InvitacionesDeCuenta {

    /** El «usuario» del proceso en {@code app.usuario_id}: un endpoint sin sesion no es una persona. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000c1");

    private final Datos datos;
    private final TokensDeCuentaRepositorio tokens;
    private final UsuarioRepositorio usuarios;
    private final CredencialRepositorio credenciales;
    private final RecuperacionesRepositorio recuperaciones;
    private final FactorDeInvitacion factor;
    private final CodigosDeRespaldo respaldos;
    private final HasheadorDeCredencial hasheador;
    private final BitacoraDeCuenta bitacora;
    private final Reloj reloj;
    private final ReglasDeClaveNueva claves;
    private final AceptacionDeSocio socio;

    @Autowired
    public InvitacionesDeCuenta(
            Datos datos,
            TokensDeCuentaRepositorio tokens,
            UsuarioRepositorio usuarios,
            CredencialRepositorio credenciales,
            RecuperacionesRepositorio recuperaciones,
            FactorTotpRepositorio factores,
            LlavesDeFactor llaves,
            VerificadorTotp verificador,
            HasheadorDeCredencial hasheador,
            BitacoraDeCuenta bitacora,
            Reloj reloj,
            @Value("${identidad.clave.largo-minimo:8}") int largoMinimoDeClave,
            @Value("${identidad.clave.no-se-repiten:5}") int clavesQueNoSeRepiten,
            AceptacionDeSocio socio,
            CodigosDeRespaldo respaldos) {
        this.respaldos = respaldos;
        this.socio = socio;
        this.datos = datos;
        this.tokens = tokens;
        this.usuarios = usuarios;
        this.credenciales = credenciales;
        this.recuperaciones = recuperaciones;
        this.factor = new FactorDeInvitacion(factores, llaves, verificador);
        this.hasheador = hasheador;
        this.bitacora = bitacora;
        this.reloj = reloj;
        this.claves = new ReglasDeClaveNueva(
                new PoliticaDeClave(largoMinimoDeClave, clavesQueNoSeRepiten), credenciales, hasheador);
    }

    public record Consulta(AlcanceDeCuenta alcance, String nombres, OffsetDateTime venceEn) {}

    public record Entrada(String token, String claveNueva, String claveActual, UUID factorId, String codigo) {
        @Override
        public String toString() {
            return "Entrada[REDACTADA]";
        }
    }

    /** El resultado de completar: o termino, o hay un rechazo para traducir despues del commit. */
    public record Resultado(
            AlcanceDeCuenta alcance, int sesionesCerradas, ErrorDeNegocio rechazo, List<String> codigosDeRespaldo) {
        /** Los codigos son credenciales: no salen ni en un log ni en el mensaje de una prueba. */
        @Override
        public String toString() {
            return "Resultado[" + alcance + ", codigos=" + codigosDeRespaldo.size() + "]";
        }

        public boolean exito() {
            return rechazo == null;
        }
    }

    public record Origen(String ip, String agente, Traza traza) {}

    @Transactional(readOnly = true)
    public Consulta verificarVigencia(String token, Origen origen) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(deSistema(origen), dsl -> {
            var vigente = vigente(dsl, token, ahora, false).orElseThrow(InvitacionesDeCuenta::tokenInvalido);
            return new Consulta(
                    vigente.alcance(),
                    tokens.nombresDe(dsl, vigente.usuarioId()).orElse(""),
                    vigente.expiraEn());
        });
    }

    /** La semilla en claro sale SOLO en esta respuesta y no se loguea. No consume el token. */
    @Transactional
    public EnrolarTotp.Inicio iniciarFactor(String token, Origen origen) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(deSistema(origen), dsl -> {
            var vigente = vigente(dsl, token, ahora, false).orElseThrow(InvitacionesDeCuenta::tokenInvalido);
            if (!vigente.alcance().pideFactor()) {
                throw tokenInvalido();
            }
            return factor.iniciar(dsl, vigente.usuarioId());
        });
    }

    @ConTurno
    @Transactional
    public Resultado completar(Entrada entrada, Origen origen) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(deSistema(origen), dsl -> {
            // Primero la persona y despues el enlace: un ingreso toca el autenticador y los enlaces con el candado
            // tomado.
            vigente(dsl, entrada.token(), ahora, false).ifPresent(v -> CandadoDePersona.tomar(dsl, v.usuarioId()));
            var vigente = vigente(dsl, entrada.token(), ahora, true).orElse(null);
            if (vigente == null) {
                return rechazo(null, tokenInvalido());
            }
            AlcanceDeCuenta alcance = vigente.alcance();
            UUID usuario = vigente.usuarioId();

            if (alcance.pideClaveActual()) {
                Optional<String> hash = usuarios.hashDeCredencial(dsl, usuario);
                boolean coincide = entrada.claveActual() != null
                        && hash.isPresent()
                        && hasheador.coincide(entrada.claveActual().toCharArray(), hash.get());
                if (!coincide) {
                    tokens.registrarIntentoFallido(dsl, vigente.tokenId(), ahora);
                    return rechazo(alcance, new ErrorDeNegocio(CodigoError.de(9, 1), "La clave actual no coincide."));
                }
            }
            if (alcance.pideClaveNueva()) {
                ErrorDeNegocio debil = claves.evaluar(dsl, usuario, entrada.claveNueva());
                if (debil != null) {
                    return rechazo(alcance, debil);
                }
            }
            Instant paso = null;
            if (alcance.pideFactor()) {
                var comprobacion = factor.comprobar(dsl, usuario, entrada.factorId(), entrada.codigo(), ahora);
                if (comprobacion.rechazo() != null) {
                    if (comprobacion.cuentaComoIntento()) {
                        tokens.registrarIntentoFallido(dsl, vigente.tokenId(), ahora);
                    }
                    return rechazo(alcance, comprobacion.rechazo());
                }
                paso = comprobacion.paso();
            }

            // Desde aca todo se escribe o nada: cualquier excepcion revierte la transaccion entera.
            if (alcance.pideClaveNueva()) {
                // F1.L4.M04: el alta no deja clave provisional; la primera credencial nace aca, elegida por la persona.
                credenciales.fijarClave(
                        dsl,
                        usuario,
                        hasheador.hashear(entrada.claveNueva().toCharArray()),
                        hasheador.parametros(),
                        ahora);
                dsl.execute(
                        "UPDATE identidad.usuario_interno SET debe_cambiar_contrasena = false WHERE usuario_id = ?",
                        usuario);
            }
            List<String> codigos = List.of();
            if (alcance.pideFactor()) {
                factor.activar(dsl, usuario, entrada.factorId(), paso, ahora);
                codigos = respaldos.renovarSiEsOperador(dsl, usuario, ahora);
            }
            // R-SEG-11: lo que colgaba de la credencial o del factor viejo se corta, sin excepcion.
            int cerradas = credenciales.cerrarSesiones(
                    dsl, usuario, Optional.empty(), ReglasDeClaveNueva.motivoDelCorte(alcance), ahora);
            credenciales.quitarConfianza(dsl, usuario);
            if (!tokens.consumir(dsl, vigente.tokenId(), ahora)) {
                throw tokenInvalido();
            }
            recuperaciones.marcarCompletadaPorToken(dsl, vigente.tokenId(), ahora);
            if (socio != null && socio.registrarSiEsDeSocio(dsl, vigente, cerradas, origen, ahora)) {
                return new Resultado(alcance, cerradas, null, codigos);
            }

            BitacoraDeCuenta.Accion accion =
                    switch (alcance) {
                        case ALTA -> BitacoraDeCuenta.Accion.INVITACION_ACEPTADA;
                        case CLAVE -> BitacoraDeCuenta.Accion.CLAVE_RESTABLECIDA;
                        case FACTOR -> BitacoraDeCuenta.Accion.FACTOR_REINSCRITO;
                        case ENROLAR -> BitacoraDeCuenta.Accion.FACTOR_ACTIVADO;
                    };
            bitacora.registrar(
                    dsl,
                    accion,
                    usuario,
                    BitacoraDeCuenta.titular(usuario),
                    "Cumplimiento del enlace de un solo uso",
                    Map.of("alcance", alcance.name(), "sesionesCerradas", cerradas),
                    correlacion(origen),
                    ahora);
            return new Resultado(alcance, cerradas, null, codigos);
        });
    }

    /** El token vivo del operador o, si no lo es, el del socio (MKT Ola 2, CU-145). */
    private Optional<TokensDeCuentaRepositorio.Vigente> vigente(
            DSLContext dsl, String token, OffsetDateTime ahora, boolean paraActualizar) {
        // CU-194: el permiso de primer enrolamiento no reemplaza un autenticador; si aparecio uno, ya no sirve.
        var delOperador = tokens.vigente(dsl, token, ahora, paraActualizar)
                .filter(v -> v.alcance() != AlcanceDeCuenta.ENROLAR || !factor.yaTuvoUno(dsl, v.usuarioId()));
        return delOperador.isPresent() || socio == null
                ? delOperador
                : socio.vigente(dsl, token, ahora, paraActualizar);
    }

    private static Resultado rechazo(AlcanceDeCuenta alcance, ErrorDeNegocio error) {
        return new Resultado(alcance, 0, error, List.of());
    }

    static ErrorDeNegocio tokenInvalido() {
        return new ErrorDeNegocio(
                CodigoError.de(9, 4), "Ese enlace ya no sirve. Pedi otra invitacion o recupera tu acceso.");
    }

    private static ContextoSesion deSistema(Origen origen) {
        return ContextoSesion.deSistema(PROCESO, origen.traza());
    }

    private static UUID correlacion(Origen origen) {
        return UUID.fromString(origen.traza().id());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
