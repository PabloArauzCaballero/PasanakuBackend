package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * La mitad CONSUMIDORA del pacto {@code contratos/pactos/nucleo-financiero-tarifas-pago-por-qr-y-retiro.json} para lo que pide
 * una PERSONA: el pago por QR en un local y el retiro con costo, por HTTP y con el rol real. {@link OtrosServicios}
 * contesta el ejemplo del pacto y rechaza lo que rechaza la {@code tarifas} real; que ella atiende exactamente estas
 * peticiones lo prueba {@code CotizarPagoPorQrYRetiroPactoWebTest}.
 */
@TestPropertySource(properties = "aportaya.qr.comision-en-el-local=TARIFARIO")
class CU12PactoTarifasTest extends BaseDeNegocioPorQr {

    private static final String PACTO = "contratos/pactos/nucleo-financiero-tarifas-pago-por-qr-y-retiro.json";

    private static JsonNode interaccion(String id) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        for (JsonNode i : JSON.readTree(Files.readString(p.resolve(PACTO))).path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene " + id);
    }

    /** Tarifas contesta el ejemplo del pacto, y acepta la cotizacion que ese ejemplo nombra. */
    private JsonNode contestaElEjemplo(String id) throws IOException {
        var ejemplo = (ObjectNode) interaccion(id).at("/respuesta/ejemplo").deepCopy();
        ejemplo.put("validaHasta", "2030-01-01T00:00:00Z"); // el reloj del servicio es el real
        otros.contesta(OtrosServicios.COTIZACIONES, 201, ejemplo.toString());
        otros.contesta(
                OtrosServicios.COTIZACIONES + "/" + ejemplo.path("cotizacionId").asText() + "/aceptacion",
                200,
                "{\"aceptada\":true}");
        return ejemplo;
    }

    /** Tarifas contesta a la aceptacion lo que dice el pacto. */
    private void contestaLaAceptacion(String id) throws IOException {
        var i = interaccion(id);
        var r = i.path("respuesta");
        otros.contesta(
                i.at("/peticion/ruta").asText(),
                r.path("estado").asInt(),
                r.has("ejemplo")
                        ? r.path("ejemplo").toString()
                        : "{\"codigo\":\"" + r.path("codigo").asText() + "\",\"mensaje\":\"del pacto\"}");
    }

    /** Lo enviado es el cuerpo del pacto, salvo el identificador de cada caso. */
    private void enviadoComoElPacto(String id) throws IOException {
        assertThat(otros.cotizaciones).isNotEmpty();
        for (var enviada : otros.cotizaciones) {
            var cuerpo = (ObjectNode) JSON.readTree(enviada.cuerpo());
            var esperado = (ObjectNode) interaccion(id).at("/peticion/cuerpo").deepCopy();
            esperado.set("referenciaId", cuerpo.path("referenciaId"));
            assertThat(cuerpo).isEqualTo(esperado);
        }
        assertThat(otros.cotizaciones)
                .extracting(OtrosServicios.Cotizacion::clave)
                .containsOnly(otros.cotizaciones.get(0).clave());
    }

    @Test
    @DisplayName("reintento · pacto del pago por QR: cotiza con clave UUID, y el reintento manda la misma")
    void pagoPorQr() throws Exception {
        contestaElEjemplo("pago-por-qr");
        String contenido = qr("120.00");
        UUID clave = UUID.randomUUID();

        var pagado = pagar(persona, billetera, contenido, "120.00", clave);
        var otraVez = pagar(persona, billetera, contenido, "120.00", clave);

        assertThat(pagado.estado()).as(pagado.crudo()).isEqualTo(201);
        assertThat(otraVez.json().path("transaccionId")).isEqualTo(pagado.json().path("transaccionId"));
        enviadoComoElPacto("pago-por-qr");
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("114.00/0.00");
        assertThat(saldos(billetera)).isEqualTo("880.00/0.00");
    }

    private Http cotizar(String operacion, String monto, UUID clave) {
        var vista = enviar(
                persona,
                "/billetera/cotizaciones",
                clave,
                """
                {"operacion":"%s","cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"}}"""
                        .formatted(operacion, billetera, monto));
        assertThat(vista.estado()).as(vista.crudo()).isEqualTo(200);
        return vista;
    }

    private Http retirarConElPrecioVisto() {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        var vista = cotizar("RETIRO", "100.00", clave);

        return enviar(
                persona,
                "/billetera/retiros",
                clave,
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"100.00","moneda":"BOB"},"instrumentoDestinoId":"%s",
                 "cotizacionId":"%s","evidenciaMfa":"%s"}"""
                        .formatted(
                                billetera,
                                destino,
                                vista.json().path("cotizacionId").asText(),
                                evidencia(destino, "100.00", clave)));
    }

    @Test
    @DisplayName(
            "reintento · pacto del retiro con costo: el precio que se mostro es el que se cobra, y las dos veces se cotiza con la misma clave")
    void retiroConCosto() throws Exception {
        var ejemplo = contestaElEjemplo("retiro-con-costo");
        var retiro = retirarConElPrecioVisto();

        assertThat(retiro.estado()).as(retiro.crudo()).isEqualTo(201);
        assertThat(retiro.json().at("/costoRetiro/monto")).isEqualTo(ejemplo.at("/montoTotal/monto"));
        assertThat(retiro.json().at("/montoNeto/monto").asText()).isEqualTo("97.00");
        enviadoComoElPacto("retiro-con-costo");
        assertThat(otros.cotizaciones).hasSize(2);
        assertThat(otros.pedidos).anyMatch(p -> p.endsWith("/aceptacion"));
    }

    @Test
    @DisplayName(
            "concurrencia · seis envios del mismo pago: tarifas dice «en proceso» a los que llegan juntos y todos reciben el mismo comprobante")
    void simultaneos() throws Exception {
        contestaElEjemplo("pago-por-qr");
        otros.tarda(OtrosServicios.COTIZACIONES, 60);
        String contenido = qr(null);
        UUID clave = UUID.randomUUID();
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 6; i++) {
            tareas.add(() -> pagar(persona, billetera, contenido, "120.00", clave));
        }
        var comprobantes = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var f : hilos.invokeAll(tareas)) {
                assertThat(f.get().estado()).as(f.get().crudo()).isEqualTo(201);
                comprobantes.add(f.get().json().path("transaccionId").asText());
            }
        }

        assertThat(comprobantes).containsOnly(comprobantes.get(0));
        assertThat(pagosDe(persona)).isEqualTo(1);
        long preguntas = otros.pedidos.stream()
                .filter(p -> p.endsWith(OtrosServicios.COTIZACIONES))
                .count();
        assertThat(preguntas).as("hubo al menos un 409").isGreaterThan(otros.cotizaciones.size());
    }

    @Test
    @DisplayName(
            "reintento · si tarifas falla y otro envio ya pago, devuelve su comprobante; si nadie pago, no afirma que no se cobro")
    void anteLaDudaNoMiente() throws Exception {
        contestaElEjemplo("pago-por-qr");
        String contenido = qr(null);
        otros.contesta(OtrosServicios.COTIZACIONES, 500, "{}");

        var duda = pagar(persona, billetera, contenido, "120.00", UUID.randomUUID());

        assertThat(duda.codigo()).isEqualTo("AP-CU12-14");
        assertThat(duda.json().path("mensaje").asText())
                .doesNotContainIgnoringCase("no se te cobro")
                .contains("mismo comprobante");
        assertThat(pagosDe(persona)).isZero();
    }

    @Test
    @DisplayName("cuadre · pacto de la recarga: cotiza ORDEN_RECARGA y muestra el costo que tarifas contesto")
    void recarga() throws Exception {
        var ejemplo = contestaElEjemplo("recarga-con-costo");

        var vista = cotizar("RECARGA", "200.00", UUID.randomUUID());

        assertThat(vista.json().at("/costoTotal/monto")).isEqualTo(ejemplo.at("/montoTotal/monto"));
        enviadoComoElPacto("recarga-con-costo");
    }

    @Test
    @DisplayName("reintento · el precio que ya estaba aceptado no frena el retiro")
    void aceptadaOtraVez() throws Exception {
        contestaElEjemplo("retiro-con-costo");
        contestaLaAceptacion("aceptar-otra-vez");

        var retiro = retirarConElPrecioVisto();

        assertThat(retiro.estado()).as(retiro.crudo()).isEqualTo(201);
    }

    @Test
    @DisplayName(
            "rechaza · si tarifas no acepta la cotizacion porque es de otra cuenta, no se retira nada (AP-CU11-11)")
    void aceptarLaAjena() throws Exception {
        contestaElEjemplo("retiro-con-costo");
        contestaLaAceptacion("aceptar-la-de-otra-cuenta");

        assertThat(retirarConElPrecioVisto().codigo()).isEqualTo("AP-CU11-11");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }
}
