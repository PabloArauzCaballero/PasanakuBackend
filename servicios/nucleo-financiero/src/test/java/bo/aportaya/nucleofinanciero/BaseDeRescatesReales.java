package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Dos personas con 1000 invertidos cada una, por HTTP y con el rol real de la base ({@code SET ROLE}): lo comun de las pruebas
 * de R-BIL-39. {@link BaseDeBilletera} se conecta como duenio y no ve ni permisos ni politicas de fila.
 */
@SpringBootTest(
        properties = {
            "spring.datasource.hikari.connection-init-sql=SET ROLE svc_nucleo_financiero",
            "spring.datasource.hikari.maximum-pool-size=4"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class BaseDeRescatesReales extends BaseDeBilletera {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    protected MockMvc mvc;

    protected UUID persona;
    protected UUID billetera;
    protected UUID otra;
    protected UUID suBilletera;
    protected UUID ordenDePersona;
    protected UUID ordenDeOtra;

    @DynamicPropertySource
    static void entorno(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("CUENTA_LOGICA_SALDO_USUARIOS_BOB", () -> FixturaDeEspejo.actual()
                .codigoSaldoUsuarios());
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("CUENTA_PUENTE_CUSTODIA", () -> "00000000-0000-0000-0000-0000000000c0");
        registro.add("SALDO_MAXIMO_BILLETERA_BOB", () -> "1000000.00");
        registro.add("SALDO_MAXIMO_BILLETERA_USD", () -> "150000.00");
        registro.add("QR_INTERNO_CLAVE", () -> "clave-de-prueba-de-los-qr-internos-0001");
    }

    @BeforeEach
    void dosInversiones() throws Exception {
        persona = fixtura.usuario();
        billetera = fixtura.billetera(persona, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(billetera, new BigDecimal("1000.00"));
        new FixturaDeSistema(dslFixtura, fixtura).custodiaDeInversion("BOB");
        otra = fixtura.usuario();
        suBilletera = fixtura.billetera(otra, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(suBilletera, new BigDecimal("1000.00"));
        ordenDePersona = invertir(persona, billetera, "1000.00");
        ordenDeOtra = invertir(otra, suBilletera, "1000.00");
    }

    record Http(int estado, String crudo) {
        JsonNode json() {
            try {
                return JSON.readTree(crudo);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException(crudo, e);
            }
        }

        String codigo() {
            return json().path("codigo").asText();
        }
    }

    /** disponible/retenido segun el LIBRO, no la cache. */
    protected String saldos(UUID cuenta) {
        var f = dslFixtura.fetchOne(
                """
                SELECT (SELECT COALESCE(SUM(CASE WHEN sentido = 'CREDITO' THEN monto ELSE -monto END), 0)
                          FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id = ?) AS libro,
                       (SELECT COALESCE(SUM(monto), 0) FROM nucleo_financiero.retencion_saldo
                         WHERE cuenta_billetera_id = ? AND estado = 'VIGENTE') AS retenido
                """,
                cuenta,
                cuenta);
        var retenido = f.get("retenido", BigDecimal.class).setScale(2);
        return f.get("libro", BigDecimal.class).setScale(2).subtract(retenido) + "/" + retenido;
    }

    protected Http hacer(UUID quien, MockHttpServletRequestBuilder pedido, String cuerpo, String... permisos)
            throws Exception {
        var r = mvc.perform(pedido.contentType("application/json")
                        .content(cuerpo)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .with(Sesiones.enSesion(
                                quien,
                                UUID.randomUUID(),
                                permisos.length > 0 ? "BACKOFFICE" : "PARTICIPANTE",
                                permisos.length > 0 ? permisos : new String[] {"BILLETERA_OPERAR"})))
                .andReturn()
                .getResponse();
        return new Http(r.getStatus(), r.getContentAsString(StandardCharsets.UTF_8));
    }

    protected UUID invertir(UUID quien, UUID cuenta, String monto) throws Exception {
        UUID orden = UUID.randomUUID();
        var retencion = hacer(
                quien,
                post("/billetera/retenciones"),
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"motivo":"INVERSION_VOLUNTARIA",
                 "referenciaTipo":"ORDEN_INVERSION","referenciaId":"%s"}"""
                        .formatted(cuenta, monto, orden));
        assertThat(retencion.estado()).as(retencion.crudo()).isEqualTo(201);
        var debito = hacer(
                UUID.randomUUID(),
                post("/billetera/inversiones/debitos"),
                """
                {"retencionId":"%s","monto":{"monto":"%s","moneda":"BOB"}}"""
                        .formatted(retencion.json().path("retencionId").asText(), monto),
                "SERVICIO_INVERSIONES");
        assertThat(debito.estado()).as(debito.crudo()).isEqualTo(200);
        return orden;
    }

    protected Http rescatar(UUID cuenta, String monto, UUID orden) throws Exception {
        String deLaOrden = orden == null ? "" : ",\"ordenInversionId\":\"" + orden + "\"";
        return hacer(
                UUID.randomUUID(),
                post("/billetera/inversiones/acreditaciones"),
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"referenciaId":"%s"%s}"""
                        .formatted(cuenta, monto, UUID.randomUUID(), deLaOrden),
                "SERVICIO_INVERSIONES");
    }
}
