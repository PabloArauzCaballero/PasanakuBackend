package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeEvidenciaMfa;
import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import bo.aportaya.nucleofinanciero.infraestructura.EmisorDeEvidenciaDePrueba;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.infraestructura.SegundoFactorStepUp;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ConfirmacionDeCuentaDelNegocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.infraestructura.CuentaDelNegocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.HuellaDeCuenta;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** CU-149 · cambiar la cuenta del negocio se confirma con un codigo de ESE cambio. Firma, gasto y base reales. */
class CU149CambioDeCuentaConfirmadoTest extends BaseDeRetiroDeSocio {

    private static final String BANCO = "Banco Sintetico";
    private static final String PACTO = "contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json";

    private EmisorDeEvidenciaDePrueba identidad;
    private CU149CuentaDelNegocioDeSocio cu;
    private String numero;
    private String clave;

    @BeforeEach
    void firmaReal() {
        identidad = new EmisorDeEvidenciaDePrueba();
        var consumidas = new EvidenciaMfaConsumidaRepositorio();
        var firmado = new SegundoFactorStepUp(
                NimbusJwtDecoder.withJwkSetUri(identidad.jwksUri().toString()).build(),
                new ConsumoDeEvidenciaMfa(new Datos(dsl), consumidas, Reloj.delSistema()));
        cu = new CU149CuentaDelNegocioDeSocio(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new AccesoDeSocio(representacion),
                datosDelSocio,
                new ConfirmacionDeCuentaDelNegocio(firmado, consumidas, Reloj.delSistema()),
                new CuentaDelNegocioRepositorio(),
                new HuellaDeCuenta("pimienta-sintetica-de-prueba"),
                new RegistroDeIdempotencia(),
                Reloj.delSistema(),
                new Outbox("nucleo_financiero"),
                Duration.ofHours(72));
        numero = numeroSintetico();
        clave = UUID.randomUUID().toString();
    }

    @AfterEach
    void cerrar() {
        identidad.close();
    }

    private String codigoPara(Proposito proposito, UUID negocio, String conNumero, String conClave) {
        var cambio = new LigaduraDeRetiro(
                proposito,
                negocio,
                DestinoDeConfirmacion.deCuentaDelNegocio(BANCO, conNumero),
                Dinero.de("0.00", Moneda.BOB),
                conClave);
        return identidad.ligada(proposito.name(), admin.usuarioId(), UUID.randomUUID(), cambio.huella());
    }

    private UUID registrar(String conNumero, String conClave, String evidencia) {
        return cu.registrar(
                        socio,
                        new EntradaCuenta(BANCO, conNumero, "Comercial Sintetica S.R.L.", "1020304050", evidencia),
                        conClave,
                        QuienOpera.PORTAL,
                        "token-sintetico",
                        admin)
                .id();
    }

    private void rechazada(String evidencia, String ap) {
        assertThatThrownBy(() -> registrar(numero, clave, evidencia))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).isEqualTo(ap));
    }

    private int cuentas() {
        return contar("SELECT count(*) FROM nucleo_financiero.instrumento_fondeo WHERE socio_comercial_id = ?", socio);
    }

    @Test
    @DisplayName("rechaza un código de otra cuenta, otro negocio, otra clave u otro acto, y la cuenta no cambia")
    void otroCambio() {
        rechazada(codigoPara(Proposito.CAMBIO_CUENTA, socio, numeroSintetico(), clave), "AP-CU11-07");
        rechazada(codigoPara(Proposito.CAMBIO_CUENTA, UUID.randomUUID(), numero, clave), "AP-CU11-07");
        rechazada(codigoPara(Proposito.CAMBIO_CUENTA, socio, numero, clave + "-2"), "AP-CU11-07");
        rechazada(codigoPara(Proposito.RETIRO, socio, numero, clave), "AP-CU11-07");
        rechazada(identidad.correcto(admin.usuarioId()), "AP-CU11-07");
        rechazada(" ", "AP-CU11-02");

        assertThat(cuentas()).isZero();
    }

    @Test
    @DisplayName("reintento: el código de este cambio sirve una vez; repetir la clave devuelve la misma cuenta")
    void unaVez() {
        String codigo = codigoPara(Proposito.CAMBIO_CUENTA, socio, numero, clave);

        UUID cuenta = registrar(numero, clave, codigo);
        assertThat(registrar(numero, clave, codigo)).isEqualTo(cuenta);
        assertThat(cuentas()).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ? AND proposito = 'CAMBIO_CUENTA'",
                        admin.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: dos envíos a la vez con la misma clave devuelven la misma cuenta, y se registra una")
    void dosALaVez() throws Exception {
        String codigo = codigoPara(Proposito.CAMBIO_CUENTA, socio, numero, clave);
        var salida = new CyclicBarrier(2);
        Callable<UUID> envio = () -> {
            salida.await(10, TimeUnit.SECONDS);
            return registrar(numero, clave, codigo);
        };

        try (var hilos = Executors.newFixedThreadPool(2)) {
            var ambos = hilos.invokeAll(List.of(envio, envio));
            assertThat(ambos.get(0).get()).isEqualTo(ambos.get(1).get());
        }
        assertThat(cuentas()).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: el identificador de la cuenta es el del pacto, el que calcula quien pide el código")
    void elDelPacto() throws Exception {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        var v = new ObjectMapper()
                .readTree(Files.readString(raiz.resolve(PACTO)))
                .path("vectorDeCambioDeCuenta");
        assertThat(DestinoDeConfirmacion.deCuentaDelNegocio(
                                " " + v.path("entidadFinanciera").asText() + " ",
                                v.path("numeroCuenta").asText())
                        .toString())
                .isEqualTo(v.path("instrumentoDestinoId").asText());
    }
}
