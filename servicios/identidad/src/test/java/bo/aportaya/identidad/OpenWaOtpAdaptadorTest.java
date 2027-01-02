package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp.Comprobacion;
import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp.Envio;
import bo.aportaya.identidad.infraestructura.adaptadores.whatsapp.ConfiguracionDeWhatsApp;
import bo.aportaya.identidad.infraestructura.adaptadores.whatsapp.OpenWaOtpAdaptador;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/** El adaptador contra un DOBLE por HTTP que contesta con los cuerpos de OpenWA-OTP 1e86b6e9. */
class OpenWaOtpAdaptadorTest {

    private static final String TELEFONO = "+59100000000";

    private HttpServer servidor;
    private final List<String> pedidos = new ArrayList<>();
    private volatile int estado = 200;
    private volatile String cuerpo = "{}";
    private volatile String reintentarEn;
    private volatile long demora;
    private final ListAppender<ILoggingEvent> registros = new ListAppender<>();

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            pedidos.add(intercambio.getRequestURI() + " key="
                    + intercambio.getRequestHeaders().getFirst("x-api-key")
                    + " auth=" + intercambio.getRequestHeaders().getFirst("Authorization") + " "
                    + new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            dormir(demora);
            byte[] salida = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            if (reintentarEn != null) {
                intercambio.getResponseHeaders().add("Retry-After", reintentarEn);
            }
            intercambio.sendResponseHeaders(estado, salida.length);
            intercambio.getResponseBody().write(salida);
            intercambio.close();
        });
        servidor.start();
        registros.start();
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).addAppender(registros);
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
        ((Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME)).detachAppender(registros);
        // Ninguna falla puede dejar el numero ni el codigo en un registro.
        assertThat(registros.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(m -> m.contains("59100000000") || m.contains("654321") || m.contains("clave-sintetica"));
    }

    @Test
    void elEnvioCorrectoViajaEnElCuerpoYConSuClave() {
        cuerpo = "{\"ok\":true,\"message\":\"OTP sent to +59100000000\",\"expiresIn\":600}";
        assertThat(adaptador().enviar(TELEFONO)).isEqualTo(Envio.enviado(600));
        assertThat(pedidos)
                .containsExactly("/api/v1/send-otp key=clave-sintetica auth=null {\"phone\":\"+59100000000\"}");
    }

    @Test
    void lasRespuestasDeEnvioSeTraducen() {
        var adaptador = adaptador();
        estado = 429;
        cuerpo = "{\"ok\":false,\"error\":\"Please wait 42s\",\"retryAfter\":42}";
        assertThat(adaptador.enviar(TELEFONO)).isEqualTo(Envio.esperar(42));
        cuerpo = "{\"ok\":false,\"error\":\"Too many OTP requests. Please try again later.\"}";
        reintentarEn = "900";
        assertThat(adaptador.enviar(TELEFONO)).isEqualTo(Envio.esperar(900));
        reintentarEn = null;
        estado = 400;
        cuerpo = "{\"ok\":false,\"error\":\"This phone number is not registered on WhatsApp.\"}";
        assertThat(adaptador.enviar(TELEFONO)).isEqualTo(Envio.sinWhatsApp());
        cuerpo = "{\"ok\":false,\"error\":\"Provide a valid mobile number\"}";
        assertThat(adaptador.enviar(TELEFONO)).isEqualTo(Envio.noDisponible());
        estado = 401;
        assertThat(adaptador.enviar(TELEFONO)).isEqualTo(Envio.noDisponible());
        estado = 502;
        cuerpo = "{\"ok\":false,\"error\":\"Send failed for +59100000000\"}";
        assertThat(adaptador.enviar(TELEFONO)).isEqualTo(Envio.noDisponible());
    }

    @Test
    void unEnvioQueNoContestaNoSeRepite() {
        demora = 600;
        // No se sabe si salio: se dice asi, y no «no disponible».
        assertThat(adaptador().enviar(TELEFONO)).isEqualTo(Envio.incierto());
        assertThat(pedidos).hasSize(1);
    }

    @Test
    void laPasarelaApagadaNoConfirma() {
        var adaptador = adaptador();
        servidor.stop(0);
        assertThat(adaptador.enviar(TELEFONO)).isEqualTo(Envio.noDisponible());
        assertThat(adaptador.comprobar(TELEFONO, "654321")).isEqualTo(Comprobacion.NO_DISPONIBLE);
    }

    @Test
    void trasVariasCaidasSeDejaDeLlamar() {
        var adaptador = adaptador();
        estado = 502;
        for (int i = 0; i < 8; i++) {
            adaptador.enviar(TELEFONO);
        }
        assertThat(pedidos).hasSize(4);
    }

    @Test
    void lasRespuestasDeComprobacionSeTraducen() {
        var adaptador = adaptador();
        cuerpo = "{\"ok\":true,\"verified\":true}";
        assertThat(adaptador.comprobar(TELEFONO, "654321")).isEqualTo(Comprobacion.CORRECTO);
        cuerpo = "{\"ok\":true}";
        assertThat(adaptador.comprobar(TELEFONO, "654321")).isEqualTo(Comprobacion.NO_DISPONIBLE);
        estado = 400;
        cuerpo = "{\"ok\":false,\"verified\":false,\"error\":\"Invalid OTP.\",\"attemptsLeft\":4}";
        assertThat(adaptador.comprobar(TELEFONO, "654321")).isEqualTo(Comprobacion.INCORRECTO);
        cuerpo = "{\"ok\":false,\"verified\":false,\"error\":\"OTP not found or already used.\"}";
        assertThat(adaptador.comprobar(TELEFONO, "654321")).isEqualTo(Comprobacion.YA_NO_SIRVE);
        cuerpo = "{\"ok\":false,\"verified\":false,\"error\":\"OTP expired. Request a new one.\"}";
        assertThat(adaptador.comprobar(TELEFONO, "654321")).isEqualTo(Comprobacion.YA_NO_SIRVE);
        estado = 429;
        cuerpo = "{\"ok\":false,\"verified\":false,\"error\":\"Too many invalid attempts. Request a new OTP.\"}";
        assertThat(adaptador.comprobar(TELEFONO, "654321")).isEqualTo(Comprobacion.YA_NO_SIRVE);
        cuerpo = "{\"ok\":false,\"error\":\"Too many verification attempts. Please try again later.\"}";
        assertThat(adaptador.comprobar(TELEFONO, "654321")).isEqualTo(Comprobacion.NO_DISPONIBLE);
    }

    @Test
    void encendidoSinDireccionOSinClaveNoArranca() {
        var configuracion = new ConfiguracionDeWhatsApp();
        var circuito = ConfiguracionDeCircuito.porOmision();
        var espera = Duration.ofSeconds(1);
        assertThat(configuracion
                        .codigoPorWhatsApp(false, "", "", espera, circuito)
                        .habilitado())
                .isFalse();
        assertThat(configuracion
                        .codigoPorWhatsApp(true, "http://openwa:3000", "k", espera, circuito)
                        .habilitado())
                .isTrue();
        for (var mal : List.of(
                new String[] {"", "k"}, new String[] {"http://openwa:3000", " "}, new String[] {"openwa:3000", "k"})) {
            assertThatThrownBy(() -> configuracion.codigoPorWhatsApp(true, mal[0], mal[1], espera, circuito))
                    .isInstanceOfAny(IllegalStateException.class, IllegalArgumentException.class);
        }
    }

    private OpenWaOtpAdaptador adaptador() {
        return new OpenWaOtpAdaptador(
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                "clave-sintetica",
                Duration.ofMillis(300),
                new ConfiguracionDeCircuito(4, 50, Duration.ofSeconds(30), 1));
    }

    private static void dormir(long milisegundos) {
        try {
            Thread.sleep(milisegundos);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
