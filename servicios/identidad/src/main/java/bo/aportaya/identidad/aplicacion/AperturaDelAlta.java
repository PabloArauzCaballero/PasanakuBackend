package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario.EntradaRegistro;
import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario.SalidaRegistro;
import bo.aportaya.identidad.dominio.AperturaDeCuenta;
import bo.aportaya.identidad.dominio.CanalDeVerificacion;
import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.dominio.PoliticaDeClave;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.RegistroRepositorio;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Las transacciones de identidad dentro del alta CU-01 (la orquesta {@link CU01RegistrarUsuario}).
 *
 * <p><b>H4.S3.M4 (AMB-F11).</b> El documento ya no se escribe aca: es de {@code kyc}. Lo que queda es la cuenta, su
 * credencial, sus consentimientos y el evento {@code identidad.usuario_registrado}, en UNA transaccion como siempre. Es
 * un bean aparte porque {@code @Transactional} solo se aplica entre beans, y las preguntas a kyc tienen que quedar
 * FUERA de estas transacciones (una llamada de red adentro deja la transaccion abierta esperando a otro servicio).
 */
@Service
public class AperturaDelAlta {

    /**
     * Las finalidades se consienten POR SEPARADO: aceptar los terminos no arrastra el
     * tratamiento de datos, y ninguno de los dos arrastra {@code MARKETING} — que a
     * proposito no esta en esta lista. Un consentimiento agrupado no es
     * consentimiento: es una casilla que nadie leyo.
     */
    private static final List<String> FINALIDADES = List.of("TERMINOS", "PRIVACIDAD", "TRATAMIENTO_DATOS");

    private final Datos datos;
    private final RegistroRepositorio registros;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Ids ids;
    private final HasheadorDeCredencial hasheador;
    private final VerificacionCorreoRepositorio verificacionesCorreo;
    private final PoliticaDeClave politica;
    private final int maximoDePersonasDelPiloto;
    private final AvisoDeAltaAjena avisos;

    public AperturaDelAlta(
            Datos datos,
            RegistroRepositorio registros,
            Outbox outbox,
            Reloj reloj,
            Ids ids,
            HasheadorDeCredencial hasheador,
            VerificacionCorreoRepositorio verificacionesCorreo,
            // De configuracion y no de una constante: el largo minimo es politica, y la
            // politica se cambia sin recompilar (invariante 10).
            @Value("${identidad.clave.largo-minimo:8}") int largoMinimoDeClave,
            @Value("${identidad.clave.no-se-repiten:5}") int clavesQueNoSeRepiten,
            // D31: tope del piloto, de configuracion (aportaya.piloto.max-personas). 0 = pausa de altas.
            @Value("${aportaya.piloto.max-personas}") int maximoDePersonasDelPiloto,
            // F1.L4.M13: cuantos avisos de «alguien intento abrir una cuenta con tus datos» recibe una persona por dia.
            @Value("${aportaya.identidad.aviso-alta-ajena.tope-por-dia:3}") int topeDeAvisosPorDia) {
        if (maximoDePersonasDelPiloto < 0) {
            throw new IllegalStateException("aportaya.piloto.max-personas no puede ser negativo");
        }
        this.maximoDePersonasDelPiloto = maximoDePersonasDelPiloto;
        this.datos = datos;
        this.registros = registros;
        this.outbox = outbox;
        this.reloj = reloj;
        this.ids = ids;
        this.hasheador = hasheador;
        this.verificacionesCorreo = verificacionesCorreo;
        this.politica = new PoliticaDeClave(largoMinimoDeClave, clavesQueNoSeRepiten);
        this.avisos = new AvisoDeAltaAjena(outbox, reloj, topeDeAvisosPorDia);
    }

    /**
     * Lo que se pregunta ANTES de ir a kyc. Devuelve la cuenta incompleta que se retoma, si la hay, para que su propio
     * documento no cuente como repetido, y quien tiene ya ese telefono. F1.L4.M13: NO rechaza: que el telefono ya tenga
     * cuenta no se le dice a quien escribe (la respuesta es la misma), se le avisa al dueno.
     */
    @Transactional(readOnly = true)
    public Previo antesDelDocumento(EntradaRegistro entrada, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            UUID incompletoExistente =
                    entrada.correo() != null ? registros.usuarioIncompletoPorCorreo(dsl, entrada.correo()) : null;
            return new Previo(
                    incompletoExistente,
                    registros.usuarioPorTelefono(dsl, entrada.telefonoE164(), incompletoExistente));
        });
    }

    /** Lo de antes del documento: la cuenta incompleta que se retoma y el dueno del telefono, si ya hay uno. */
    public record Previo(UUID incompletoExistente, java.util.Optional<UUID> duenioDelTelefono) {}

    /** Lo que ya sabe el alta de otros duenos (telefono, documento) al llegar a la transaccion. */
    public record Choques(java.util.Set<UUID> duenios, boolean documentoRepetido) {
        public static Choques ninguno() {
            return new Choques(java.util.Set.of(), false);
        }
    }

    /** La apertura: lo que se le responde a la persona y si fue un alta de verdad o el SENUELO (F1.L4.M13). */
    public record Apertura(SalidaRegistro salida, boolean senuelo) {}

    @ConTurno
    @Transactional
    public Apertura abrir(EntradaRegistro entrada, ContextoSesion ctx, Choques previos) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        boolean conDocumento = entrada.documento() != null;
        return datos.conContexto(ctx, dsl -> {
            // Un solo codigo para «la cuenta ya existe» (AP-CU01-03, CUENTA_YA_EXISTE) y el
            // campo en el detalle: la app le dice a la persona CUAL dato ya tiene cuenta,
            // que es lo unico que le permite corregirlo o ir a recuperar el acceso.
            UUID incompletoExistente =
                    entrada.correo() != null ? registros.usuarioIncompletoPorCorreo(dsl, entrada.correo()) : null;
            // F1.L4.M13: telefono, correo y documento ya registrados NO se rechazan aca: se junta a sus duenos para
            // avisarles y la persona recibe la respuesta de un alta libre (mas abajo, tras las MISMAS validaciones).
            java.util.Set<UUID> duenios = new java.util.LinkedHashSet<>(previos.duenios());
            registros
                    .usuarioPorTelefono(dsl, entrada.telefonoE164(), incompletoExistente)
                    .ifPresent(duenios::add);
            boolean correoRepetido = entrada.correo() != null
                    && incompletoExistente == null
                    && registros.correoYaRegistrado(dsl, entrada.correo());
            if (correoRepetido) {
                registros.usuarioPorCorreo(dsl, entrada.correo()).ifPresent(duenios::add);
            }
            boolean hayChoque = previos.documentoRepetido() || correoRepetido || !duenios.isEmpty();
            if (entrada.aceptaContratos().isEmpty()) {
                throw new ErrorDeNegocio(CodigoError.de(1, 4), "Hace falta aceptar el contrato para abrir la cuenta.");
            }
            // La clave se evalua ANTES de crear a la persona: rechazarla despues dejaria
            // un usuario sin credencial, que es exactamente el estado que este caso de
            // uso existe para no producir.
            var rechazo = politica.evaluar(
                    entrada.contrasena(),
                    List.of(),
                    hasheador::coincide,
                    entrada.telefonoE164(),
                    conDocumento ? entrada.documento().hashNumero() : null);
            if (rechazo.isPresent()) {
                throw new ErrorDeNegocio(CodigoError.de(1, 6), mensajeDe(rechazo.get()));
            }
            if (!entrada.licenciaHabilitaBilletera()) {
                // Denegar por omision: sin licencia vigente que habilite el servicio,
                // no se abre nada. R-LIC-01 lo hace cumplir del otro lado tambien.
                throw new ErrorDeNegocio(CodigoError.de(1, 5), "El servicio no esta habilitado en este momento.");
            }
            if (incompletoExistente == null) {
                // Retomar una cuenta incompleta no ocupa una plaza nueva: ya la tenia.
                LimiteDelPilotoDePersonas.exigirPlaza(dsl, maximoDePersonasDelPiloto);
            }

            // Elegir el correo sin dar un correo dejaria a la persona esperando algo
            // que nunca se envio.
            entrada.canalVerificacion().exigirDestino(entrada.correo());

            if (hayChoque) {
                if (entrada.canalVerificacion() == CanalDeVerificacion.CORREO) {
                    if (entrada.verificacionCorreoId() == null) {
                        throw new ErrorDeNegocio(CodigoError.de(1, 11), "Confirma tu correo antes de crear la cuenta.");
                    }
                    // La MISMA comprobacion que la de un alta de verdad, sin vincular a nadie: con usuario nulo el
                    // UPDATE es un no-op que solo cuenta la fila si el codigo fue confirmado para ESE correo.
                    verificacionesCorreo.vincularAlAlta(
                            dsl, entrada.verificacionCorreoId(), entrada.correo(), null, ahora);
                }
                return new Apertura(senuelo(dsl, entrada, ctx, duenios, conDocumento), true);
            }

            AperturaDeCuenta apertura =
                    conDocumento ? AperturaDeCuenta.PENDIENTE_VERIFICACION : AperturaDeCuenta.INCOMPLETO_KYC;
            UUID usuario;
            if (incompletoExistente != null) {
                usuario = incompletoExistente;
                registros.actualizarUsuarioIncompleto(
                        dsl,
                        usuario,
                        entrada.nombres(),
                        entrada.apellidos(),
                        entrada.telefonoE164(),
                        entrada.fechaNacimiento(),
                        apertura.name(),
                        ahora);
            } else {
                usuario = registros.crearUsuario(
                        dsl,
                        codigoPublico(),
                        entrada.nombres(),
                        entrada.apellidos(),
                        entrada.telefonoE164(),
                        entrada.correo(),
                        entrada.fechaNacimiento(),
                        apertura.name(),
                        ahora);
            }

            if (entrada.canalVerificacion() == CanalDeVerificacion.CORREO) {
                if (entrada.verificacionCorreoId() == null) {
                    throw new ErrorDeNegocio(CodigoError.de(1, 11), "Confirma tu correo antes de crear la cuenta.");
                }
                verificacionesCorreo.vincularAlAlta(
                        dsl, entrada.verificacionCorreoId(), entrada.correo(), usuario, ahora);
            }

            // En la MISMA transaccion que el usuario. Si quedara afuera habria un
            // instante —o un fallo— con la persona creada y sin con que entrar, y
            // recuperarse de eso exige intervencion manual sobre la cuenta de alguien.
            var kdf = hasheador.parametros();
            if (incompletoExistente != null) {
                registros.actualizarCredencial(
                        dsl, usuario, hasheador.hashear(entrada.contrasena()), kdf.algoritmo(), kdf.comoJson(), ahora);
            } else {
                registros.guardarCredencial(
                        dsl, usuario, hasheador.hashear(entrada.contrasena()), kdf.algoritmo(), kdf.comoJson(), ahora);
            }
            // La clave en claro no sobrevive a la transaccion: el arreglo se borra en
            // cuanto dejo de hacer falta. Un `char[]` existe justamente para esto.
            Arrays.fill(entrada.contrasena(), '\0');

            registros.registrarConsentimientos(dsl, usuario, FINALIDADES, entrada.ip(), entrada.agente(), ahora);

            // Lo que sigue —diligencia, calificacion, expediente y billetera— lo hacen
            // `cumplimiento` y `nucleo-financiero` al consumir este evento. Cada uno en
            // su esquema y con su transaccion. Va con la cuenta, en su transaccion: nunca se pierde.
            // Sin documento todavia no se solicita ningun nivel: se pide al verificarse.
            String nivelSolicitado = conDocumento ? "BASICO" : "NINGUNO";
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "identidad.usuario_registrado",
                            "usuario",
                            usuario,
                            Map.of("usuarioId", usuario.toString(), "nivelSolicitado", nivelSolicitado),
                            UUID.fromString(ctx.traza().id())));

            return new Apertura(new SalidaRegistro(usuario, apertura), false);
        });
    }

    /**
     * F1.L4.M13 · el alta que no se hace. Misma validacion (arriba), mismo trabajo caro (el hash de la clave, que es lo
     * que mas tarda) y la misma respuesta que un alta libre: un identificador que no existe y el estado que habria
     * tenido. No se escribe NADA de la persona; a cada dueno se le avisa por su canal verificado, con tope. Nada de esto
     * se loguea (ni el dato ni de quien es).
     */
    private SalidaRegistro senuelo(
            org.jooq.DSLContext dsl,
            EntradaRegistro entrada,
            ContextoSesion ctx,
            java.util.Set<UUID> duenios,
            boolean conDocumento) {
        hasheador.hashear(entrada.contrasena());
        Arrays.fill(entrada.contrasena(), '\0');
        UUID correlacion = UUID.fromString(ctx.traza().id());
        duenios.forEach(duenio -> avisos.avisar(dsl, duenio, correlacion));
        return new SalidaRegistro(
                ids.nuevo(), conDocumento ? AperturaDeCuenta.PENDIENTE_VERIFICACION : AperturaDeCuenta.INCOMPLETO_KYC);
    }

    /**
     * La compensacion (98.3): la cuenta quedo PENDIENTE_VERIFICACION y kyc no pudo registrar su documento. Vuelve a
     * INCOMPLETO_KYC, el estado de la cuenta abierta sin documento; la persona lo envia despues (CU-02 diferido).
     */
    @Transactional
    public boolean volverAIncompleto(UUID usuarioId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> registros.volverAIncompletoSiPendiente(dsl, usuarioId));
    }

    private String mensajeDe(PoliticaDeClave.MotivoDeRechazo motivo) {
        return switch (motivo) {
            case DEMASIADO_CORTA -> "Esa contrasena es demasiado corta.";
            case DERIVADA_DE_DATOS_PERSONALES -> "No uses tu telefono ni tu documento dentro de la contrasena.";
            // Inalcanzable en el alta —no hay historial—, pero el switch es exhaustivo
            // a proposito: si maniana la politica crece, el compilador avisa aca.
            case REUTILIZADA -> "Elegi una contrasena distinta.";
        };
    }

    private String codigoPublico() {
        return "AY-" + ids.nuevo().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
    }
}
