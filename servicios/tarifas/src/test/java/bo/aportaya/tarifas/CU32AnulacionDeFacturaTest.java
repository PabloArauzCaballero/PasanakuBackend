package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.aplicacion.CU32AnularFactura;
import bo.aportaya.tarifas.aplicacion.CU32AnularFactura.Pedido;
import bo.aportaya.tarifas.dominio.PedidoDeAnulacion;
import bo.aportaya.tarifas.infraestructura.PedidoDeAnulacionRepositorio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-32 · anular una factura entre dos personas, con el rol real del servicio. Valores sinteticos. */
class CU32AnulacionDeFacturaTest extends BaseDeTarifas {

    private static final String MOTIVO = "Se emitio con datos equivocados";

    private final CU32AnularFactura anular = caso(true);
    private final ContextoSesion una = persona();
    private final ContextoSesion otra = persona();

    private static CU32AnularFactura caso(boolean habilitada) {
        return new CU32AnularFactura(
                new Datos(dsl), new PedidoDeAnulacionRepositorio(), Reloj.delSistema(), habilitada);
    }

    private static ContextoSesion persona() {
        return ContextoSesion.de(
                UUID.randomUUID(), "CONTABILIDAD", new Traza(UUID.randomUUID().toString()));
    }

    private static <T> T enTransaccion(Supplier<T> accion) {
        return transaccion.execute(t -> accion.get());
    }

    private static String codigoDe(ThrowingCallable accion) {
        ErrorDeNegocio e = catchThrowableOfType(ErrorDeNegocio.class, accion);
        return e == null ? "sin rechazo" : e.codigo().valor();
    }

    /** Una factura sintetica en ese estado, con su devengo cobrado. */
    private Pedido facturaEn(String estado) {
        String corto = UUID.randomUUID().toString().substring(0, 8);
        UUID tarifario = fixtura.tarifarioVigente("TAR-" + corto);
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                fixtura.hechoGenerador("ENTREGA-" + corto),
                fixtura.politicaDeRedondeo("CENT-" + corto, "0.01", "BANCARIO"),
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                null,
                null,
                false,
                false);
        fixtura.activar(tarifario);
        UUID usuario = fixtura.usuario();
        UUID devengo = facturacion.devengoCobrado(concepto, tarifario, usuario, "30.00", "2026-08");
        UUID factura =
                facturacion.factura(devengo, usuario, facturacion.datosDeFacturacion(usuario), "30.00", estado, null);
        long numero = dslFixtura
                .fetchOne("SELECT numero_factura FROM tarifas.factura_electronica WHERE id = ?", factura)
                .get(0, Long.class);
        return new Pedido(numero, 0, 1, MOTIVO);
    }

    private PedidoDeAnulacion pedir(Pedido p, UUID clave, ContextoSesion quien) {
        return enTransaccion(() -> anular.pedir(p, clave, quien));
    }

    private PedidoDeAnulacion aprobar(UUID id, ContextoSesion quien) {
        return enTransaccion(() -> anular.aprobar(id, quien));
    }

    private String estadoDeLaFactura(PedidoDeAnulacion p) {
        return dslFixtura
                .fetchOne(
                        "SELECT estado_fiscal FROM tarifas.factura_electronica WHERE id = ?",
                        p.factura().id())
                .get(0, String.class);
    }

    @Test
    @DisplayName("Dada una factura validada · Cuando una persona pide anularla y otra lo aprueba · Entonces el pedido "
            + "queda APROBADA con las dos firmas y la factura sigue VALIDADA")
    void dosPersonas() {
        var pedido = pedir(facturaEn("VALIDADA"), UUID.randomUUID(), una);
        var aprobado = aprobar(pedido.id(), otra);

        assertThat(aprobado.estado()).isEqualTo("APROBADA");
        assertThat(aprobado.pedidaPor()).isEqualTo(una.usuarioId());
        assertThat(aprobado.resueltaPor()).contains(otra.usuarioId());
        assertThat(estadoDeLaFactura(aprobado)).isEqualTo("VALIDADA");
    }

    @Test
    @DisplayName(
            "Dada la anulación apagada · Cuando alguien pide anular · Entonces se rechaza con AP-CU32-07 y no queda nada")
    void apagada() {
        var factura = facturaEn("VALIDADA");
        var apagado = caso(false);

        assertThat(codigoDe(() -> enTransaccion(() -> apagado.pedir(factura, UUID.randomUUID(), una))))
                .isEqualTo("AP-CU32-07");
        assertThat(codigoDe(() -> enTransaccion(() -> apagado.aprobar(UUID.randomUUID(), otra))))
                .isEqualTo("AP-CU32-07");
        assertThat(codigoDe(() -> enTransaccion(() -> apagado.rechazar(UUID.randomUUID(), MOTIVO, otra))))
                .isEqualTo("AP-CU32-07");
    }

    @Test
    @DisplayName("rechaza pedir sobre una factura sin validar, una que no existe o una con un pedido vivo")
    void noAnulable() {
        var pendiente = facturaEn("PENDIENTE");
        var validada = facturaEn("VALIDADA");
        pedir(validada, UUID.randomUUID(), una);

        assertThat(codigoDe(() -> pedir(pendiente, UUID.randomUUID(), una))).isEqualTo("AP-CU32-08");
        assertThat(codigoDe(() -> pedir(new Pedido(1, 0, 1, MOTIVO), UUID.randomUUID(), una)))
                .isEqualTo("AP-CU32-08");
        assertThat(codigoDe(() -> pedir(validada, UUID.randomUUID(), otra))).isEqualTo("AP-CU32-09");
    }

    @Test
    @DisplayName("rechaza que la resuelva quien la pidió; rechazada por otra persona, se puede pedir de nuevo")
    void rechazaRTAR33() {
        var factura = facturaEn("VALIDADA");
        var pedido = pedir(factura, UUID.randomUUID(), una);

        assertThat(codigoDe(() -> aprobar(pedido.id(), una))).isEqualTo("AP-CU32-10");
        assertThat(rechazaLaBase(
                        """
                        UPDATE tarifas.pedido_anulacion_factura
                           SET estado = 'APROBADA', resuelta_por = pedida_por, resuelta_en = now() WHERE id = ?
                        """,
                        pedido.id()))
                .contains("ck_pedido_anulacion_dos_personas");

        var rechazado = enTransaccion(() -> anular.rechazar(pedido.id(), "No corresponde anular", otra));
        assertThat(rechazado.estado()).isEqualTo("RECHAZADA");
        assertThat(codigoDe(() -> aprobar(pedido.id(), otra))).isEqualTo("AP-CU32-11");
        assertThat(rechazaLaBase("DELETE FROM tarifas.pedido_anulacion_factura WHERE id = ?", pedido.id()))
                .contains("R-TAR-33");
        assertThat(pedir(factura, UUID.randomUUID(), una).estado()).isEqualTo("PEDIDA");
    }

    @Test
    @DisplayName("reintento del pedido y de la firma no duplica; la misma clave con otro motivo se rechaza")
    void reintento() {
        var factura = facturaEn("VALIDADA");
        UUID clave = UUID.randomUUID();
        var primero = pedir(factura, clave, una);

        assertThat(pedir(factura, clave, una).id()).isEqualTo(primero.id());
        var distinto = new Pedido(factura.numeroFactura(), 0, 1, "Otro motivo distinto");
        assertThat(codigoDe(() -> pedir(distinto, clave, una))).isEqualTo("AP-CU32-12");

        var firmado = aprobar(primero.id(), otra);
        assertThat(aprobar(primero.id(), otra).resueltaEn()).isEqualTo(firmado.resueltaEn());
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.pedido_anulacion_factura WHERE factura_id = ?",
                        primero.factura().id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza mostrar como propio el pedido de otra persona: la lista dice quién lo pidió sin datos del titular")
    void reintentoDeLaLista() {
        var pedido = pedir(facturaEn("VALIDADA"), UUID.randomUUID(), una);

        var ajena = enTransaccion(() -> anular.panorama(otra));

        assertThat(ajena.habilitada()).isTrue();
        assertThat(ajena.pedidos())
                .filteredOn(p -> p.id().equals(pedido.id()))
                .singleElement()
                .satisfies(p -> assertThat(p.laPidio(otra.usuarioId())).isFalse());
    }

    @Test
    @DisplayName("concurrencia: dos personas aprueban a la vez y queda una sola firma")
    void concurrencia() {
        var pedido = pedir(facturaEn("VALIDADA"), UUID.randomUUID(), una);
        var tercera = persona();

        var resultados = List.of(otra, tercera).stream()
                .map(quien -> CompletableFuture.supplyAsync(() -> codigoDe(() -> aprobar(pedido.id(), quien))))
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .toList();

        assertThat(resultados).containsExactlyInAnyOrder("sin rechazo", "AP-CU32-11");
    }
}
