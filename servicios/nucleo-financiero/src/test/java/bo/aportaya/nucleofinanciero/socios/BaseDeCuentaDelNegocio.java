package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ConfirmacionDeCuentaDelNegocio;
import bo.aportaya.nucleofinanciero.socios.dominio.CuentaDelNegocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.infraestructura.CuentaDelNegocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.HuellaDeCuenta;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;

/**
 * Soporte compartido de las pruebas de la cuenta del negocio del socio (CU-149): publicidad es DOBLE en sus dos
 * contratos (consultarRepresentacion y la razon social + NIT), y el step-up de identidad tambien (regla 65).
 */
abstract class BaseDeCuentaDelNegocio extends BaseDeSocios {

    static final String RAZON = "Comercial Sintetica S.R.L.";
    static final String NIT = "1020304050";

    RepresentacionDoble representacion;
    DatosDelSocioDoble datosDelSocio;
    /** Doble del step-up de identidad (regla 65): valida si tiene el prefijo y no se uso antes (un solo uso). */
    final Set<String> evidenciasUsadas = ConcurrentHashMap.newKeySet();

    final SegundoFactor stepUpDoble = (usuario, evidencia) ->
            evidencia.startsWith("step-up-sintetico-valido-") && evidenciasUsadas.add(evidencia);
    CU149CuentaDelNegocioDeSocio cuentaCU;
    UUID socio;
    ContextoSesion operador;
    ContextoSesion otroOperador;
    ContextoSesion admin;

    @BeforeEach
    void preparar() {
        representacion = new RepresentacionDoble();
        datosDelSocio = new DatosDelSocioDoble();
        cuentaCU = caso("pimienta-sintetica-de-prueba");
        socio = UUID.randomUUID();
        operador = contextoDe(usuario());
        otroOperador = contextoDe(usuario());
        admin = contextoDe(usuario());
    }

    CU149CuentaDelNegocioDeSocio caso(String pimienta) {
        return new CU149CuentaDelNegocioDeSocio(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new AccesoDeSocio(representacion),
                datosDelSocio,
                new ConfirmacionDeCuentaDelNegocio(
                        stepUpDoble, new EvidenciaMfaConsumidaRepositorio(), Reloj.delSistema()),
                new CuentaDelNegocioRepositorio(),
                new HuellaDeCuenta(pimienta),
                new RegistroDeIdempotencia(),
                Reloj.delSistema(),
                new bo.aportaya.plataforma.mensajeria.Outbox("nucleo_financiero"),
                Duration.ofHours(72));
    }

    CuentaDelNegocio registrar(String numero, String clave, QuienOpera quien, ContextoSesion ctx) {
        return registrar(cuentaCU, numero, RAZON, NIT, clave, quien, ctx);
    }

    /** Una evidencia de step-up nueva y valida (sintetica). */
    static String stepUp() {
        return "step-up-sintetico-valido-" + UUID.randomUUID();
    }

    /** Lo que registra el ADMIN desde el portal, con su evidencia de step-up (o sin ella, si es nula). */
    CuentaDelNegocio registrarDesdeElPortal(String numero, String clave, String evidencia) {
        return cuentaCU.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numero, RAZON, NIT, evidencia),
                clave,
                QuienOpera.PORTAL,
                "token-sintetico",
                admin);
    }

    CuentaDelNegocio registrar(
            CU149CuentaDelNegocioDeSocio cu,
            String numero,
            String titular,
            String nit,
            String clave,
            QuienOpera quien,
            ContextoSesion ctx) {
        return cu.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numero, titular, nit),
                clave,
                quien,
                "token-sintetico",
                ctx);
    }

    CuentaDelNegocio verificar(boolean decision, String clave, ContextoSesion ctx) {
        return cuentaCU.verificar(socio, decision, clave, ctx);
    }

    int filasDelSocio() {
        return contar("SELECT count(*) FROM nucleo_financiero.instrumento_fondeo WHERE socio_comercial_id = ?", socio);
    }
}
