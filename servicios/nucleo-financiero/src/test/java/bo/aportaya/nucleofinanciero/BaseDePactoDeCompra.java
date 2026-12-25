package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * La mitad PRODUCTORA de {@code contratos/pactos/publicidad-nucleo-financiero.json}: repite cada peticion del archivo contra
 * este servicio entero, con el rol real, y exige la respuesta que el archivo dice. La consumidora es {@code
 * BilleteraPorHttpPactoContratoTest} (publicidad), que lee el MISMO archivo.
 */
abstract class BaseDePactoDeCompra extends BaseDeNegocioPorQr {

    private static final String PACTO = "contratos/pactos/publicidad-nucleo-financiero.json";

    protected final Map<String, String> valores = new HashMap<>();
    private final UUID publicacion = UUID.randomUUID();
    private final UUID servicio = UUID.randomUUID();

    @BeforeEach
    void marcadores() {
        valores.put("cuenta", billetera.toString());
        valores.put("socio", negocio.toString());
        valores.put("socioSinCuenta", UUID.randomUUID().toString());
        valores.put("publicacion", publicacion.toString());
        valores.put("vence", "2030-01-01T00:00:00Z");
        for (int i = 1; i <= 11; i++) {
            valores.put("clave" + i, UUID.randomUUID().toString());
            valores.put("compra" + i, UUID.randomUUID().toString());
        }
        valores.put("evidencia1", evidencia("60.00", "compra-1"));
        valores.put("evidenciaMala", evidencia("60.00", "compra-de-otra-cosa"));
        valores.put("evidencia5", evidencia("99999.00", "compra-5"));
    }

    private String evidencia(String monto, String claveDeCompra) {
        return identidad.ligada(
                "COMPRA",
                persona,
                UUID.randomUUID(),
                new LigaduraDeRetiro(
                                Proposito.COMPRA,
                                billetera,
                                DestinoDeConfirmacion.deCompra(publicacion, Optional.of(negocio)),
                                EscenarioDeRetiro.bob(monto),
                                claveDeCompra)
                        .huella());
    }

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

    private String resolver(String texto) {
        String r = texto;
        for (var v : valores.entrySet()) {
            r = r.replace("{" + v.getKey() + "}", v.getValue());
        }
        return r;
    }

    /** Repite la peticion del pacto y comprueba estado, codigo, campos, igualdades y capturas. */
    protected void cumple(String id) throws Exception {
        var i = interaccion(id);
        var peticion = i.path("peticion");
        var esperado = i.path("respuesta");
        var pedido = MockMvcRequestBuilders.request(
                HttpMethod.valueOf(peticion.path("metodo").asText()),
                resolver(peticion.path("ruta").asText()));
        if (peticion.has("clave")) {
            pedido.header("Idempotency-Key", resolver(peticion.path("clave").asText()));
        }
        if (peticion.has("cuerpo")) {
            pedido.contentType("application/json")
                    .content(resolver(peticion.path("cuerpo").toString()));
        }
        var r = "SERVICIO".equals(peticion.path("identidad").asText())
                ? pedirComo(servicio, "BACKOFFICE", pedido, "SERVICIO_PUBLICIDAD")
                : pedirComo(persona, "PARTICIPANTE", pedido, "BILLETERA_OPERAR", "BILLETERA_VER");

        System.out.println("PACTO | " + id + " -> " + r.estado());
        assertThat(r.estado())
                .as(id + ": " + r.crudo())
                .isEqualTo(esperado.path("estado").asInt());
        if (esperado.has("codigo")) {
            assertThat(r.codigo()).as(id).isEqualTo(esperado.path("codigo").asText());
        }
        for (var campo : esperado.path("campos")) {
            assertThat(r.json().path(campo.asText()).asText())
                    .as(id + ": " + campo.asText())
                    .isNotBlank();
        }
        for (var e : esperado.path("captura").properties()) {
            valores.put(e.getKey(), r.json().path(e.getValue().asText()).asText());
        }
        for (var e : esperado.path("igualA").properties()) {
            assertThat(r.json().path(e.getKey()).asText())
                    .as(id + ": " + e.getKey())
                    .isEqualTo(valores.get(e.getValue().asText()));
        }
    }
}
