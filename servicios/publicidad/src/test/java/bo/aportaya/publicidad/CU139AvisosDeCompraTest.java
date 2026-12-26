package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-139 · {@code publicidad.compra_actualizada}: que se avisa, a quien y cuantas veces. PostgreSQL real, con el rol real. */
class CU139AvisosDeCompraTest extends BaseDeCompras {

    private final String clave = UUID.randomUUID().toString();

    private static List<String> lista(JsonNode ids) {
        List<String> salida = new ArrayList<>();
        ids.forEach(n -> salida.add(n.asText()));
        return salida;
    }

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/publicidad-notificaciones-compra-actualizada.json";
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        return JSON.readTree(Files.readString(p.resolve(archivo)));
    }

    private void retomarTras(Duration tiempo) {
        adelanto = adelanto.plus(tiempo);
        cu139.retomar(500);
    }

    private UUID sinRespuesta() {
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00")).isInstanceOf(BilleteraNoDisponible.class);
        return idPorClave(clave);
    }

    @Test
    @DisplayName("evento duplicado, no: comprar, entregar y cobrar avisan una vez cada uno, aunque se repita todo")
    void unaVezCadaHecho() throws Exception {
        Vista compra = comprar(clave, oferta, "120.00");
        comprar(clave, oferta, "120.00");
        String entrega = UUID.randomUUID().toString();
        confirmar(compra, entrega, representante);
        confirmar(compra, entrega, representante);

        var avisos = avisosDe(compra.compraId());
        assertThat(hechosDe(compra.compraId())).containsExactly("APARTADA", "ENTREGADA", "PAGO_ACREDITADO");
        assertThat(avisos).allSatisfy(e -> {
            List<String> campos = new ArrayList<>();
            e.fieldNames().forEachRemaining(campos::add);
            List<String> delPacto = new ArrayList<>();
            pacto().path("campos").fieldNames().forEachRemaining(delPacto::add);
            assertThat(campos).as("lo que dice el pacto y nada más").containsExactlyInAnyOrderElementsOf(delPacto);
            assertThat(pacto().path("hechos").has(e.path("hecho").asText())).isTrue();
            assertThat(e.path("compradorId").asText()).isEqualTo(comprador.toString());
            assertThat(lista(e.path("destinatariosDelNegocio"))).containsExactly(representante.toString());
        });
    }

    @Test
    @DisplayName(
            "compensa: con una compra en confirmación, a la persona se le avisa una vez que no compre de nuevo, y después cómo terminó")
    void enConfirmacion() throws Exception {
        nucleo.apartaYSePierdeLaRespuesta = true;
        UUID compra = sinRespuesta();
        nucleo.consultaCaida = true;
        retomarTras(Duration.ofMinutes(3));
        assertThat(hechosDe(compra))
                .as("todavía no hace falta preocupar a nadie")
                .isEmpty();
        for (int i = 0; i < 6; i++) {
            retomarTras(Duration.ofMinutes(3));
        }
        assertThat(hechosDe(compra)).containsExactly("EN_CONFIRMACION");
        assertThat(cu139.trabadas()).as("y Operaciones la ve").isPositive();

        nucleo.consultaCaida = false;
        retomarTras(Duration.ofMinutes(3));
        assertThat(hechosDe(compra)).containsExactly("EN_CONFIRMACION", "APARTADA", "CONFIRMADA");
    }

    @Test
    @DisplayName("reintento de la consulta con un fallo inesperado: no se espacia, y la persona se entera a tiempo")
    void falloInesperado() throws Exception {
        nucleo.apartaYSePierdeLaRespuesta = true;
        UUID compra = sinRespuesta();
        nucleo.consultaInesperada = true;
        retomarTras(Duration.ofMinutes(3));
        retomarTras(Duration.ofSeconds(61));
        retomarTras(Duration.ofSeconds(61));
        assertThat(hechosDe(compra)).as("al tercer intento").containsExactly("EN_CONFIRMACION");
    }

    @Test
    @DisplayName("compensa: si no se apartó nada, a la persona se le avisa que no se le cobró")
    void noRealizada() throws Exception {
        nucleo.retenerSinContestar = true;
        UUID compra = sinRespuesta();
        nucleo.retenerSinContestar = false;
        retomarTras(Duration.ofMinutes(3));
        retomarTras(Duration.ofMinutes(3));
        assertThat(hechosDe(compra)).containsExactly("NO_REALIZADA");
    }

    @Test
    @DisplayName("compensa: cancelar y vencer avisan una vez, cada uno con lo que de verdad pasó")
    void canceladaYVencida() throws Exception {
        Vista cancelada = comprar(clave, oferta, "120.00");
        cu139.cancelar(cancelada.compraId(), UUID.randomUUID().toString(), contextoDe(comprador));
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), evento(cancelada));
        assertThat(hechosDe(cancelada.compraId())).containsExactly("APARTADA", "CANCELADA");

        Vista vencida = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), evento(vencida));
        consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), evento(vencida));
        assertThat(hechosDe(vencida.compraId())).containsExactly("APARTADA", "VENCIDA");
    }

    @Test
    @DisplayName("reintento de un pago que núcleo no permite: al negocio se le avisa una vez")
    void pagoRechazado() throws Exception {
        Vista compra = comprar(clave, oferta, "120.00");
        nucleo.alPagar = Resultado.RECHAZADA;
        assertThatThrownBy(() -> confirmar(compra, UUID.randomUUID().toString(), representante))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-10"));
        assertThatThrownBy(() -> confirmar(compra, UUID.randomUUID().toString(), representante))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-10"));
        assertThat(hechosDe(compra.compraId())).containsExactly("APARTADA", "ENTREGADA", "PAGO_RECHAZADO");
    }

    @Test
    @DisplayName(
            "rechaza avisar a quien solo atiende otra sucursal o ya no está en el negocio; al resto le llega, de a 20 por evento")
    void aQuienes() throws Exception {
        List<String> atienden = new ArrayList<>(List.of(representante.toString()));
        for (int i = 0; i < 20; i++) {
            atienden.add(vincular("VENTAS", "TODAS", "ACTIVO").toString());
        }
        vincular("VENTAS", "ELEGIDAS", "ACTIVO");
        vincular("VENTAS", "TODAS", "REVOCADO");

        var eventos = avisosDe(comprar(clave, oferta, "120.00").compraId());

        assertThat(eventos)
                .hasSize(2)
                .allMatch(e -> e.path("destinatariosDelNegocio").size() <= 20);
        assertThat(eventos.stream().flatMap(e -> lista(e.path("destinatariosDelNegocio")).stream()))
                .containsExactlyInAnyOrderElementsOf(atienden);
    }

    private UUID vincular(String rol, String alcance, String estado) {
        UUID usuario = fixtura.usuario();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial
                    (id, socio_comercial_id, usuario_id, estado, rol, alcance_sucursales, registrado_por, creado_en)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, ?, now())
                """,
                socio,
                usuario,
                estado,
                rol,
                alcance,
                usuario);
        return usuario;
    }
}
