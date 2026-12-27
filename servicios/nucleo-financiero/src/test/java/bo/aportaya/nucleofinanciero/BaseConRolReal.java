package bo.aportaya.nucleofinanciero;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.infraestructura.EmisorDeEvidenciaDePrueba;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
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
 * El servicio entero, por HTTP, como corre en TEST: perfil {@code local}, conectado a PostgreSQL con el rol REAL ({@code SET
 * ROLE svc_nucleo_financiero}) y con el validador real del segundo factor.
 *
 * <p>Es la diferencia con {@link BaseDeBilletera}, que se conecta como duenio de la base y por eso no ve la politica de fila:
 * asi paso inadvertido que ningun QR se podia emitir ni pagar. Los otros servicios son {@link OtrosServicios} y la firma de
 * identidad es {@link EmisorDeEvidenciaDePrueba}: dobles declarados.
 */
@SpringBootTest(
        properties = {
            "spring.datasource.hikari.connection-init-sql=SET ROLE svc_nucleo_financiero",
            "RETIRO_DESEMBOLSO_MODO=prueba",
            "aportaya.retiro.destino.timeout=PT0.5S",
            "aportaya.socios.publicidad.timeout=PT0.5S",
            "aportaya.socios.publicidad.credencial-servicio=token-de-servicio-sintetico",
            // El circuito se prueba aparte: aca los fallos de un caso no pueden cerrarle la puerta al siguiente.
            "aportaya.resiliencia.circuito.ventana=100000"
        })
@AutoConfigureMockMvc
@ActiveProfiles("local")
abstract class BaseConRolReal extends BaseDeBilletera {

    static final UUID NEGOCIO_DE_PRUEBA = UUID.fromString("5a5d0000-0000-4000-8000-0000000000a1");
    /** Sin broker, como siempre: los casos no lo necesitan. La clase que prueba Kafka de verdad pone el suyo. */
    static String broker = "localhost:9092";

    static final OtrosServicios otros = new OtrosServicios();
    static final EmisorDeEvidenciaDePrueba identidad = new EmisorDeEvidenciaDePrueba();
    static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    MockMvc mvc;

    UUID persona;
    UUID billetera;

    @DynamicPropertySource
    static void entorno(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> broker);
        registro.add("aportaya.jwt.jwks-uri", () -> identidad.jwksUri().toString());
        registro.add("CUENTA_PUENTE_CUSTODIA", () -> puente.toString());
        registro.add("SALDO_MAXIMO_BILLETERA_BOB", () -> "1000000.00");
        registro.add("SALDO_MAXIMO_BILLETERA_USD", () -> "150000.00");
        registro.add("QR_INTERNO_CLAVE", () -> "clave-de-prueba-de-los-qr-internos-0001");
        registro.add("QR_NEGOCIO_DE_PRUEBA_SOCIO", NEGOCIO_DE_PRUEBA::toString);
        registro.add("CUENTA_LOGICA_SALDO_USUARIOS_BOB", () -> FixturaDeEspejo.actual()
                .codigoSaldoUsuarios());
        registro.add("URL_ENTREGAS", otros::url);
        registro.add("URL_PUBLICIDAD", otros::url);
        registro.add("URL_TARIFAS", otros::url);
        registro.add("URL_GRUPOS", otros::url);
        registro.add("URL_APORTES", otros::url);
    }

    @Autowired
    private io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry circuitos;

    @BeforeEach
    void escenario() {
        // Los errores que simula un caso no pueden dejarle la puerta cerrada (30 s) al siguiente.
        circuitos.getAllCircuitBreakers().forEach(io.github.resilience4j.circuitbreaker.CircuitBreaker::reset);
        otros.respuestas.clear();
        otros.pedidos.clear();
        otros.cotizaciones.clear();
        otros.tarifaGratuita();
        EscenarioDeRetiro.catalogo();
        persona = fixtura.usuario();
        billetera = fixtura.billetera(persona, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(billetera, new BigDecimal("1000.00"));
    }

    @AfterEach
    void limpiarEscenario() {
        dslFixtura.execute("DELETE FROM nucleo_financiero.qr_transferencia");
        fixtura.limpiarBilleteras();
    }

    /** Lo que {@code entregas} contesta por la cuenta de cobro. */
    UUID cuentaDeCobro(String estado, String moneda, String disponibleDesde) {
        UUID id = UUID.randomUUID();
        otros.contesta(
                "/cuentas-bancarias/mia",
                200,
                """
                {"cuenta":{"cuentaId":"%s","numeroEnmascarado":"****4321","entidadFinanciera":"Banco Sintetico",
                 "estado":"%s","moneda":"%s","disponibleDesde":%s}}"""
                        .formatted(
                                id, estado, moneda, disponibleDesde == null ? "null" : "\"" + disponibleDesde + "\""));
        return id;
    }

    UUID cuentaDeCobroLista() {
        return cuentaDeCobro("VERIFICADA", "BOB", "2026-01-01T00:00:00Z");
    }

    String evidencia(UUID destino, String monto, UUID clave) {
        return identidad.ligada(
                persona,
                UUID.randomUUID(),
                new LigaduraDeRetiro(billetera, destino, EscenarioDeRetiro.bob(monto), clave.toString()).huella());
    }

    Http retirar(UUID destino, String monto, UUID clave, String evidencia) {
        String mfa = evidencia == null ? "" : ",\"evidenciaMfa\":\"" + evidencia + "\"";
        return enviar(
                persona,
                post("/billetera/retiros"),
                clave,
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"instrumentoDestinoId":"%s"%s}"""
                        .formatted(billetera, monto, destino, mfa));
    }

    /** Un retiro pedido como corresponde; devuelve la orden. */
    UUID retiroPedido(String monto) {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        var r = retirar(destino, monto, clave, evidencia(destino, monto, clave));
        org.assertj.core.api.Assertions.assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return UUID.fromString(r.json().path("ordenRetiroId").asText());
    }

    record Http(int estado, String crudo) {
        JsonNode json() {
            try {
                return JSON.readTree(crudo);
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new IllegalStateException(crudo, e);
            }
        }

        String codigo() {
            return json().path("codigo").asText();
        }
    }

    Http enviar(UUID quien, String ruta, UUID clave, String cuerpo, String... permisos) {
        return enviar(quien, post(ruta), clave, cuerpo, permisos);
    }

    /** Con la ruta a la vista en la prueba: asi `scripts/verificar_rol_real.py` (ADR-093) reconoce que operacion prueba. */
    Http enviar(UUID quien, MockHttpServletRequestBuilder operacion, UUID clave, String cuerpo, String... permisos) {
        String[] con = permisos.length == 0 ? new String[] {"BILLETERA_OPERAR", "BILLETERA_VER"} : permisos;
        try {
            var pedido = operacion
                    .contentType("application/json")
                    .content(cuerpo)
                    .with(Sesiones.de(quien, "PARTICIPANTE", con));
            if (clave != null) {
                pedido = pedido.header("Idempotency-Key", clave.toString());
            }
            var r = mvc.perform(pedido).andReturn().getResponse();
            return new Http(r.getStatus(), r.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    Http pedir(UUID quien, String ruta) {
        return pedirComo(quien, "PARTICIPANTE", ruta, "BILLETERA_VER");
    }

    Http pedir(UUID quien, MockHttpServletRequestBuilder operacion) {
        return pedirComo(quien, "PARTICIPANTE", operacion, "BILLETERA_VER");
    }

    Http pedirComo(UUID quien, String rol, String ruta, String... permisos) {
        return pedirComo(quien, rol, get(ruta), permisos);
    }

    Http pedirComo(UUID quien, String rol, MockHttpServletRequestBuilder operacion, String... permisos) {
        try {
            var r = mvc.perform(operacion.with(Sesiones.de(quien, rol, permisos)))
                    .andReturn()
                    .getResponse();
            return new Http(r.getStatus(), r.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** disponible/retenido segun el LIBRO, no la cache. */
    String saldos(UUID cuenta) {
        var f = dslFixtura.fetchOne(
                """
                SELECT (SELECT COALESCE(SUM(CASE WHEN sentido='CREDITO' THEN monto ELSE -monto END),0)
                          FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id = ?) AS libro,
                       (SELECT COALESCE(SUM(monto),0) FROM nucleo_financiero.retencion_saldo
                         WHERE cuenta_billetera_id = ? AND estado = 'VIGENTE') AS retenido
                """,
                cuenta,
                cuenta);
        var libro = f.get("libro", BigDecimal.class);
        var retenido = f.get("retenido", BigDecimal.class);
        return libro.subtract(retenido).setScale(2) + "/" + retenido.setScale(2);
    }

    /** El asiento del mayor de una transaccion, linea por linea con codigos sin el sufijo de la corrida. */
    java.util.List<String> asientoDe(UUID transaccionId) {
        return dslFixtura
                .fetch(
                        """
                        SELECT left(c.codigo, 4) AS cuenta, c.tipo, m.debe, m.haber, m.moneda
                          FROM nucleo_financiero.transaccion_billetera t
                          JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = t.asiento_contable_id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE t.id = ? ORDER BY m.debe DESC, c.codigo
                        """,
                        transaccionId)
                .map(f -> f.get("tipo", String.class) + " debe=" + f.get("debe") + " haber=" + f.get("haber") + " "
                        + f.get("moneda", String.class).strip());
    }
}
