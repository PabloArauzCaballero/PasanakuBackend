package bo.aportaya.identidad.socios.aplicacion;

import bo.aportaya.identidad.aplicacion.EmisorDeInvitaciones;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import bo.aportaya.identidad.socios.infraestructura.TokensDeInvitacionDeSocio;
import bo.aportaya.identidad.socios.infraestructura.UrlDelPortalDeSocios;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-145 (lado identidad) · la cuenta, el rol global {@code ANUNCIANTE} y la invitacion del usuario de un socio.
 *
 * <p>Lo pide SOLO publicidad ({@code SERVICIO_PUBLICIDAD}), duena del vinculo socio-usuario y de su rol por socio.
 * Identidad pone la cuenta, el rol global y el correo; nunca sabe que rol tiene la persona EN el socio.
 *
 * <ul>
 *   <li><b>Idempotente por clave</b>: la misma clave devuelve el mismo usuario y no manda otro correo. Dos pedidos
 *       simultaneos con la misma clave se ordenan con un candado de transaccion sobre la clave (la precondicion va en
 *       la escritura, regla 96.3.2) y el indice unico {@code uq_token_verificacion_idem} cierra la carrera por usuario.
 *   <li><b>Personal interno no</b>: el correo de un operador → 422 AP-CU145-07 (el rol de anunciante no es del
 *       personal, {@code RolesParaPersonalInterno}).
 *   <li><b>El correo sale despues del commit</b> y el enlace apunta al portal de socios con el token en el fragmento.
 * </ul>
 *
 * <p><b>Cuenta nueva (E7).</b> {@code identidad.usuario} exige telefono unico y fecha de nacimiento (R-SEG-18). Los declara
 * quien invita, igual que los de un operador (GU-17); sin ellos, 422 AP-CU145-09 y no se escribe nada.
 */
@Service
public class InvitacionesDeSocio {

    /** El «usuario» del proceso en {@code app.usuario_id}, igual que la aceptacion de invitaciones. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000c1");

    static final CodigoError PERSONAL_INTERNO_NO_INVITABLE = CodigoError.de(145, 7);
    static final CodigoError OPERACION_DE_OTRA_INVITACION = CodigoError.de(145, 8);
    static final CodigoError DEMASIADOS_ENVIOS = CodigoError.de(145, 15);
    static final String ROL = "ANUNCIANTE";
    private static final String MOTIVO_REVOCACION = "CU-145: ya no representa a ningun socio";

    private final Datos datos;
    private final TokensDeInvitacionDeSocio tokens;
    private final AccesosRepositorio accesos;
    private final EmisorDeInvitaciones emisor;
    private final UrlDelPortalDeSocios portal;
    private final PersonasDeSocio personas;
    private final Reloj reloj;

    public InvitacionesDeSocio(
            Datos datos,
            TokensDeInvitacionDeSocio tokens,
            AccesosRepositorio accesos,
            EmisorDeInvitaciones emisor,
            UrlDelPortalDeSocios portal,
            PersonasDeSocio personas,
            Reloj reloj) {
        this.datos = datos;
        this.tokens = tokens;
        this.accesos = accesos;
        this.emisor = emisor;
        this.portal = portal;
        this.personas = personas;
        this.reloj = reloj;
    }

    public record Entrada(
            String correo, String nombre, UUID socioComercialId, String telefono, LocalDate fechaNacimiento) {
        @Override
        public String toString() {
            return "Entrada[correo=REDACTADO, socioComercialId=" + socioComercialId + "]";
        }
    }

    /** {@code invitacionEnviada = false}: la cuenta ya tenia TOTP confirmado y no hace falta credencial nueva. */
    public record Invitado(UUID usuarioId, boolean yaExistia, boolean invitacionEnviada) {}

    @Transactional
    public Invitado invitar(UUID clave, Entrada entrada, ContextoSesion servicio) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        String correo = entrada.correo().trim().toLowerCase(Locale.ROOT);
        return datos.conContexto(deSistema(servicio), dsl -> {
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "invitacion-socio:" + clave);
            Optional<TokensDeInvitacionDeSocio.Previa> previa = tokens.porClave(dsl, clave);
            if (previa.isPresent()) {
                return repetida(dsl, previa.get(), correo);
            }
            Optional<UUID> existente = usuarioPorCorreo(dsl, correo);
            UUID usuario = existente.isPresent()
                    ? existente.get()
                    : personas.abrirCuenta(
                            dsl, correo, entrada.nombre(), entrada.telefono(), entrada.fechaNacimiento());
            return darAcceso(dsl, usuario, correo, clave, existente.isPresent(), servicio, ahora);
        });
    }

    /**
     * E7 · el acceso de alguien que el negocio ya tenia vinculado: lo mismo que invitar, sin que nadie escriba su correo.
     * Vacio si la persona no existe (404).
     */
    @Transactional
    public Optional<Invitado> habilitar(UUID clave, UUID usuarioId, ContextoSesion servicio) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(deSistema(servicio), dsl -> {
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "invitacion-socio:" + clave);
            Optional<String> correo = correoDe(dsl, usuarioId);
            if (correo.isEmpty()) {
                return Optional.empty();
            }
            Optional<TokensDeInvitacionDeSocio.Previa> previa = tokens.porClave(dsl, clave);
            return Optional.of(
                    previa.isPresent()
                            ? repetida(dsl, previa.get(), correo.get())
                            : darAcceso(dsl, usuarioId, correo.get(), clave, true, servicio, ahora));
        });
    }

    /** El rol del portal y, si todavia no puede entrar, su credencial; a quien ya entra solo se le avisa. */
    private Invitado darAcceso(
            DSLContext dsl,
            UUID usuario,
            String correo,
            UUID clave,
            boolean yaExistia,
            ContextoSesion servicio,
            OffsetDateTime ahora) {
        if (esPersonalInterno(dsl, usuario)) {
            throw new ErrorDeNegocio(
                    PERSONAL_INTERNO_NO_INVITABLE,
                    "Ese correo es de una persona del equipo interno: no puede ser usuario de un socio.");
        }
        asegurarRol(dsl, usuario, servicio.usuarioId(), ahora);
        String origenDeLaTraza = servicio.traza().id();
        if (tieneTotpConfirmado(dsl, usuario)) {
            // R0-H3: la clave queda tomada aunque no se emita credencial; si no, reusarla con otro correo
            // invitaba a otra persona (AP-CU145-08 nunca saltaba).
            tokens.registrarSinCredencial(
                    dsl,
                    usuario,
                    TokensDeCuentaRepositorio.enmascarar(correo),
                    clave,
                    ahora,
                    "0.0.0.0",
                    "servicio-publicidad",
                    correlacion(origenDeLaTraza));
            emisor.avisarAccesoDeSocio(correo, portal.valor());
            return new Invitado(usuario, yaExistia, false);
        }
        emitir(dsl, usuario, correo, clave, ahora, origenDeLaTraza);
        return new Invitado(usuario, yaExistia, true);
    }

    private static Optional<String> correoDe(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        "SELECT correo FROM identidad.usuario WHERE id = ? AND eliminado_en IS NULL", usuarioId)
                .map(f -> f.get(0, String.class));
    }

    /**
     * E7 · un enlace nuevo; el anterior deja de servir. Vacio si la persona no existe o no tiene acceso de socio (404).
     * Quien ya activo su acceso no recibe otra credencial: {@code invitacionEnviada = false}.
     */
    @Transactional
    public Optional<Invitado> reenviar(UUID clave, UUID usuarioId, ContextoSesion servicio) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(deSistema(servicio), dsl -> {
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "invitacion-socio:" + clave);
            String correo = correoDe(dsl, usuarioId).orElse(null);
            if (correo == null
                    || !accesos.codigosDeRolesVigentes(dsl, usuarioId, ahora).contains(ROL)) {
                return Optional.empty();
            }
            Optional<TokensDeInvitacionDeSocio.Previa> previa = tokens.porClave(dsl, clave);
            if (previa.isPresent()) {
                return Optional.of(repetida(dsl, previa.get(), correo));
            }
            if (tieneTotpConfirmado(dsl, usuarioId)) {
                return Optional.of(new Invitado(usuarioId, true, false));
            }
            emitir(dsl, usuarioId, correo, clave, ahora, servicio.traza().id());
            return Optional.of(new Invitado(usuarioId, true, true));
        });
    }

    /** Emite y manda despues del commit, con el tope diario de la politica: nadie usa esto para llenarle el correo a otro. */
    private void emitir(DSLContext dsl, UUID usuario, String correo, UUID clave, OffsetDateTime ahora, String traza) {
        if (tokens.llegoAlTopeDiario(dsl, usuario, ahora)) {
            throw new ErrorDeNegocio(
                    DEMASIADOS_ENVIOS, "Ya le mandamos varias invitaciones a esa persona hoy. Proba de nuevo mañana.");
        }
        var emitido = tokens.emitir(
                dsl,
                usuario,
                TokensDeCuentaRepositorio.enmascarar(correo),
                clave,
                ahora,
                "0.0.0.0",
                "servicio-publicidad",
                correlacion(traza));
        emisor.enviarDespuesDelCommit(
                correo, portal.valor(), emitido.token(), Duration.between(ahora, emitido.expiraEn()));
    }

    /**
     * Quita el acceso al portal: revoca toda asignacion viva de {@code ANUNCIANTE}, invalida la invitacion sin usar y
     * cierra las sesiones de la persona. Idempotente: revocar a quien ya no tiene el rol no falla.
     *
     * @return {@code false} si el usuario no existe (404)
     */
    @Transactional
    public boolean revocar(UUID usuarioId, ContextoSesion servicio) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(deSistema(servicio), dsl -> {
            if (!dsl.fetchExists(dsl.selectOne().from("identidad.usuario").where("id = ?", usuarioId))) {
                return false;
            }
            var vivas = dsl.fetch(
                    """
                    SELECT a.id FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id
                    WHERE a.usuario_id = ? AND r.codigo = ? AND a.revocada_en IS NULL
                    """,
                    usuarioId,
                    ROL);
            for (var fila : vivas) {
                accesos.revocar(dsl, fila.get(0, UUID.class), MOTIVO_REVOCACION, ahora);
            }
            tokens.invalidarVivas(dsl, usuarioId, ahora);
            if (!vivas.isEmpty()) {
                accesos.cerrarSesionesDe(dsl, usuarioId, MOTIVO_REVOCACION, ahora);
            }
            return true;
        });
    }

    private Invitado repetida(DSLContext dsl, TokensDeInvitacionDeSocio.Previa previa, String correo) {
        String delUsuario = dsl.fetchOptional("SELECT correo FROM identidad.usuario WHERE id = ?", previa.usuarioId())
                .map(f -> f.get(0, String.class))
                .orElse("");
        if (!correo.equalsIgnoreCase(delUsuario)) {
            throw new ErrorDeNegocio(
                    OPERACION_DE_OTRA_INVITACION,
                    "Esa clave de idempotencia ya se uso para invitar a otra persona: usa una clave nueva.");
        }
        return new Invitado(previa.usuarioId(), true, previa.credencialEmitida());
    }

    private static Optional<UUID> usuarioPorCorreo(DSLContext dsl, String correo) {
        return dsl.fetchOptional(
                        "SELECT id FROM identidad.usuario WHERE lower(correo) = ? AND eliminado_en IS NULL", correo)
                .map(f -> f.get(0, UUID.class));
    }

    private static boolean esPersonalInterno(DSLContext dsl, UUID usuario) {
        return dsl.fetchExists(dsl.selectOne().from("identidad.usuario_interno").where("usuario_id = ?", usuario));
    }

    private static boolean tieneTotpConfirmado(DSLContext dsl, UUID usuario) {
        return dsl.fetchExists(dsl.selectOne()
                .from("identidad.factor_mfa")
                .where("usuario_id = ? AND tipo = 'TOTP' AND activo AND confirmado_en IS NOT NULL", usuario));
    }

    /** Una asignacion vigente por usuario, rol y ambito (R-SEG-08): si ya la tiene, no se duplica. */
    private void asegurarRol(DSLContext dsl, UUID usuario, UUID otorgante, OffsetDateTime ahora) {
        if (accesos.codigosDeRolesVigentes(dsl, usuario, ahora).contains(ROL)) {
            return;
        }
        UUID rolId = dsl.fetchOptional("SELECT id FROM identidad.rol WHERE codigo = ?", ROL)
                .map(f -> f.get(0, UUID.class))
                .orElseThrow(() -> new IllegalStateException("Falta el rol " + ROL + " (sembrar 10-roles-y-permisos)"));
        accesos.asignar(dsl, usuario, rolId, "GLOBAL", Optional.empty(), otorgante, Optional.empty(), ahora);
    }

    private static ContextoSesion deSistema(ContextoSesion servicio) {
        return ContextoSesion.deSistema(PROCESO, servicio.traza());
    }

    private static UUID correlacion(String traza) {
        try {
            return UUID.fromString(traza);
        } catch (IllegalArgumentException noEsUuid) {
            return UUID.nameUUIDFromBytes(traza.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
