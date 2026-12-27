package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * CU-30 · la cotizacion que nucleo-financiero pide al pagarle a un aliado, por la aplicacion ENTERA: controlador, guardia
 * de permisos, caso de uso y PostgreSQL con el rol {@code svc_tarifas} (con sus politicas de fila). Sin dobles: lo que
 * aca se rechaza es lo que en produccion dejaba la compra en PAGO_FALLIDO.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CU30CompraAAliadoRolRealTest extends BaseDeTarifas {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Propio de cada caso: las tablas del tarifario son compartidas con el resto de la suite. */
    private final String tarifarioCodigo = "TAR-" + UUID.randomUUID().toString().substring(0, 8);

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        ArranqueTest.configuracion(registro);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_tarifas");
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Respuesta(int estado, JsonNode cuerpo) {}

    /** 5 % sobre la compra, sin piso ni impuestos. El hecho COMPRA_A_ALIADO es el del catalogo. */
    private void conComision() {
        UUID tarifario = fixtura.tarifarioVigente(tarifarioCodigo);
        UUID redondeo = fixtura.politicaDeRedondeo(
                "CENT-" + UUID.randomUUID().toString().substring(0, 8), "0.01", "BANCARIO");
        fixtura.conceptoPorcentual(
                tarifario,
                hecho(),
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-COMPRA",
                "0.0500",
                "0.00",
                "1000.00",
                false,
                false);
        fixtura.activar(tarifario);
    }

    private UUID hecho() {
        var sembrado = dslFixtura.fetchOptional(
                "SELECT id FROM tarifas.catalogo_hecho_generador WHERE codigo = 'COMPRA_A_ALIADO'");
        return sembrado.map(f -> f.get("id", UUID.class)).orElseGet(() -> fixtura.hechoGenerador("COMPRA_A_ALIADO"));
    }

    private Respuesta cotizar(UUID retencion, String clave, String hecho) throws Exception {
        return cotizarComo(Sesiones.comoServicio("SERVICIO_PUBLICIDAD"), retencion, clave, hecho, "120.00");
    }

    private Respuesta cotizarComo(RequestPostProcessor quien, UUID retencion, String clave, String hecho, String monto)
            throws Exception {
        var r = mvc.perform(post("/comisiones/cotizaciones")
                        .with(quien)
                        .header("Idempotency-Key", clave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"codigoTarifario":"%s","hechoGenerador":"%s","referenciaTipo":"TRANSACCION_BILLETERA",
                                 "referenciaId":"%s","montoBase":{"monto":"%s","moneda":"BOB"}}
                                """
                                        .formatted(tarifarioCodigo, hecho, retencion, monto)))
                .andReturn()
                .getResponse();
        String cuerpo = r.getContentAsString();
        return new Respuesta(r.getStatus(), cuerpo.isBlank() ? JSON.createObjectNode() : JSON.readTree(cuerpo));
    }

    private int cotizaciones(UUID retencion) {
        return contar("SELECT count(*)::int FROM tarifas.cotizacion_comision WHERE referencia_id = ?", retencion);
    }

    @Test
    @DisplayName(
            "reintento: el servicio publicidad cotiza la compra y el reintento con la misma clave devuelve la misma")
    void cotizaYReintenta() throws Exception {
        conComision();
        UUID retencion = UUID.randomUUID();
        String clave = UUID.randomUUID().toString();

        var primera = cotizar(retencion, clave, "COMPRA_A_ALIADO");
        var segunda = cotizar(retencion, clave, "COMPRA_A_ALIADO");

        assertThat(primera.estado()).as("%s", primera.cuerpo()).isEqualTo(201);
        assertThat(primera.cuerpo().at("/montoTotal/monto").asText()).isEqualTo("6.00");
        // El filtro de idempotencia repite la respuesta original: mismo codigo y mismo cuerpo.
        assertThat(segunda).isEqualTo(primera);
        assertThat(cotizaciones(retencion)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una operación sin su concepto en el tarifario · Cuando se cotiza · Entonces se rechaza con AP-CU30-01 y no se dice que sea gratuita · Y no queda ninguna cotización")
    void sinConcepto() throws Exception {
        UUID tarifario = fixtura.tarifarioVigente(tarifarioCodigo);
        fixtura.activar(tarifario);
        UUID retencion = UUID.randomUUID();

        var r = cotizar(retencion, UUID.randomUUID().toString(), "COMPRA_A_ALIADO");

        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.cuerpo().path("codigo").asText()).isEqualTo("AP-CU30-01");
        assertThat(r.cuerpo().toString()).doesNotContainIgnoringCase("gratuita");
        assertThat(cotizaciones(retencion)).isZero();
    }

    @Test
    @DisplayName("rechaza: la clave de antes («comision-<id>») es 400 y otro hecho con esa identidad es 403")
    void rechazos() throws Exception {
        conComision();
        UUID retencion = UUID.randomUUID();

        assertThat(cotizar(retencion, "comision-" + retencion, "COMPRA_A_ALIADO")
                        .estado())
                .isEqualTo(400);
        assertThat(cotizar(retencion, UUID.randomUUID().toString(), "RETIRO_EJECUTADO")
                        .estado())
                .isEqualTo(403);
        assertThat(cotizaciones(retencion)).isZero();
    }

    @Test
    @DisplayName("concurrencia: ocho pedidos simultaneos con la misma clave dejan una sola cotizacion")
    void simultaneos() throws Exception {
        conComision();
        UUID retencion = UUID.randomUUID();
        String clave = UUID.randomUUID().toString();
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(8);
        var futuros = new ArrayList<Future<Respuesta>>();
        try {
            for (int i = 0; i < 8; i++) {
                Callable<Respuesta> pedido = () -> {
                    largada.await();
                    return cotizar(retencion, clave, "COMPRA_A_ALIADO");
                };
                futuros.add(hilos.submit(pedido));
            }
            largada.countDown();
            for (var f : futuros) {
                // 409: otra igual en proceso. Quien pregunta reintenta con la misma clave (CotizadorPorHttp).
                assertThat(f.get().estado()).isIn(201, 409);
            }
        } finally {
            hilos.shutdownNow();
        }
        assertThat(cotizaciones(retencion)).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: mientras cotiza, la reserva dura 30 segundos y no un día")
    void plazoDeLaReserva() throws Exception {
        conComision();
        UUID retencion = UUID.randomUUID();
        String clave = UUID.randomUUID().toString();
        int segundos;
        try (var ajena = ComoElServicio.dueno().getConnection();
                var hilo = Executors.newSingleThreadExecutor()) {
            ajena.setAutoCommit(false);
            ajena.createStatement().execute("LOCK TABLE tarifas.cotizacion_comision IN EXCLUSIVE MODE");
            var pedido = hilo.submit(() -> cotizar(retencion, clave, "COMPRA_A_ALIADO"));
            // La reserva se guarda antes de cotizar; el pedido queda esperando la tabla.
            String cuanto =
                    "SELECT COALESCE(max(extract(epoch FROM expira_en - registrada_en)), 0)::int FROM tarifas.respuesta_idempotente WHERE clave_idempotencia = ?";
            while ((segundos = contar(cuanto, clave)) == 0 && !pedido.isDone()) {
                Thread.onSpinWait();
            }
            ajena.rollback();
            assertThat(pedido.get().estado()).isEqualTo(201);
        }
        assertThat(segundos).isEqualTo(30);
    }

    @Test
    @DisplayName(
            "reintento con tarifas muerta a mitad de la cotización: en proceso dentro del plazo, y después la retoma sin cotizar dos veces")
    void muereAMitad() throws Exception {
        conComision();
        for (boolean yaCotizada : new boolean[] {false, true}) {
            UUID retencion = UUID.randomUUID();
            String clave = UUID.randomUUID().toString();
            var original = cotizar(retencion, clave, "COMPRA_A_ALIADO");
            // Lo que deja un proceso que muere: la reserva sin respuesta, y la cotizacion guardada o no.
            dslFixtura.execute(
                    "UPDATE tarifas.respuesta_idempotente SET codigo_http = 202, cuerpo_respuesta = '{}', registrada_en = now(), expira_en = now() + interval '30 seconds' WHERE clave_idempotencia = ?",
                    clave);
            if (!yaCotizada) {
                dslFixtura.execute("DELETE FROM tarifas.cotizacion_comision WHERE referencia_id = ?", retencion);
            }
            var enPlazo = cotizar(retencion, clave, "COMPRA_A_ALIADO");
            assertThat(enPlazo.estado()).isEqualTo(409);
            assertThat(enPlazo.cuerpo().path("codigo").asText()).isEqualTo("AP-CU00-02");

            dslFixtura.execute(
                    "UPDATE tarifas.respuesta_idempotente SET registrada_en = now() - interval '31 seconds', expira_en = now() - interval '1 second' WHERE clave_idempotencia = ?",
                    clave);
            var retomada = cotizar(retencion, clave, "COMPRA_A_ALIADO");
            assertThat(retomada.estado()).as("%s", retomada.cuerpo()).isBetween(200, 201);
            assertThat(retomada.cuerpo().at("/montoTotal"))
                    .isEqualTo(original.cuerpo().at("/montoTotal"));
            assertThat(cotizaciones(retencion)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "rechaza · R-TAR-23: con la misma referencia y la misma clave, otra cuenta recibe SU precio y no traba ni cambia el del servicio")
    void otraCuentaConLaMismaClave() throws Exception {
        conComision();
        UUID retencion = UUID.randomUUID();
        String clave = UUID.randomUUID().toString();

        var plantada = cotizarComo(
                Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_OPERAR"), retencion, clave, "COMPRA_A_ALIADO", "1.00");
        var legitima = cotizar(retencion, clave, "COMPRA_A_ALIADO");

        assertThat(plantada.estado()).as("%s", plantada.cuerpo()).isEqualTo(201);
        assertThat(legitima.estado()).as("%s", legitima.cuerpo()).isEqualTo(201);
        assertThat(legitima.cuerpo().at("/montoTotal/monto").asText()).isEqualTo("6.00");
        assertThat(legitima.cuerpo().at("/montoBase/monto").asText()).isEqualTo("120.00");
        assertThat(legitima.cuerpo().path("cotizacionId"))
                .isNotEqualTo(plantada.cuerpo().path("cotizacionId"));
        assertThat(cotizaciones(retencion)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "rechaza · la misma cuenta que repite la clave con otro importe recibe 409, nunca el precio del anterior")
    void mismaCuentaOtroImporte() throws Exception {
        conComision();
        UUID retencion = UUID.randomUUID();
        String clave = UUID.randomUUID().toString();
        var servicio = Sesiones.comoServicio("SERVICIO_PUBLICIDAD");

        assertThat(cotizarComo(servicio, retencion, clave, "COMPRA_A_ALIADO", "1.00")
                        .estado())
                .isEqualTo(201);
        var otra = cotizarComo(servicio, retencion, clave, "COMPRA_A_ALIADO", "120.00");

        assertThat(otra.estado()).isEqualTo(409);
        assertThat(otra.cuerpo().path("codigo").asText()).isEqualTo("AP-CU00-01");
    }
}
