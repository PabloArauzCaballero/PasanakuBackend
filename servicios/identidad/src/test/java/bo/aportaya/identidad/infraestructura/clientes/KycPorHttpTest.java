package bo.aportaya.identidad.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.DocumentoDeIdentidad;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.EmisorParaKyc;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.HuellasDeDocumento;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * H4.S3.M4 · el adaptador {@link KycPorHttp} contra un kyc DE ENSAYO con la forma publicada en {@code kyc.yaml} (rutas
 * internas {@code /kyc/...}), HTTP real del JDK. Es un doble del servidor, declarado (regla 65): la integracion contra
 * kyc de verdad es H4.S3.M6.
 *
 * <p>Fija QUIEN firma (la credencial de servicio {@code SERVICIO_IDENTIDAD}, de vida corta), que el documento viaja
 * hasheado y nunca en claro, y los tres niveles: correcto (respuesta del contrato), limite (422 AP-CU01-03 de kyc: el
 * mismo error que el alta devolvia antes) e invalido (5xx, cuerpo ilegible, kyc caido: AP-CU01-13, nunca un 500).
 */
class KycPorHttpTest {

    private static final UUID PERSONA = UUID.fromString("f1300000-0000-4000-8000-000000000001");

    private record Pedido(String ruta, String autorizacion, String idempotencia, String cuerpo) {}

    private HttpServer kyc;
    private final List<Pedido> recibidos = new CopyOnWriteArrayList<>();
    private volatile int estado = 200;
    private volatile String respuesta = "{}";
    private KycPorHttp adaptador;

    @BeforeEach
    void levantar() throws IOException {
        kyc = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        kyc.createContext("/", intercambio -> {
            recibidos.add(new Pedido(
                    intercambio.getRequestURI().getPath(),
                    intercambio.getRequestHeaders().getFirst("Authorization"),
                    intercambio.getRequestHeaders().getFirst("Idempotency-Key"),
                    new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                intercambio.getResponseBody().write(bytes);
            }
            intercambio.close();
        });
        kyc.start();
        adaptador = adaptadorHacia("http://127.0.0.1:" + kyc.getAddress().getPort());
    }

    @AfterEach
    void apagar() {
        kyc.stop(0);
    }

    private static KycPorHttp adaptadorHacia(String url) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(500));
        fabrica.setReadTimeout(Duration.ofSeconds(2));
        return new KycPorHttp(
                RestClient.builder().requestFactory(fabrica),
                url,
                ConfiguracionDeCircuito.porOmision(),
                new EmisorParaKyc(new EmisorDeAcceso("", "")));
    }

    private static DocumentoDeIdentidad carnet() {
        return DocumentoDeIdentidad.de(
                DocumentoDeIdentidad.Tipo.CI, "7654321", "pimienta-de-prueba", "BO", "LP", LocalDate.of(2031, 3, 1));
    }

    @Test
    @DisplayName(
            "correcto · registrar el documento: firma SERVICIO_IDENTIDAD, clave = la persona, y el numero no viaja")
    void registrarFirmaYNoMandaElNumero() throws Exception {
        UUID verificacion = UUID.randomUUID();
        estado = 201;
        respuesta = "{\"verificacionId\":\"" + verificacion + "\"}";

        assertThat(adaptador.registrarDocumentoDelAlta(PERSONA, carnet(), "cifrado:x"))
                .isEqualTo(verificacion);

        Pedido pedido = recibidos.get(0);
        assertThat(pedido.ruta()).isEqualTo("/kyc/altas/" + PERSONA + "/documento");
        assertThat(pedido.idempotencia()).isEqualTo(PERSONA.toString());
        assertThat(pedido.cuerpo()).doesNotContain("7654321").contains(carnet().hashNumero());
        var token = SignedJWT.parse(pedido.autorizacion().substring("Bearer ".length()));
        assertThat(token.getJWTClaimsSet().getStringClaim("rol")).isEqualTo("SERVICIO_IDENTIDAD");
        assertThat(token.getJWTClaimsSet().getExpirationTime().toInstant())
                .isBefore(java.time.Instant.now().plus(Duration.ofMinutes(3)));
    }

    @Test
    @DisplayName("condicion 125: con clave viajan las tres huellas y no el numero; sin clave no viaja ninguna")
    void lasHuellas() {
        estado = 201;
        respuesta = "{\"verificacionId\":\"" + UUID.randomUUID() + "\"}";
        var huellas = new HuellasDeDocumento("clave-sintetica-de-treinta-y-dos-o-mas");
        var documento = carnet().conHuella(huellas, "7654321");

        adaptador.registrarDocumentoDelAlta(PERSONA, documento, "cifrado:x");
        adaptador.registrarDocumentoDelAlta(
                PERSONA, carnet().conHuella(new HuellasDeDocumento(""), "7654321"), "cifrado:x");

        assertThat(recibidos.get(0).cuerpo())
                .contains(
                        "\"huellaNumero\":\"" + documento.huella().numero(),
                        "\"huellaCompleta\":\"" + documento.huella().completa(),
                        "\"huellaClave\":\"" + documento.huella().claveId())
                .doesNotContain("7654321");
        assertThat(recibidos.get(1).cuerpo()).doesNotContain("huella");
    }

    @Test
    @DisplayName("correcto · disponibilidad: lo que kyc contesta, con el hash y la cuenta que se retoma")
    void disponibilidad() {
        respuesta = "{\"disponible\":false}";

        assertThat(adaptador.documentoDisponible(carnet().hashNumero(), "LP", PERSONA))
                .isFalse();
        assertThat(recibidos.get(0).cuerpo()).contains(PERSONA.toString()).contains("\"lugarExpedicion\":\"LP\"");
    }

    @Test
    @DisplayName("F1.L4.M13 · correcto · disponibilidad ocupada trae el titular para avisarle; libre no")
    void disponibilidadConTitular() {
        UUID titular = UUID.randomUUID();
        respuesta = "{\"disponible\":false,\"titularId\":\"" + titular + "\"}";
        var ocupado = adaptador.consultarDocumento(carnet().hashNumero(), "LP", null);
        assertThat(ocupado.libre()).isFalse();
        assertThat(ocupado.titularId()).contains(titular);

        respuesta = "{\"disponible\":true}";
        var libre = adaptador.consultarDocumento(carnet().hashNumero(), "LP", null);
        assertThat(libre.libre()).isTrue();
        assertThat(libre.titularId()).isEmpty();
    }

    @Test
    @DisplayName("F1.L4.M13 · limite · un kyc anterior (sin titularId) sigue funcionando: ocupado, titular desconocido")
    void kycAnteriorSinTitular() {
        respuesta = "{\"disponible\":false}";
        var ocupado = adaptador.consultarDocumento(carnet().hashNumero(), "LP", null);
        assertThat(ocupado.libre()).isFalse();
        assertThat(ocupado.titularId()).isEmpty();
    }

    @Test
    @DisplayName("F1.L4.M13 · invalido · kyc responde 500: AP-CU01-13, nunca un titular inventado")
    void kycCaidoNoInventaTitular() {
        estado = 500;
        respuesta = "{}";
        assertThatThrownBy(() -> adaptador.consultarDocumento(carnet().hashNumero(), "LP", null))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-13"));
    }

    @Test
    @DisplayName("limite · 422 AP-CU01-03 de kyc sale como el MISMO AP-CU01-03 campo documento del alta")
    void documentoDeOtraPersona() {
        estado = 422;
        respuesta = "{\"codigo\":\"AP-CU01-03\",\"mensaje\":\"x\",\"trazaId\":\"t\"}";

        assertThatThrownBy(() -> adaptador.registrarDocumentoDelAlta(PERSONA, carnet(), "cifrado:x"))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU01-03");
                    assertThat(e.detalle()).containsEntry("campo", "documento");
                });
    }

    @Test
    @DisplayName("invalido · 500 o cuerpo ilegible de kyc: AP-CU01-13, nunca un 500 hacia quien llama")
    void kycRespondeMal() {
        estado = 500;
        respuesta = "{\"codigo\":\"AP-INT-01\"}";
        assertThatThrownBy(() -> adaptador.documentoDisponible(carnet().hashNumero(), "LP", null))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-13"));

        estado = 200;
        respuesta = "esto no es json";
        assertThatThrownBy(() -> adaptador.borradorDelAlta("ana@ejemplo.test", null))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-13"));
    }

    @Test
    @DisplayName("invalido · kyc caido (nadie escucha): AP-CU01-13 en cada operacion")
    void kycCaido() {
        kyc.stop(0);
        var sinKyc = adaptadorHacia("http://127.0.0.1:" + kyc.getAddress().getPort());

        for (Runnable llamada : List.<Runnable>of(
                () -> sinKyc.documentoDisponible(carnet().hashNumero(), "LP", null),
                () -> sinKyc.registrarDocumentoDelAlta(PERSONA, carnet(), "cifrado:x"),
                () -> sinKyc.borradorDelAlta("ana@ejemplo.test", null),
                () -> sinKyc.eliminarBorrador("ana@ejemplo.test"))) {
            assertThatThrownBy(llamada::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                            e.codigo().valor())
                    .isEqualTo("AP-CU01-13"));
        }
    }
}
