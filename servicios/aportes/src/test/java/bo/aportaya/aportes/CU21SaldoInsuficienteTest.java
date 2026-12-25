package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-21 · pagar una cuota con un saldo que no alcanza. El servicio entero, por HTTP, con el rol real de la base ({@code
 * svc_aportes}). {@code nucleo-financiero} es un servidor HTTP local que responde con la forma de su contrato y {@code grupos}
 * un doble: los dos, declarados (regla 65).
 */
@SpringBootTest(
        properties = {
            "spring.datasource.hikari.connection-init-sql=SET ROLE svc_aportes",
            "spring.datasource.hikari.minimum-idle=1",
            "aportaya.resiliencia.circuito.ventana=100000"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CU21SaldoInsuficienteTest extends BaseDeAportes {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID BILLETERA = UUID.randomUUID();
    private static final Map<String, String> respuestas = new ConcurrentHashMap<>();
    private static final List<String> pedidos = new CopyOnWriteArrayList<>();
    private static final HttpServer nucleo = levantar();

    private static HttpServer levantar() {
        try {
            var servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            servidor.createContext("/", x -> {
                pedidos.add(x.getRequestURI().toString());
                String cuerpo = respuestas.get(x.getRequestURI().getPath());
                byte[] bytes = (cuerpo == null ? "{}" : cuerpo).getBytes(StandardCharsets.UTF_8);
                x.getResponseHeaders().add("Content-Type", "application/json");
                x.sendResponseHeaders(cuerpo == null ? 503 : 200, bytes.length);
                x.getResponseBody().write(bytes);
                x.close();
            });
            servidor.start();
            return servidor;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void entorno(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add(
                "aportaya.servicios.nucleo-financiero",
                () -> "http://127.0.0.1:" + nucleo.getAddress().getPort());
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("APORTES_WEBHOOK_SECRETO", () -> "secreto-webhook-solo-para-el-arranque-de-prueba");
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private HechosDeGrupos grupos;

    private UUID persona;
    private UUID obligacion;

    @BeforeEach
    void cuotaDeCien() {
        respuestas.clear();
        pedidos.clear();
        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(true, true)));
        persona = fixtura.usuario();
        obligacion = fixtura.obligacion(persona, "100.00", 10).id();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static void tiene(String monto, String moneda) {
        respuestas.put(
                "/billetera/cuentas/propia",
                "{\"cuentaId\":\"" + BILLETERA + "\",\"moneda\":\"BOB\",\"estado\":\"ACTIVA\"}");
        respuestas.put(
                "/billetera/" + BILLETERA + "/saldo",
                """
                {"cuentaId":"%s","disponible":{"monto":"%s","moneda":"%s"},"retenido":{"monto":"0.00","moneda":"BOB"},
                 "alCorteDe":"2026-12-25T00:00:00Z"}"""
                        .formatted(BILLETERA, monto, moneda));
    }

    private record Http(int estado, JsonNode json) {
        String codigo() {
            return json.path("codigo").asText();
        }
    }

    private Http pagar(UUID clave) {
        try {
            var r = mvc.perform(post("/aportes/obligaciones/{id}/pago-con-saldo", obligacion)
                            .with(Sesiones.de(persona, "PARTICIPANTE", "BILLETERA_OPERAR", "BILLETERA_VER"))
                            .header("Idempotency-Key", clave.toString())
                            .contentType("application/json")
                            .content("{}"))
                    .andReturn()
                    .getResponse();
            return new Http(r.getStatus(), JSON.readTree(r.getContentAsString(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String quedo() {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion) + " pagos, "
                + dslFixtura
                        .fetchOne("SELECT estado FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                        .get(0, String.class);
    }

    @ParameterizedTest(name = "saldo {0}")
    @ValueSource(strings = {"99.99", "0.00"})
    @DisplayName("rechaza una cuota de Bs 100 si el saldo no alcanza (AP-CU21-03): sin pago y con la cuota pendiente")
    void noAlcanza(String saldo) {
        tiene(saldo, "BOB");
        UUID clave = UUID.randomUUID();

        assertThat(pagar(clave).codigo()).isEqualTo("AP-CU21-03");
        assertThat(quedo()).isEqualTo("0 pagos, PENDIENTE");

        tiene("100.00", "BOB");
        assertThat(pagar(clave).estado()).as("con saldo, la misma clave paga").isEqualTo(201);
        assertThat(quedo()).isEqualTo("1 pagos, PAGADO");
    }

    @Test
    @DisplayName("rechaza si no se puede saber el saldo, o es de otra moneda (AP-CU21-15): no se cobra")
    void noSeSabe() {
        assertThat(pagar(UUID.randomUUID()).codigo()).as("nucleo caido").isEqualTo("AP-CU21-15");
        tiene("500.00", "USD");
        assertThat(pagar(UUID.randomUUID()).codigo()).as("otra moneda").isEqualTo("AP-CU21-15");
        tiene("500.00", "BOB");
        respuestas.put(
                "/billetera/" + BILLETERA + "/saldo",
                respuestas
                        .get("/billetera/" + BILLETERA + "/saldo")
                        .replace(BILLETERA.toString(), UUID.randomUUID().toString()));
        assertThat(pagar(UUID.randomUUID()).codigo()).as("otra cuenta").isEqualTo("AP-CU21-15");
        assertThat(quedo()).isEqualTo("0 pagos, PENDIENTE");
    }

    @Test
    @DisplayName("reintento de un pago hecho: devuelve el mismo aunque ya no haya saldo, sin volver a preguntarlo")
    void elReintentoNoPregunta() {
        tiene("100.00", "BOB");
        UUID clave = UUID.randomUUID();
        var primero = pagar(clave);
        assertThat(primero.estado()).as(primero.json().toString()).isEqualTo(201);
        tiene("0.00", "BOB");
        pedidos.clear();

        var segundo = pagar(clave);

        assertThat(segundo.estado()).isEqualTo(200);
        assertThat(segundo.json().path("pagoId")).isEqualTo(primero.json().path("pagoId"));
        assertThat(pedidos).isEmpty();
    }
}
