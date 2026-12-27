package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.infraestructura.clientes.TitularParaCobroPorHttp;
import bo.aportaya.aportes.trabajos.PagoAutomaticoDiario;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** El servicio entero con el pago automatico habilitado. Apagado, que es la omision, lo levanta {@link ArranqueTest}. */
@org.springframework.test.context.ActiveProfiles("test")
@SpringBootTest(
        properties = {
            "PAGO_AUTOMATICO_HABILITADO=true",
            "APORTES_SERVICIO_TELEFONO=+59170000000",
            "APORTES_SERVICIO_CLAVE=clave-solo-de-prueba",
            "APORTES_SERVICIO_TOTP_SEMILLA=JBSWY3DPEHPK3PXP"
        })
class ArranquePagoAutomaticoTest {

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        // F1.L1.M05: sin el secreto del webhook, aportes no arranca. Este es solo de la prueba.
        registro.add("APORTES_WEBHOOK_SECRETO", () -> "secreto-webhook-solo-para-el-arranque-de-prueba");
    }

    @Autowired
    private DatosAjenosDelPagoAutomatico ajenos;

    @Autowired
    private PagoAutomaticoDiario diario;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("arranque: habilitado, el pago automático pregunta a grupos de verdad y se puede ofrecer")
    void habilitado() {
        assertThat(ajenos).isInstanceOf(TitularParaCobroPorHttp.class);
        assertThat(ajenos.conectado()).isTrue();
    }

    @Test
    @DisplayName("arranque: el trabajo del día corre con su candado de verdad y deja la constancia")
    void corre() {
        int antes = constancias();

        diario.correr();

        assertThat(constancias()).isEqualTo(antes + 1);
    }

    private int constancias() {
        return jdbc.queryForObject(
                "SELECT count(*)::int FROM aportes.corrida_pago_automatico WHERE terminada", Integer.class);
    }
}
