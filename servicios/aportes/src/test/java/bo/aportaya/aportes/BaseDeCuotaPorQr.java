package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.dominio.SimuladorDePagoDePasarela;
import bo.aportaya.aportes.dominio.SimuladorDePagoDePasarela.WebhookFirmado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * La cuota por QR externo, por HTTP, con el rol real de la base ({@code svc_aportes}) y el interruptor ENCENDIDO solo aca.
 * La pasarela es el doble del repo (regla 65) y {@code grupos} un doble: nada de esto prueba un proveedor real.
 */
@SpringBootTest(
        properties = {
            "spring.datasource.hikari.connection-init-sql=SET ROLE svc_aportes",
            "spring.datasource.hikari.minimum-idle=1",
            "aportaya.aportes.cuota-por-qr.habilitado=true",
            "aportaya.aportes.cuota-por-qr.vigencia=PT30M",
            "aportaya.aportes.pasarela.proveedor-codigo=QR_TEST"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class BaseDeCuotaPorQr extends BaseDeAportes {

    protected static final ObjectMapper JSON = new ObjectMapper();

    @DynamicPropertySource
    static void entorno(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("APORTES_WEBHOOK_SECRETO", () -> "secreto-webhook-solo-para-el-arranque-de-prueba");
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    private SimuladorDePagoDePasarela simulador;

    @MockitoBean
    protected HechosDeGrupos grupos;

    protected UUID persona;
    protected UUID obligacion;

    @BeforeEach
    void cuotaDeCien() {
        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(true, true)));
        fixtura.proveedor("QR_TEST", false, 1);
        persona = fixtura.usuario();
        obligacion = fixtura.obligacion(persona, "100.00", 10).id();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected record Http(int estado, JsonNode json) {
        String texto(String campo) {
            return json.path(campo).asText();
        }
    }

    protected Http llamar(MockHttpServletRequestBuilder pedido) {
        try {
            var r = mvc.perform(pedido).andReturn().getResponse();
            String cuerpo = r.getContentAsString(StandardCharsets.UTF_8);
            return new Http(r.getStatus(), JSON.readTree(cuerpo.isBlank() ? "{}" : cuerpo));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected static MockHttpServletRequestBuilder ordenDe(UUID cuota, UUID clave) {
        return post("/aportes/obligaciones/{id}/orden-de-cobro", cuota)
                .header("Idempotency-Key", clave.toString())
                .contentType("application/json");
    }

    protected RequestPostProcessor dueno() {
        return Sesiones.de(persona, "PARTICIPANTE", "BILLETERA_OPERAR", "BILLETERA_VER");
    }

    /** Lo que `consultarMiObligacion` le dice a la app sobre pagar esta cuota por QR. */
    protected boolean seOfrece(RequestPostProcessor sesion) {
        Http r = llamar(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                        "/aportes/obligaciones/{id}", obligacion)
                .with(sesion));
        exigir(r, 200);
        return r.json().path("cuotaPorQrDisponible").asBoolean();
    }

    protected Http pedir(UUID clave) {
        return llamar(ordenDe(obligacion, clave).with(dueno()));
    }

    /** El aviso firmado del doble, entregado por la ruta PUBLICA del webhook, como lo haria la pasarela. */
    protected Http avisar(String referencia, String idEvento, String monto) {
        WebhookFirmado aviso = simulador.emitirWebhookDePago(referencia, idEvento, Dinero.de(monto, Moneda.BOB));
        return llamar(post("/pagos/webhooks/{codigo}", "QR_TEST")
                .header("X-Firma", aviso.firma())
                .header("X-Timestamp", aviso.timestamp())
                .contentType("text/plain")
                .content(aviso.cuerpoCrudo()));
    }

    protected int ordenes() {
        return contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", obligacion);
    }

    protected int pagos() {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion);
    }

    protected String estadoDeLaCuota() {
        return dslFixtura
                .fetchOne("SELECT estado FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                .get(0, String.class);
    }

    protected void exigir(Http respuesta, int estado) {
        assertThat(respuesta.estado()).as(respuesta.json().toString()).isEqualTo(estado);
    }
}
