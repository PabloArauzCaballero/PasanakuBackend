package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.dominio.ExigeSegundoFactor;
import bo.aportaya.identidad.dominio.FactorAdmisible;
import bo.aportaya.identidad.dominio.FactorPorCorreoDeOperador;
import bo.aportaya.identidad.dominio.PerfilDeAcceso;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.PuedeAutenticarse;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-04 · Autenticar con MFA y registrar dispositivo.
 *
 * <p>Una sola transaccion, y **no lanza para rechazar**: el intento fallido tiene que
 * quedar escrito, y una excepcion lo revertiria junto con todo lo demas. Devuelve un
 * {@link ResultadoDeAutenticacion} y la pagina lo traduce despues del {@code COMMIT}.
 *
 * <p>El ingreso no lleva clave de idempotencia: cada intento ES un hecho distinto y
 * queda registrado. Reintentar no debe colapsar dos intentos en uno — al reves, es
 * justo lo que hay que poder contar.
 */
@Service
public class CU04Autenticar {

    private static final String FACTOR_CORREO = "CORREO";
    private static final String NO_HABILITADA = "Tu cuenta no esta habilitada para ingresar. Escribinos a soporte.";

    private final Datos datos;
    private final UsuarioRepositorio usuarios;
    private final AccesoRepositorio accesos;
    private final HasheadorDeCredencial hasheador;
    private final DesafioDeFactor desafio;
    private final CorreoDeAccesoRepositorio correos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final FactorPorCorreoDeOperador correoDeOperador;
    private final CU194AccesoDeOperador operador;
    private final CierreDeIntento cierre;

    private final CredencialSenuelo senuelo;
    private IngresoDePersona persona;

    public CU04Autenticar(
            Datos datos,
            UsuarioRepositorio usuarios,
            AccesoRepositorio accesos,
            HasheadorDeCredencial hasheador,
            DesafioDeFactor desafio,
            CorreoDeAccesoRepositorio correos,
            Outbox outbox,
            Reloj reloj,
            FactorPorCorreoDeOperador correoDeOperador,
            CU194AccesoDeOperador operador) {
        this.operador = operador;
        this.correoDeOperador = correoDeOperador;
        this.datos = datos;
        this.usuarios = usuarios;
        this.accesos = accesos;
        this.hasheador = hasheador;
        this.senuelo = new CredencialSenuelo(hasheador);
        this.desafio = desafio;
        this.correos = correos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.cierre = new CierreDeIntento(accesos, outbox);
        this.persona = new IngresoDePersona(
                FrenoDeIngreso.porOmision(accesos, outbox), Optional.empty(), cierre, hasheador, desafio);
    }

    /** CU-04 §2a: con los plazos de la configuracion, y el codigo fuera del pedido. */
    @Autowired
    void conFreno(FrenoDeIngreso frenoDeIngreso, EnvioDelCodigoDeIngreso envioDelCodigo) {
        this.persona = new IngresoDePersona(frenoDeIngreso, Optional.of(envioDelCodigo), cierre, hasheador, desafio);
    }

    @ConTurno
    @Transactional
    public ResultadoDeAutenticacion ejecutar(EntradaAutenticacion entrada, PoliticaDeIntentos politica) {
        OffsetDateTime ahora = reloj.ahora().atOffset(java.time.ZoneOffset.UTC);
        // El ingreso es la unica operacion que corre SIN sesion previa: el contexto
        // es el del sistema, y las politicas de fila del rol `sistema` son las que
        // permiten leer la fila del usuario que todavia no se autentico.
        ContextoSesion ctx =
                ContextoSesion.deSistema(EntradaAutenticacion.PROCESO_INGRESO, new Traza(entrada.trazaId()));

        return datos.conContexto(ctx, dsl -> autenticar(dsl, entrada, politica, ahora));
    }

    private ResultadoDeAutenticacion autenticar(
            DSLContext dsl, EntradaAutenticacion entrada, PoliticaDeIntentos politica, OffsetDateTime ahora) {
        // CU-195: en el ingreso, donde se pide el TOTP vale tambien un codigo de respaldo.
        DesafioDeFactor desafio = operador.conRespaldo(this.desafio, dsl, entrada, ahora);
        Optional<UUID> usuarioId = entrada.esCorreo()
                ? usuarios.porCorreo(dsl, entrada.identificador())
                : usuarios.porTelefono(dsl, entrada.identificador());
        // IDCU-FRAGIL-101: un ingreso a la vez por usuario; el conteo de fallidos tiene que ver los anteriores.
        usuarioId.ifPresent(u -> accesos.serializarPorUsuario(dsl, u));
        UUID intentoId = accesos.registrarIntento(
                dsl, usuarioId, entrada.identificador(), entrada.ip(), entrada.agente(), entrada.huella(), ahora);

        PerfilDeAcceso perfil = usuarioId.map(u -> usuarios.perfilDe(dsl, u)).orElse(PerfilDeAcceso.participante());
        // Las personas no se bloquean por claves ajenas (§2a). El personal interno conserva el bloqueo de cuenta.
        FrenoDeIngreso.Estado estadoDelFreno = persona.freno().mirar(dsl, usuarioId, entrada, ahora);

        if (usuarioId.isEmpty()) {
            return persona.queNoExiste(dsl, intentoId, estadoDelFreno, entrada);
        }
        UUID usuario = usuarioId.get();

        if (!perfil.esOperador()) {
            var rechazo = persona.mirarLaClave(
                    dsl, usuario, intentoId, estadoDelFreno, entrada, () -> credencialCorrecta(dsl, usuario, entrada));
            if (rechazo.isPresent()) {
                return rechazo.get();
            }
        }

        if (perfil.esOperador()
                ? usuarios.tieneBloqueoVigente(dsl, usuario, ahora)
                : persona.otroBloqueo(dsl, usuario, ahora)) {
            return cierre.cerrar(
                    dsl,
                    intentoId,
                    "CUENTA_BLOQUEADA",
                    persona.noHabilitada(
                            estadoDelFreno, entrada, perfil, "Tu cuenta esta bloqueada temporalmente por seguridad."));
        }

        if (perfil.esOperador() && !credencialCorrecta(dsl, usuario, entrada)) {
            if (cierre.bloquearSiCorresponde(dsl, usuario, entrada, politica, ahora)) {
                return cierre.cerrar(
                        dsl,
                        intentoId,
                        "DEMASIADOS_INTENTOS",
                        ResultadoDeAutenticacion.rechazado(
                                CodigoError.de(4, 5), "Demasiados intentos. Volve a probar mas tarde."));
            }
            return cierre.cerrar(dsl, intentoId, "CREDENCIAL_INVALIDA", FrenoDeIngreso.noCoinciden());
        }

        // IDCU-SEG-075: una cuenta suspendida, bloqueada o de baja no abre sesion. Se mira
        // DESPUES de la credencial: decir «esa cuenta esta suspendida» a quien no sabe la
        // clave contaria el estado de la cuenta de otro. El codigo es el de cuenta
        // bloqueada del contrato; el motivo queda distinto en el intento, para auditar.
        // CU-134 (D-6): el participante suspendido si entra, con alcance restringido (lo pone EmitirAcceso).
        Optional<String> estado = usuarios.estadoDe(dsl, usuario);
        if (!PuedeAutenticarse.segun(estado) && !PuedeAutenticarse.conAlcanceRestringido(estado, perfil.esOperador())) {
            return cierre.cerrar(
                    dsl,
                    intentoId,
                    "CUENTA_NO_HABILITADA",
                    persona.noHabilitada(estadoDelFreno, entrada, perfil, NO_HABILITADA));
        }

        // GU-18 (CU-136): una cuenta de servicio vencida o revocada no abre sesion, aunque su clave sea correcta.
        if (usuarios.cuentaDeServicioNoVigente(dsl, usuario, ahora)) {
            return cierre.cerrar(
                    dsl,
                    intentoId,
                    "CUENTA_DE_SERVICIO_NO_VIGENTE",
                    persona.noHabilitada(estadoDelFreno, entrada, perfil, NO_HABILITADA));
        }

        var dispositivo = accesos.dispositivoPorHuella(dsl, usuario, entrada.huella(), entrada.plataforma(), ahora);
        Optional<String> enrolado = accesos.factorActivo(dsl, usuario);

        // El participante que no enrolo ningun factor pero confirmo su correo en el alta
        // recibe el codigo por ese correo. Antes se le pedia un codigo que nunca se
        // emitia y que ninguno validaba: no podia entrar desde un telefono nuevo. Al
        // operador no le alcanza el correo (R-SEG-10): sigue exigiendo TOTP enrolado. D39: SOLO en TEST, con el
        // interruptor encendido, el operador sin TOTP recibe el codigo por su correo verificado.
        Optional<String> correoDeAcceso = (!perfil.esOperador() || correoDeOperador.encendido())
                        && enrolado.map(FACTOR_CORREO::equals).orElse(true)
                ? correos.correoVerificadoDe(dsl, usuario)
                : Optional.empty();
        Optional<String> factor =
                enrolado.isEmpty() && correoDeAcceso.isPresent() ? Optional.of(FACTOR_CORREO) : enrolado;

        boolean superAdmin = usuarios.esSuperAdmin(dsl, usuario);
        // CU-194: el operador sin autenticador lo activa desde aca. Con D39 encendido (solo TEST) sigue entrando por
        // correo.
        boolean sinAutenticador = perfil.esOperador()
                && !enrolado.map("TOTP"::equals).orElse(false)
                && (superAdmin || !correoDeOperador.encendido());
        if (sinAutenticador) {
            var primero = operador.primerEnrolamiento(dsl, usuario, entrada, desafio, ahora);
            if (primero.isPresent()) {
                return cierre.cerrarContando(dsl, intentoId, usuario, entrada, politica, ahora, primero.get());
            }
        }
        if (superAdmin) {
            var rechazo = new TripleFactorSuperAdmin(desafio, correos)
                    .verificar(dsl, usuario, entrada, enrolado, dispositivo.confiable());
            if (rechazo.isPresent()) {
                return cierre.cerrarContando(dsl, intentoId, usuario, entrada, politica, ahora, rechazo.get());
            }
        }

        if (perfil.esOperador() && factor.isEmpty()) {
            // Una asignacion de rol sin factor deja al operador afuera, y eso es lo
            // correcto: entrar sin segundo factor seria peor que no entrar.
            return cierre.cerrar(
                    dsl,
                    intentoId,
                    "FACTOR_NO_ENROLADO",
                    ResultadoDeAutenticacion.rechazado(
                            CodigoError.de(4, 6), "Tenes que enrolar tu segundo factor antes de entrar."));
        }
        if (factor.isPresent() && !FactorAdmisible.para(perfil, factor.get(), correoDeOperador)) {
            return cierre.cerrar(
                    dsl,
                    intentoId,
                    "FACTOR_NO_ADMISIBLE",
                    ResultadoDeAutenticacion.rechazado(
                            CodigoError.de(4, 7), "Ese tipo de factor no se admite para tu rol."));
        }

        // La cuenta pendiente de aprobacion entra sin confiar el dispositivo ni activarse:
        // abrir la sesion no aprueba nada.
        if (!perfil.esOperador() && estadoDelFreno.pideCodigo()) {
            var rechazo = persona.pasoMas(dsl, usuario, intentoId, estadoDelFreno, entrada, factor, correoDeAcceso);
            if (rechazo.isPresent()) {
                return rechazo.get();
            }
        } else if (!superAdmin && ExigeSegundoFactor.decidir(perfil, entrada.operacionSensible())) {
            if (entrada.factorPresentado().isEmpty()) {
                factor.ifPresent(tipo -> desafio.emitir(usuario, tipo, correoDeAcceso.orElse(null)));
                if (desafio.entregaPorCorreoConfirmada(usuario)) {
                    return cierre.cerrar(
                            dsl,
                            intentoId,
                            "FACTOR_REQUERIDO",
                            ResultadoDeAutenticacion.factorEnviadoPorCorreo(dispositivo.confiable()));
                }
                return cierre.cerrar(
                        dsl,
                        intentoId,
                        "FACTOR_REQUERIDO",
                        ResultadoDeAutenticacion.faltaSegundoFactor(dispositivo.confiable()));
            }
            boolean valido = (perfil.esOperador() || !estadoDelFreno.sinMasCodigos())
                    && factor.map(tipo -> desafio.validar(
                                    usuario, tipo, entrada.factorPresentado().get()))
                            .orElse(false);
            if (!valido) {
                return cierre.cerrar(
                        dsl,
                        intentoId,
                        "TOKEN_VENCIDO",
                        ResultadoDeAutenticacion.rechazado(
                                CodigoError.de(4, 4), "Ese codigo ya no sirve. Pedi uno nuevo."));
            }
        }

        if (perfil.esOperador()
                && correoDeOperador.encendido()
                && factor.map(FACTOR_CORREO::equals).orElse(false)) {
            // D39: la base (R-SEG-10) solo deja abrir sesion a un operador sin TOTP si la transaccion declara esto.
            dsl.fetch("SELECT set_config('aportaya.factor_correo_operador', 'si', true)");
        }
        var sesion =
                accesos.abrirSesion(dsl, usuario, dispositivo.id(), entrada.ip(), entrada.vigenciaDeSesion(), ahora);
        accesos.cerrarIntento(dsl, intentoId, true, null);
        if (perfil.esOperador()) {
            operador.alAbrirSesion(dsl, usuario, entrada, ahora);
        }
        outbox.emitir(dsl, CierreDeIntento.evento("identidad.sesion_iniciada", usuario, entrada));

        return ResultadoDeAutenticacion.sesionAbierta(
                usuario, sesion.id(), sesion.expiraEn(), dispositivo.confiable(), perfil.esOperador());
    }

    private boolean credencialCorrecta(DSLContext dsl, UUID usuario, EntradaAutenticacion entrada) {
        Optional<String> hash = usuarios.hashDeCredencial(dsl, usuario);
        if (hash.isEmpty()) {
            // Sin credencial guardada tambien se paga el Argon2 (mismo motivo que el usuario inexistente).
            hasheador.coincide(entrada.credencial(), senuelo.hash());
            return false;
        }
        return hasheador.coincide(entrada.credencial(), hash.get());
    }
}
