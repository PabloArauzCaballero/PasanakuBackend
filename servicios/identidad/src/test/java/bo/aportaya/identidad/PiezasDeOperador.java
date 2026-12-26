package bo.aportaya.identidad;

import bo.aportaya.identidad.aplicacion.BitacoraDeCuenta;
import bo.aportaya.identidad.aplicacion.CU194AccesoDeOperador;
import bo.aportaya.identidad.aplicacion.CodigosDeRespaldo;
import bo.aportaya.identidad.aplicacion.EmisorDeInvitaciones;
import bo.aportaya.identidad.aplicacion.RegistroDeEnvios;
import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.dominio.RepartoDeCorreos.Tope;
import bo.aportaya.identidad.dominio.puertos.CorreoDeCuenta;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.CodigosDeRespaldoRepositorio;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CupoDeCorreosEnBase;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.identidad.infraestructura.ProteccionDeVerificacionCorreo;
import bo.aportaya.identidad.infraestructura.RecuperacionesRepositorio;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Map;
import java.util.UUID;
import org.springframework.transaction.PlatformTransactionManager;

/** Las piezas REALES del acceso del operador, armadas a mano para las pruebas que no levantan Spring. */
public final class PiezasDeOperador {

    static final String PEPPER = "pepper-de-prueba-de-al-menos-32-caracteres";
    private static final ProteccionDeVerificacionCorreo PROTECCION =
            new ProteccionDeVerificacionCorreo("pimienta-de-prueba");

    private PiezasDeOperador() {}

    /** Lugar de sobra, para una suite que comparte la base. */
    public static final RepartoDeCorreos DE_SOBRA =
            reparto(100_000, 100_000, 100_000, 100_000, 100_000, 1_000, 100_000);

    /** Un reparto a medida: {@code porPersona} vale para todas las partes. */
    public static RepartoDeCorreos reparto(
            int alta, int recuperacion, int ingreso, int dinero, int interno, int porPersona, int porRed) {
        return reparto(alta, recuperacion, ingreso, dinero, interno, porPersona, porRed, new Tope(1, 1), 1);
    }

    public static RepartoDeCorreos reparto(
            int alta,
            int recuperacion,
            int ingreso,
            int dinero,
            int interno,
            int porPersona,
            int porRed,
            Tope socio,
            int porNegocio) {
        return new RepartoDeCorreos(
                Map.of(
                        Parte.ALTA, new Tope(alta, alta),
                        Parte.RECUPERACION, new Tope(recuperacion, porPersona),
                        Parte.INGRESO, new Tope(ingreso, porPersona),
                        Parte.DINERO, new Tope(dinero, porPersona),
                        Parte.SOCIO, socio,
                        Parte.INTERNO, new Tope(interno, porPersona)),
                porRed,
                porNegocio,
                80);
    }

    /** El contador real; quien lo use con el rol del servicio le pasa un {@link GestorComoServicio}. */
    public static CupoDeCorreosEnBase cupo(
            Datos datos, PlatformTransactionManager gestor, Reloj reloj, RepartoDeCorreos reparto) {
        return new CupoDeCorreosEnBase(
                datos,
                new TransaccionAparte(gestor),
                PROTECCION,
                reparto,
                new UsuarioRepositorio(),
                UUID::randomUUID,
                reloj);
    }

    public static TokensDeCuentaRepositorio tokens() {
        return new TokensDeCuentaRepositorio(new SecretoDeInvitacion(PEPPER));
    }

    public static CorreoDeAccesoRepositorio correos() {
        return new CorreoDeAccesoRepositorio(PROTECCION, tokens());
    }

    public static CodigosDeRespaldo respaldos() {
        return new CodigosDeRespaldo(
                new CodigosDeRespaldoRepositorio(new SecretoDeInvitacion(PEPPER)),
                new UsuarioRepositorio(),
                new AccesosRepositorio(),
                bitacora());
    }

    public static CU194AccesoDeOperador acceso() {
        return new CU194AccesoDeOperador(
                new FactorTotpRepositorio(),
                correos(),
                tokens(),
                new RecuperacionesRepositorio(),
                respaldos(),
                bitacora(),
                java.time.Duration.ofHours(72));
    }

    public static RegistroDeEnvios envios(Datos datos, PlatformTransactionManager gestor) {
        return new RegistroDeEnvios(datos, tokens(), Reloj.delSistema(), gestor);
    }

    /** El emisor de invitaciones como en un entorno desplegado: URL https obligatoria. */
    public static EmisorDeInvitaciones emisor(
            TokensDeCuentaRepositorio tokens, CorreoDeCuenta correo, Datos datos, PlatformTransactionManager gestor) {
        return new EmisorDeInvitaciones(
                tokens,
                correo,
                bitacora(),
                new CupoLibre(),
                Reloj.delSistema(),
                envios(datos, gestor),
                false,
                "https://backoffice.ejemplo.test");
    }

    static BitacoraDeCuenta bitacora() {
        return new BitacoraDeCuenta(Avisos.deIdentidad());
    }

    static void politicaDelCodigoDeCorreo(org.jooq.DSLContext dsl) {
        dsl.execute(
                """
                INSERT INTO identidad.politica_token
                    (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion,
                     max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia,
                     canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde)
                VALUES ('VERIFICACION_CORREO', 600, 6, 5, 2, 60, 5, 'CORREO', false, true,
                        '2026-10-07T00:00:00-04:00'::timestamptz)
                ON CONFLICT (proposito, vigente_desde) DO NOTHING
                """);
    }
}
