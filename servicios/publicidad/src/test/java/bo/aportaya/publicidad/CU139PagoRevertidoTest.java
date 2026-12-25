package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras;
import bo.aportaya.publicidad.consumo.ConsumidorDeReversosKafka;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.infraestructura.MisComprasRepositorio;
import bo.aportaya.publicidad.infraestructura.SucursalesRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import bo.aportaya.publicidad.socios.aplicacion.VentasDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-139 · el pago de una compra se reversa (CU-14). El evento sale del pacto con nucleo; el rol de base es el real. */
class CU139PagoRevertidoTest extends BaseDeCompras {

    private static final ObjectMapper JSON = new ObjectMapper();

    private ConsumidorDeReversosKafka reversos;
    private VentasDelSocio ventas;
    private ConsultarMisCompras misCompras;

    @BeforeEach
    void prepararCaso() {
        var datos = new Datos(dsl);
        var tx = transaccion.getTransactionManager();
        reversos = new ConsumidorDeReversosKafka(
                datos,
                new bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio(),
                avisos(),
                tx,
                Reloj.delSistema());
        ventas = new VentasDelSocio(
                new TransaccionDeSocios(datos, tx), new RolesDelSocio(new VinculosDelSocioRepositorio()));
        misCompras = new ConsultarMisCompras(datos, new MisComprasRepositorio(), new SucursalesRepositorio(), tx);
    }

    private static String delPacto(String origenTipo, UUID origen) throws IOException {
        String archivo = "contratos/pactos/nucleo-financiero-publicidad-transaccion-reversada.json";
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        var ejemplo =
                (ObjectNode) JSON.readTree(Files.readString(p.resolve(archivo))).path("ejemplo");
        return ejemplo.put("origenTipo", origenTipo)
                .put("origenId", origen.toString())
                .toString();
    }

    private UUID retencionDe(Vista compra) {
        return dslFixtura
                .fetchOne("SELECT retencion_id FROM publicidad.compra_a_aliado WHERE id = ?", compra.compraId())
                .get(0, UUID.class);
    }

    private boolean llega(String evento) {
        return reversos.procesar(UUID.randomUUID(), UUID.randomUUID(), evento);
    }

    private Optional<OffsetDateTime> comoLaVeElNegocio() {
        return Optional.ofNullable(ventas.listar(socio, null, 10, null, contextoDe(representante))
                .items()
                .getFirst()
                .pagoRevertidoEn());
    }

    private Optional<OffsetDateTime> comoLaVeQuienCompro() {
        return misCompras
                .listar(10, null, contextoDe(comprador))
                .items()
                .getFirst()
                .pagoRevertidoEn();
    }

    @Test
    @DisplayName(
            "Dada una compra ya pagada al negocio · Cuando su pago se reversa · Entonces el negocio y quien compró la ven revertida, y el stock no vuelve")
    void revertida() throws Exception {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        confirmar(compra, UUID.randomUUID().toString(), representante);
        assertThat(estado(compra.compraId())).isEqualTo("PAGADA");
        assertThat(comoLaVeElNegocio()).isEmpty();
        int stock = stockReservado(oferta);

        assertThat(llega(delPacto("COMPRA_A_ALIADO", retencionDe(compra)))).isTrue();

        assertThat(comoLaVeElNegocio()).isPresent();
        assertThat(comoLaVeQuienCompro()).isEqualTo(comoLaVeElNegocio());
        assertThat(estado(compra.compraId())).as("la entrega ocurrio igual").isEqualTo("PAGADA");
        assertThat(stockReservado(oferta)).isEqualTo(stock);
        assertThat(hechosDe(compra.compraId()))
                .containsExactly("APARTADA", "ENTREGADA", "PAGO_ACREDITADO", "PAGO_REVERTIDO");
    }

    @Test
    @DisplayName("evento duplicado del reverso: el mismo no se procesa dos veces, y otro conserva la primera fecha")
    void repetido() throws Exception {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        confirmar(compra, UUID.randomUUID().toString(), representante);
        String evento = delPacto("COMPRA_A_ALIADO", retencionDe(compra));
        UUID id = UUID.randomUUID();
        assertThat(reversos.procesar(id, UUID.randomUUID(), evento)).isTrue();
        var primera = comoLaVeElNegocio();
        assertThat(reversos.procesar(id, UUID.randomUUID(), evento)).isFalse();
        assertThat(llega(evento)).isTrue();
        assertThat(comoLaVeElNegocio()).isEqualTo(primera);
        assertThat(hechosDe(compra.compraId())).containsOnlyOnce("PAGO_REVERTIDO");
    }

    @Test
    @DisplayName("compensa: el reverso que llega antes de conocerse el pago queda, y la compra igual termina pagada")
    void antesDelPago() throws Exception {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        nucleo.alPagar = Resultado.NO_DISPONIBLE;
        assertThatThrownBy(() -> confirmar(compra, UUID.randomUUID().toString(), representante))
                .isInstanceOf(RuntimeException.class);
        assertThat(estado(compra.compraId())).isEqualTo("ENTREGA_CONFIRMADA");
        llega(delPacto("COMPRA_A_ALIADO", retencionDe(compra)));

        nucleo.alPagar = Resultado.HECHO;
        confirmar(compra, UUID.randomUUID().toString(), representante);
        assertThat(estado(compra.compraId())).isEqualTo("PAGADA");
        assertThat(comoLaVeElNegocio()).isPresent();
        assertThat(hechosDe(compra.compraId()))
                .as("nadie recibe «cobraste» después de saber que se revirtió")
                .containsExactly("APARTADA", "ENTREGADA", "PAGO_REVERTIDO");
    }

    @Test
    @DisplayName("rechaza un reverso sin compra, que va a la cola muerta, e ignora el de otro origen")
    void ajenos() throws Exception {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        assertThat(llega(delPacto("OBLIGACION_APORTE", retencionDe(compra)))).isFalse();
        assertThat(comoLaVeElNegocio()).isEmpty();
        String desconocido = delPacto("COMPRA_A_ALIADO", UUID.randomUUID());
        assertThatThrownBy(() -> llega(desconocido)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> llega("{roto")).isInstanceOf(IllegalArgumentException.class);
    }
}
