package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.EnlazarAsiento;
import bo.aportaya.erp.aplicacion.EnlazarAsiento.AsientoRegistrado;
import bo.aportaya.erp.aplicacion.EnlazarAsiento.Resultado;
import bo.aportaya.erp.infraestructura.EnlacesDeAsientoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-103 · Cada documento informa su hecho contable una vez y queda unido a su asiento (ADR-096). Con el rol del servicio.
 * El libro es un DOBLE declarado: el asiento lo escribe la fixtura, no el motor de nucleo-financiero.
 */
class CU103HechoContableTest extends EscenarioDeFactura {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static ObjectNode pacto(String archivo) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return (ObjectNode)
                JSON.readTree(Files.readString(raiz.resolve("contratos/pactos").resolve(archivo)));
    }

    private List<JsonNode> hechosDe(UUID origenId) throws IOException {
        List<JsonNode> hechos = new ArrayList<>();
        for (var fila : dslFixtura.fetch(
                "SELECT payload::text FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable' AND agregado_id = ?",
                origenId)) {
            hechos.add(JSON.readTree(fila.get(0, String.class)));
        }
        return hechos;
    }

    private UUID asientoDeEnsayo() {
        return fixtura.asientoBorrador(idDelPeriodo(1), aprobador.usuarioId());
    }

    private EnlazarAsiento enlazador() {
        return new EnlazarAsiento(new Datos(dsl), new EnlacesDeAsientoRepositorio(), "erp");
    }

    private Resultado avisar(AsientoRegistrado aviso) {
        return transaccion.execute(t -> enlazador().enlazar(aviso, aprobador));
    }

    @Test
    @DisplayName(
            "Dada una factura en BOB · Cuando se aprueba · Entonces informa un solo hecho contable, con su total, su moneda y sin cuentas")
    void facturaAprobada() throws IOException {
        var aprobada = aprobada(factura("1250.50", enPeriodo(1)));
        var sinAprobar = transaccion.execute(t -> facturaCU.registrar(factura("10.00", enPeriodo(1)), cargador));

        var pacto = pacto("erp-nucleo-financiero-hecho-contable.json");
        assertThat(hechosDe(aprobada.facturaId())).singleElement().satisfies(hecho -> {
            assertThat(hecho.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> pacto.get("ejemplo")
                    .fieldNames());
            assertThat(hecho.at("/conceptos/TOTAL").isTextual()).isTrue();
            assertThat(hecho.at("/conceptos/TOTAL").asText()).isEqualTo("1250.50");
            assertThat(hecho.path("moneda").asText()).isEqualTo("BOB");
            assertThat(hecho.path("fecha").asText()).isEqualTo(enPeriodo(1).toString());
            assertThat(pacto.at("/hechos/" + hecho.path("hecho").asText()).asText())
                    .isEqualTo(hecho.path("origenTipo").asText())
                    .isEqualTo("FACTURA_PROVEEDOR");
        });
        assertThat(hechosDe(sinAprobar.facturaId())).isEmpty();
    }

    private EntradaFactura conCuenta(UUID cuentaGasto) {
        var f = factura("75.00", enPeriodo(1));
        return new EntradaFactura(
                f.terceroId(),
                null,
                null,
                f.numeroFactura(),
                f.emision(),
                f.vencimiento(),
                f.monto(),
                f.moneda(),
                cuentaGasto,
                false);
    }

    @Test
    @DisplayName("cuadre: la cuenta de gasto elegida al cargar la factura llega al libro")
    void cuentaDeGasto() throws IOException {
        UUID cuenta = fixtura.cuenta("5.H." + anio, "EGRESO", "DEUDORA");
        var aprobada = aprobada(conCuenta(cuenta));
        assertThat(hechosDe(aprobada.facturaId())).singleElement().satisfies(hecho -> assertThat(
                        hecho.path("cuentaGastoId").asText())
                .isEqualTo(cuenta.toString()));
    }

    @Test
    @DisplayName("rechaza una cuenta de gasto que no existe, y lo dice")
    void cuentaQueNoExiste() {
        assertThatThrownBy(() -> transaccion.execute(t -> facturaCU.registrar(conCuenta(UUID.randomUUID()), cargador)))
                .hasMessage("Esa cuenta de gasto no existe.");
    }

    @Test
    @DisplayName("reintento: el mismo pago con la misma clave informa un solo hecho")
    void pagoRepetido() throws IOException {
        var factura = aprobada(factura("900.00", enPeriodo(1)));
        var pago = new EntradaPago(
                factura.facturaId(),
                new BigDecimal("400.00"),
                "BOB",
                "TRANSFERENCIA",
                comprobante(),
                UUID.randomUUID());
        transaccion.execute(t -> facturaCU.pagar(pago, tesoreria));
        transaccion.execute(t -> facturaCU.pagar(pago, tesoreria));

        UUID pagoId = dslFixtura
                .fetchOne("SELECT id FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ?", factura.facturaId())
                .get(0, UUID.class);
        assertThat(hechosDe(pagoId)).singleElement().satisfies(hecho -> {
            assertThat(hecho.path("hecho").asText()).isEqualTo("PAGO_REGISTRADO");
            assertThat(hecho.path("origenTipo").asText()).isEqualTo("PAGO_PROVEEDOR");
            assertThat(hecho.at("/conceptos/TOTAL").asText()).isEqualTo("400.00");
        });
    }

    @Test
    @DisplayName("rechaza: un pago que no entra no deja hecho contable")
    void pagoRechazado() {
        var factura = aprobada(factura("100.00", enPeriodo(1)));
        int antes = contar("SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable'");
        assertThatThrownBy(() -> transaccion.execute(t -> facturaCU.pagar(
                        new EntradaPago(
                                factura.facturaId(),
                                new BigDecimal("100.01"),
                                "BOB",
                                "TRANSFERENCIA",
                                comprobante(),
                                UUID.randomUUID()),
                        tesoreria)))
                .hasMessageContaining("excede");
        assertThat(contar("SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable'"))
                .isEqualTo(antes);
    }

    @Test
    @DisplayName("reintento: el aviso del libro repetido, o en otro mensaje, deja un solo enlace")
    void avisoRepetido() {
        UUID origen = UUID.randomUUID();
        UUID asiento = asientoDeEnsayo();
        var aviso = new AsientoRegistrado(UUID.randomUUID(), asiento, "FACTURA_PROVEEDOR", origen, "FACTURA_APROBADA");

        assertThat(avisar(aviso)).isEqualTo(Resultado.ENLAZADO);
        assertThat(avisar(aviso)).isEqualTo(Resultado.YA_ENLAZADO);
        assertThat(avisar(new AsientoRegistrado(UUID.randomUUID(), asiento, aviso.origenTipo(), origen, aviso.hecho())))
                .isEqualTo(Resultado.YA_ENLAZADO);
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.enlace_asiento_documento WHERE origen_id = ? AND asiento_contable_id = ?",
                        origen,
                        asiento))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza: dos asientos para el mismo hecho, y el enlace no se cambia ni se borra")
    void dosAsientosParaUnHecho() {
        UUID origen = UUID.randomUUID();
        UUID asiento = asientoDeEnsayo();
        avisar(new AsientoRegistrado(UUID.randomUUID(), asiento, "PAGO_PROVEEDOR", origen, "PAGO_REGISTRADO"));

        var otro = new AsientoRegistrado(
                UUID.randomUUID(), asientoDeEnsayo(), "PAGO_PROVEEDOR", origen, "PAGO_REGISTRADO");
        assertThatThrownBy(() -> avisar(otro)).hasMessageContaining("ya tiene el asiento");
        // El rechazo tampoco marca el mensaje: al reprocesarlo vuelve a decirlo.
        assertThatThrownBy(() -> avisar(otro)).hasMessageContaining("ya tiene el asiento");
        assertThat(rechazaLaBase("UPDATE erp.enlace_asiento_documento SET hecho = 'OTRO' WHERE origen_id = ?", origen))
                .contains("R-AUD-01");
        assertThat(rechazaLaBase("DELETE FROM erp.enlace_asiento_documento WHERE origen_id = ?", origen))
                .contains("R-AUD-01");
    }

    @Test
    @DisplayName("rechaza: el asiento de otro servicio no se enlaza")
    void deOtroServicio() {
        UUID origen = UUID.randomUUID();
        assertThat(avisar(new AsientoRegistrado(UUID.randomUUID(), UUID.randomUUID(), "BILLETERA", origen, "")))
                .isEqualTo(Resultado.DE_OTRO_SERVICIO);
        assertThat(contar("SELECT count(*)::int FROM erp.enlace_asiento_documento WHERE origen_id = ?", origen))
                .isZero();
    }
}
