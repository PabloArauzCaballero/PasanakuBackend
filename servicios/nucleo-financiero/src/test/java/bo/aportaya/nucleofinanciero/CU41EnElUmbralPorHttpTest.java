package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * La persona carga y transfiere por HTTP al servidor real, con la conexion {@code svc_nucleo_financiero} y los umbrales de
 * la semilla. La que alcanza el umbral responde igual que cualquier otra: ni error ni una palabra de mas (deber de reserva).
 *
 * <p>DOBLES DECLARADOS (regla 65), ninguno es lo que se prueba: el token (acepta como bearer el id de la persona), la
 * comision (gratuita) y a quien apunta un alias (lo dice {@code grupos}). Datos SINTETICOS.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
class CU41EnElUmbralPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DSLContext DUENO = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
    private static final FixturaDeBilletera FIXTURA = new FixturaDeBilletera(DUENO);

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add(
                "spring.datasource.url", () -> contenedor.getJdbcUrl() + "&options=-c%20role=svc_nucleo_financiero");
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        UUID puente = FIXTURA.puenteDeCustodia();
        String saldoDeUsuarios = FixturaDeEspejo.armar(DUENO, new FixturaDeNucleoFinanciero(DUENO), puente)
                .codigoSaldoUsuarios();
        registro.add("CUENTA_LOGICA_SALDO_USUARIOS_BOB", () -> saldoDeUsuarios);
        registro.add("CUENTA_PUENTE_CUSTODIA", puente::toString);
        registro.add("SALDO_MAXIMO_BILLETERA_BOB", () -> "1000000.00");
        registro.add("SALDO_MAXIMO_BILLETERA_USD", () -> "150000.00");
        registro.add("QR_INTERNO_CLAVE", () -> "clave-de-prueba-de-los-qr-internos-0001");
        registro.add("TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR", () -> "false");
        registro.add("spring.task.scheduling.enabled", () -> "false");
    }

    @TestConfiguration
    static class Dobles {
        @Bean
        @Primary
        JwtDecoder tokenDeEnsayo() {
            return token -> Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject(token)
                    .claim("rol", "PARTICIPANTE")
                    .claim("permisos", List.of("BILLETERA_VER", "BILLETERA_OPERAR"))
                    .claim("sesion_id", UUID.randomUUID().toString())
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(300))
                    .build();
        }
    }

    @MockitoBean
    private CotizadorDeComision comision;

    @MockitoBean
    private HechosDeOtrosServicios afuera;

    @LocalServerPort
    private int puerto;

    private UUID persona;
    private UUID suya;

    @BeforeEach
    void escenario() {
        DUENO.execute("DELETE FROM catalogo.tipo_cambio");
        // Sintetico: 0,1 dolares por boliviano. 6.000 + 4.000 BOB son justo 1.000 USD.
        DUENO.execute(
                """
                INSERT INTO catalogo.tipo_cambio (moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en)
                VALUES ('BOB', 'USD', current_date - 1, 0.1, 'MANUAL', now())
                """);
        UmbralesDeLaSemilla.encender(DUENO);
        FIXTURA.limpiarBilleteras();
        FIXTURA.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
        FIXTURA.limite("TRANSFERENCIA", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
        persona = FIXTURA.usuario();
        suya = FIXTURA.billetera(persona, "ESTANDAR", BigDecimal.ZERO);
        when(comision.cotizar(any(), any(), any(), any())).thenAnswer(i -> {
            Dinero base = i.getArgument(2);
            Dinero cero = Dinero.cero(Moneda.BOB);
            return Optional.of(new CotizadorDeComision.Cotizacion(
                    Optional.empty(), base, cero, cero, cero, Optional.empty(), true));
        });
    }

    @AfterEach
    void apagar() {
        UmbralesDeLaSemilla.apagar(DUENO);
    }

    @Test
    @DisplayName("carga por HTTP: la que llega al umbral se acredita, queda registrada y responde con la misma forma")
    void carga() throws Exception {
        var debajo = cargar("6000.00");
        assertThat(registros("PCC-01")).isZero();
        var enElUmbral = cargar("4000.00");
        assertThat(registros("PCC-01")).isEqualTo(1);

        assertThat(saldo(suya)).isEqualByComparingTo("10000.00");
        mismaForma(debajo, enElUmbral);
    }

    @Test
    @DisplayName(
            "transferencia por HTTP: la que llega al umbral se ejecuta, queda registrada y responde con la misma forma")
    void transferencia() throws Exception {
        UUID amiga = FIXTURA.usuario();
        UUID deAmiga = FIXTURA.billetera(amiga, "ESTANDAR", BigDecimal.ZERO);
        when(afuera.usuarioDelAlias(anyString())).thenReturn(Optional.of(amiga));
        cargar("9000.00");
        cargar("9000.00");

        var debajo = transferir("6000.00");
        assertThat(registros("ROG-03")).isZero();
        var enElUmbral = transferir("4000.00");
        assertThat(registros("ROG-03")).isEqualTo(1);

        assertThat(saldo(deAmiga)).isEqualByComparingTo("10000.00");
        mismaForma(debajo, enElUmbral);
    }

    private static void mismaForma(JsonNode una, JsonNode otra) {
        assertThat(nombres(otra)).isEqualTo(nombres(una));
        assertThat(otra.toString().toLowerCase(java.util.Locale.ROOT))
                .doesNotContain("uif", "umbral", "formulario", "pcc", "rog-", "declaracion", "relevante");
    }

    private static List<String> nombres(JsonNode n) {
        return java.util.stream.StreamSupport.stream(((Iterable<String>) n::fieldNames).spliterator(), false)
                .sorted()
                .toList();
    }

    private JsonNode cargar(String monto) throws Exception {
        var orden = pedir(
                "/billetera/recargas",
                """
                {"cuentaBilleteraId":"%s","medio":"QR","monto":{"monto":"%s","moneda":"BOB"}}
                """
                        .formatted(suya, monto),
                201);
        return pedir("/recargas-de-prueba/" + orden.get("ordenRecargaId").asText() + "/pago", "", 200);
    }

    private JsonNode transferir(String monto) throws Exception {
        return pedir(
                "/billetera/transferencias",
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"ALIAS","valor":"amiga"},"concepto":"prueba",
                 "monto":{"monto":"%s","moneda":"BOB"}}
                """
                        .formatted(suya, monto),
                201);
    }

    private JsonNode pedir(String ruta, String cuerpo, int esperado) throws Exception {
        HttpResponse<String> r;
        try (var cliente = HttpClient.newHttpClient()) {
            r = cliente.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                            .header("Authorization", "Bearer " + persona)
                            .header("Content-Type", "application/json")
                            .header("Idempotency-Key", UUID.randomUUID().toString())
                            .POST(
                                    cuerpo.isEmpty()
                                            ? HttpRequest.BodyPublishers.noBody()
                                            : HttpRequest.BodyPublishers.ofString(cuerpo))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
        }
        assertThat(r.statusCode()).as("%s -> %s", ruta, r.body()).isEqualTo(esperado);
        return JSON.readTree(r.body());
    }

    private int registros(String formulario) {
        return DUENO.fetchOne(
                        """
                        SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante
                         WHERE usuario_id = ? AND formulario = ?
                        """,
                        persona,
                        formulario)
                .get(0, Integer.class);
    }

    private static BigDecimal saldo(UUID cuenta) {
        return DUENO.fetchOne("SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta)
                .get(0, BigDecimal.class);
    }
}
