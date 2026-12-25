package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU102AltaDeTercero.EntradaOrden;
import bo.aportaya.erp.aplicacion.CU102AltaDeTercero.EntradaTercero;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaFactura;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp.Filtro;
import bo.aportaya.erp.aplicacion.FilasDeErp.Orden;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-102 · Lo que las pantallas de alta necesitan que el servidor diga. */
class CU102AltaYSaldoDeOrdenTest extends EscenarioDeAnulacion {

    @Test
    @DisplayName(
            "Dado un documento que ya es de un proveedor · Cuando se lo carga con otra razon social · Entonces no se"
                    + " crea otro y la respuesta dice cual es la registrada")
    void documentoYaRegistrado() {
        String documento = "DOC-" + UUID.randomUUID().toString().substring(0, 8);
        var primera = transaccion.execute(t ->
                terceroCU.darDeAlta(new EntradaTercero("PROVEEDOR", "Imprenta Sur", documento, null, null), cargador));
        var segunda = transaccion.execute(t -> terceroCU.darDeAlta(
                new EntradaTercero("PROVEEDOR", "Papelera Norte", documento, null, null), aprobador));

        assertThat(primera.yaExistia()).isFalse();
        assertThat(segunda.yaExistia()).isTrue();
        // La respuesta dice de quien es el documento: queda quien pregunto, sin el nombre ni el documento.
        var rastro = dslFixtura.fetch(
                "SELECT actor_usuario_id, accion, valor_nuevo FROM comun.bitacora_evento WHERE entidad = 'tercero_comercial' AND entidad_id = ?",
                primera.id());
        assertThat(rastro).singleElement().satisfies(r -> {
            assertThat(r.get(0, UUID.class)).isEqualTo(aprobador.usuarioId());
            assertThat(r.get(1, String.class)).isEqualTo("ACCESO_DATOS");
            assertThat(r.get(2)).isNull();
        });
        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThat(segunda.razonSocial()).isEqualTo("Imprenta Sur");
    }

    @Test
    @DisplayName("rechaza una orden con un numero que ya existe: AP-CU102-08")
    void ordenRepetida() {
        String numero = "OC-" + UUID.randomUUID().toString().substring(0, 8);
        orden(numero, "10.00");
        assertThatThrownBy(() -> orden(numero, "20.00"))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU102-08"));
    }

    @Test
    @DisplayName("Dada una orden aprobada con una factura vigente y otra anulada · Cuando Contabilidad mira la lista de"
            + " ordenes · Entonces ve cuanto queda por facturar y si la creo ella")
    void porFacturar() {
        UUID orden = orden("OC-" + UUID.randomUUID().toString().substring(0, 8), "300.00");
        transaccion.execute(t -> terceroCU.aprobarOrden(orden, aprobador));
        assertThat(enLista(orden, cargador).porFacturar().toString()).isEqualTo("300.00");

        contra(orden, "120.00");
        UUID mala = contra(orden, "50.00");
        assertThat(enLista(orden, cargador).porFacturar().toString()).isEqualTo("130.00");
        anular(Tipo.FACTURA, mala);

        assertThat(enLista(orden, cargador).porFacturar().toString()).isEqualTo("180.00");
        assertThat(enLista(orden, cargador).creadaPorLaSesion()).isTrue();
        assertThat(enLista(orden, aprobador).creadaPorLaSesion()).isFalse();
    }

    private UUID orden(String numero, String monto) {
        var entrada = new EntradaOrden(proveedor, null, numero, "Compra sintetica", new BigDecimal(monto), "BOB");
        return transaccion.execute(t -> terceroCU.crearOrden(entrada, cargador)).ordenId();
    }

    private UUID contra(UUID orden, String monto) {
        var b = factura(monto, enPeriodo(1));
        var entrada = new EntradaFactura(
                b.terceroId(),
                orden,
                b.centroCostoId(),
                b.numeroFactura(),
                b.emision(),
                b.vencimiento(),
                b.monto(),
                b.moneda(),
                null,
                false);
        return transaccion.execute(t -> facturaCU.registrar(entrada, cargador)).facturaId();
    }

    private Orden enLista(UUID orden, ContextoSesion quien) {
        return transaccion
                .execute(t ->
                        listadosCU.ordenes(new Filtro<>(List.of(), Optional.empty(), Optional.empty(), 100), quien))
                .items()
                .stream()
                .filter(o -> o.ordenCompraId().equals(orden))
                .findFirst()
                .orElseThrow();
    }
}
