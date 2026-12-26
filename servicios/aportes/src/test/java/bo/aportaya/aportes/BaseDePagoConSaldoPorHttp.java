package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.aportes.aplicacion.CU21CompensarAporte;
import bo.aportaya.aportes.aplicacion.CU21CompensarAporte.AporteNoAplicado;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte.AporteAplicado;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte.Resultado;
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
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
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

/**
 * Pagar una cuota con saldo, por HTTP y con el rol real de la base ({@code svc_aportes}). {@code nucleo-financiero} es un
 * servidor local de prueba y {@code grupos} un doble (regla 65).
 */
@SpringBootTest(
        properties = {
            "spring.datasource.hikari.connection-init-sql=SET ROLE svc_aportes",
            "spring.datasource.hikari.minimum-idle=1",
            // El segundo factor se prueba en CU21CuotaConfirmadaTest: aca, la convivencia que lo admite ausente.
            "aportaya.pago-con-saldo.exigir-segundo-factor=false",
            "aportaya.resiliencia.circuito.ventana=100000"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class BaseDePagoConSaldoPorHttp extends BaseDeAportes {

    protected static final ObjectMapper JSON = new ObjectMapper();
    protected static final UUID BILLETERA = UUID.randomUUID();
    protected static final Map<String, String> respuestas = new ConcurrentHashMap<>();
    protected static final List<String> pedidos = new CopyOnWriteArrayList<>();
    /** Lo que pasa, una sola vez, mientras un pago esta preguntando el saldo. */
    protected static final AtomicReference<Runnable> mientrasPreguntaElSaldo = new AtomicReference<>(() -> {});

    protected static final HttpServer nucleo = levantar();

    private static HttpServer levantar() {
        try {
            var servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            servidor.setExecutor(Executors.newCachedThreadPool());
            servidor.createContext("/", x -> {
                pedidos.add(x.getRequestURI().toString());
                if (x.getRequestURI().getPath().endsWith("/saldo")) {
                    mientrasPreguntaElSaldo.getAndSet(() -> {}).run();
                }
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
    protected MockMvc mvc;

    @MockitoBean
    private HechosDeGrupos grupos;

    protected UUID persona;
    protected UUID obligacion;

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

    protected static void tiene(String monto, String moneda) {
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

    protected record Http(int estado, JsonNode json) {
        String codigo() {
            return json.path("codigo").asText();
        }
    }

    protected Http pagar(UUID clave) {
        return pagar(obligacion, clave);
    }

    protected Http pagar(UUID cuota, UUID clave) {
        try {
            var r = mvc.perform(post("/aportes/obligaciones/{id}/pago-con-saldo", cuota)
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

    protected String quedo() {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion) + " pagos, "
                + dslFixtura
                        .fetchOne("SELECT estado FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                        .get(0, String.class);
    }

    @Autowired
    private CU21ConfirmarAporte confirmar;

    @Autowired
    private CU21CompensarAporte compensar;

    protected Resultado debitado(UUID pago, UUID cuota) {
        return confirmar.procesar(new AporteAplicado(UUID.randomUUID(), UUID.randomUUID(), pago, cuota));
    }

    protected CU21CompensarAporte.Salida noDebitado(UUID pago, UUID cuota) {
        return compensar.procesar(
                new AporteNoAplicado(UUID.randomUUID(), UUID.randomUUID(), pago, cuota, "SALDO_INSUFICIENTE"));
    }

    protected UUID pagoDe(Http respuesta) {
        assertThat(respuesta.estado()).as(respuesta.json().toString()).isEqualTo(201);
        return UUID.fromString(respuesta.json().path("pagoId").asText());
    }

    protected String estadoDe(UUID cuota) {
        return dslFixtura
                .fetchOne("SELECT estado FROM aportes.obligacion_aporte WHERE id = ?", cuota)
                .get(0, String.class);
    }

    protected int eventos(String tipo, UUID agregado) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?", tipo, agregado);
    }
}
