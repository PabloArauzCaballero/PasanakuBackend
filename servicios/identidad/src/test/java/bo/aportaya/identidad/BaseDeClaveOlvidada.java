package bo.aportaya.identidad;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.aplicacion.CU09ConfirmarClaveOlvidada;
import bo.aportaya.identidad.aplicacion.CU09PedirClaveOlvidada;
import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.aplicacion.EnvioDeClaveOlvidada;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.identidad.aplicacion.RastroDeClaveOlvidada;
import bo.aportaya.identidad.dominio.FactorPorCorreoDeOperador;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.CupoDeCorreosEnBase;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.PersonaQueRecuperaRepositorio;
import bo.aportaya.identidad.infraestructura.ProteccionDeVerificacionCorreo;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * La recuperacion de clave de la persona (CU-09 §4-§5) contra PostgreSQL real y con el ROL REAL del servicio
 * ({@code svc_identidad}, RLS forzada) en cada transaccion del caso de uso. Dobles declarados: el canal de correo (guarda lo
 * que habria mandado), el ejecutor (corre en el momento) y el segundo factor del step-up.
 */
abstract class BaseDeClaveOlvidada extends BaseDeCU09 {

    static final String PEPPER = "pepper-de-prueba-de-al-menos-32-caracteres";
    static final Duration ESPERA = Duration.ofHours(24);
    /** La huella de un telefono donde la persona ya habia ingresado. */
    static final String CONOCIDO = "telefono-conocido";

    static final int ERRORES_POR_DIA = 6;
    static final String CLAVE_VIEJA = "la-de-siempre-2026";
    static final String CLAVE_NUEVA = "otra-bien-distinta-9";

    protected final AtomicReference<Instant> hora = new AtomicReference<>();
    protected final Reloj reloj = hora::get;
    protected CorreoEnMemoria correo;
    protected CU09PedirClaveOlvidada pedir;
    protected CU09ConfirmarClaveOlvidada confirmar;
    protected CU04StepUp stepUp;
    protected bo.aportaya.identidad.dominio.puertos.DesafioDeFactor factor;
    protected bo.aportaya.identidad.aplicacion.CodigoDeRecuperacionAsistida codigoAsistido;
    protected CU04Autenticar ingreso;

    /** Cada transaccion del caso de uso empieza como el servicio; las semillas y las comprobaciones, como el dueno. */
    private static final class ComoServicio extends TransactionTemplate {
        ComoServicio(PlatformTransactionManager gestor) {
            super(gestor);
        }

        @Override
        public <T> T execute(TransactionCallback<T> acto) {
            return super.execute(estado -> {
                siembra.execute("SET LOCAL ROLE svc_identidad");
                return acto.doInTransaction(estado);
            });
        }
    }

    protected TransactionTemplate servicio;

    @BeforeEach
    void armarRecuperacion() {
        hora.set(Instant.now().truncatedTo(ChronoUnit.MICROS));
        sembrarPolitica(siembra);
        correo = new CorreoEnMemoria();
        armar(Runnable::run);
        var accesos = new AccesoRepositorio();
        factor = Mockito.mock(bo.aportaya.identidad.dominio.puertos.DesafioDeFactor.class);
        Mockito.when(factor.emitir(Mockito.any(), Mockito.any())).thenAnswer(i -> UUID.randomUUID());
        stepUp = new CU04StepUp(
                new Datos(dsl),
                accesos,
                factor,
                new EmisorDeAcceso("", ""),
                new Outbox("identidad"),
                Duration.ofMinutes(5),
                "aportaya-nucleo-financiero",
                ESPERA,
                new DesafiosDeStepUpRepositorio(),
                reloj,
                correos());
        ingreso = new CU04Autenticar(
                new Datos(dsl),
                new UsuarioRepositorio(),
                accesos,
                hasheador,
                factor,
                correos(),
                new Outbox("identidad"),
                reloj,
                FactorPorCorreoDeOperador.APAGADO,
                PiezasDeOperador.acceso());
    }

    /** El reparto que usa la prueba; por omision, sin limite a la vista. */
    protected RepartoDeCorreos reparto = PiezasDeOperador.DE_SOBRA;

    protected CupoDeCorreosEnBase cupo(Datos datos) {
        return PiezasDeOperador.cupo(datos, transaccion.getTransactionManager(), reloj, reparto);
    }

    protected void armar(Executor ejecutor) {
        servicio = new ComoServicio(transaccion.getTransactionManager());
        var datos = new Datos(dsl);
        var codigos = new ClaveOlvidadaRepositorio(new SecretoDeInvitacion(PEPPER));
        var usuarios = new UsuarioRepositorio();
        var accesos = new AccesoRepositorio();
        var personas = new PersonaQueRecuperaRepositorio();
        var proteccion = new ProteccionDeVerificacionCorreo(PEPPER);
        var envio = new EnvioDeClaveOlvidada(correo, codigos, cupo(datos), datos, servicio, reloj, ejecutor);
        var expedientes = new bo.aportaya.identidad.infraestructura.RecuperacionAsistidaRepositorio();
        codigoAsistido = new bo.aportaya.identidad.aplicacion.CodigoDeRecuperacionAsistida(
                codigos,
                expedientes,
                new bo.aportaya.identidad.infraestructura.VinculoDeCorreoRepositorio(),
                new bo.aportaya.identidad.infraestructura.CierreDeRecuperacionesRepositorio(),
                new bo.aportaya.identidad.infraestructura.RetencionPorRecuperacionRepositorio(),
                accesos,
                proteccion,
                envio,
                cupo(datos),
                ERRORES_POR_DIA);
        pedir = new CU09PedirClaveOlvidada(
                datos,
                servicio,
                usuarios,
                accesos,
                correos(),
                personas,
                codigos,
                envio,
                cupo(datos),
                reloj,
                ERRORES_POR_DIA,
                0);
        confirmar = new CU09ConfirmarClaveOlvidada(
                datos,
                servicio,
                usuarios,
                accesos,
                new CredencialRepositorio(),
                hasheador,
                personas,
                codigos,
                new RastroDeClaveOlvidada(new Outbox("identidad")),
                codigoAsistido,
                Ids.seguros(),
                reloj,
                new bo.aportaya.identidad.dominio.TurnosDeCalculo(17, 1, 1_000, Duration.ofMinutes(1)),
                8,
                5,
                ESPERA,
                ERRORES_POR_DIA,
                0);
    }

    private static CorreoDeAccesoRepositorio correos() {
        return new CorreoDeAccesoRepositorio(new ProteccionDeVerificacionCorreo(PEPPER), PiezasDeOperador.tokens());
    }

    /** Los mismos valores que {@code 13-politicas-de-token}. */
    static void sembrarPolitica(DSLContext dsl) {
        siembra.execute(
                """
                INSERT INTO identidad.politica_token
                    (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora,
                     cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos, exige_dispositivo_conocido,
                     invalida_anteriores, vigente_desde)
                VALUES ('RECUPERACION_CONTRASENA', 900, 8, 3, 2, 120, 5, 'SMS,CORREO', FALSE, TRUE,
                        '2026-01-01T00:00:00-04:00'::timestamptz)
                ON CONFLICT (proposito, vigente_desde) DO NOTHING
                """);
    }

    /** Una persona con clave y con el correo confirmado en el alta. Datos sinteticos. */
    protected record Persona(UUID id, String telefono, String correo) {}

    protected Persona persona() {
        String telefono = TelefonosDePrueba.unico();
        UUID id = fixtura.usuario(telefono);
        fixtura.credencial(id, hasheador.hashear(CLAVE_VIEJA.toCharArray()));
        String direccion = "p" + telefono.substring(4) + "@ejemplo.test";
        fixtura.correoConfirmadoEnAlta(
                id, direccion, new ProteccionDeVerificacionCorreo(PEPPER).huellaDestino(direccion));
        yaIngresoDesde(id, CONOCIDO);
        return new Persona(id, telefono, direccion);
    }

    /** Un dispositivo con una sesion ya terminada: lo que queda de un ingreso correcto anterior. */
    protected void yaIngresoDesde(UUID persona, String huella) {
        UUID dispositivo = fixtura.dispositivoConfiable(persona, huella);
        siembra.execute(
                """
                INSERT INTO identidad.sesion (id, usuario_id, dispositivo_id, iniciada_en, ultima_actividad_en, expira_en,
                                              ip_origen, revocada_en, motivo_revocacion)
                VALUES (gen_random_uuid(), ?, ?, now() - interval '3 days', now() - interval '3 days',
                        now() - interval '2 days', '127.0.0.1', now() - interval '2 days', 'prueba')
                """,
                persona,
                dispositivo);
    }

    protected UUID pedirCodigo(String identificador, String huella) {
        UUID pedido = UUID.randomUUID();
        pedir.solicitar(new CU09PedirClaveOlvidada.Pedido(pedido, identificador, huella), origen());
        return pedido;
    }

    protected CU09ConfirmarClaveOlvidada.Resultado confirmar(UUID pedido, String codigo, String clave) {
        return confirmar.confirmar(new CU09ConfirmarClaveOlvidada.Entrada(pedido, codigo, clave), origen());
    }

    protected static InvitacionesDeCuenta.Origen origen() {
        return new InvitacionesDeCuenta.Origen(
                "127.0.0.1", "prueba", new Traza(UUID.randomUUID().toString()));
    }

    protected ResultadoDeAutenticacion ingresar(String identificador, String clave, String huella) {
        return servicio.execute(t -> ingreso.ejecutar(
                new EntradaAutenticacion(
                        identificador,
                        clave.toCharArray(),
                        huella,
                        "ANDROID",
                        "127.0.0.1",
                        "prueba",
                        UUID.randomUUID().toString(),
                        Optional.empty(),
                        false,
                        Duration.ofHours(8)),
                new PoliticaDeIntentos(5, Duration.ofMinutes(30))));
    }

    protected ContextoSesion como(UUID persona) {
        return ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    protected void avanzar(Duration cuanto) {
        hora.updateAndGet(h -> h.plus(cuanto));
    }

    protected OffsetDateTime ahora() {
        return hora.get().atOffset(java.time.ZoneOffset.UTC);
    }

    /** Un codigo que seguro no es el bueno. */
    protected static String otroQue(String codigo) {
        return "%08d".formatted((Integer.parseInt(codigo) + 1) % 100_000_000);
    }

    protected String estadoDelPedido(UUID pedido) {
        return siembra.fetchOptional("SELECT estado FROM identidad.token_verificacion WHERE id = ?", pedido)
                .map(f -> f.get(0, String.class))
                .orElse(null);
    }

    protected int cuantos(String sql, Object... valores) {
        return ((Number) siembra.fetchValue(sql, valores)).intValue();
    }
}
