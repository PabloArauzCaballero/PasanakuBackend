package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.trabajos.MedidorDeCorreccionesSinConfirmar;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-114 · cuando una factura se puede corregir, y la medida de las correcciones que erp no confirma. */
class CU114CondicionesDeCorreccionTest extends BaseDeCorreccionDeFactura {

    @Test
    @DisplayName(
            "Dada una factura con comprobante fiscal · Cuando se pide corregirla · Entonces se rechaza y la resuelve Contabilidad")
    void conComprobanteFiscal() {
        consumir(ENERO, "10", "BOB");
        UUID comprobante = fixtura.facturaElectronica(operaciones.usuarioId(), "10.00");
        UUID factura = comoServicio(() -> liquidacionCU.liquidar(
                        new CU114LiquidarPublicidad.Entrada(cuentaId, ENERO.toString(), comprobante, null),
                        operaciones))
                .facturaPublicidadId();
        cuentaAbierta(factura, UUID.randomUUID());

        assertThatThrownBy(() -> comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide)))
                .hasMessageContaining("comprobante fiscal");
    }

    @Test
    @DisplayName(
            "Dada una factura cobrada · Cuando erp avisa que se anuló el cobro · Entonces se puede volver a pedir su corrección")
    void sinCobrosDeNuevo() {
        consumir(ENERO, "10", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        UUID cuenta = UUID.randomUUID();
        aviso(factura, cuenta, true);
        assertThatThrownBy(() -> comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide)))
                .hasMessageContaining("ya tiene cobros");

        comoServicio(() -> {
            cobros.procesar(
                    "aportaya.erp.cuenta_de_publicidad_sin_cobros",
                    UUID.randomUUID().toString(),
                    "{\"cuentaPorCobrarId\":\"%s\",\"facturaPublicidadId\":\"%s\"}".formatted(cuenta, factura));
            return null;
        });

        assertThat(comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide))
                        .estado())
                .isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName(
            "Dada una corrección aprobada que erp no confirma · Cuando la mide un proceso recién arrancado · Entonces informa la corrección sin confirmar")
    void medidaSinConfirmar() {
        consumir(ENERO, "10", "BOB");
        UUID factura = liquidar(ENERO).facturaPublicidadId();
        cuentaAbierta(factura, UUID.randomUUID());
        var nota = comoServicio(() -> correccion.solicitar(factura, MOTIVO, quienPide));
        comoServicio(() -> correccion.resolver(nota.id(), true, quienAprueba));
        var metricas = new SimpleMeterRegistry();

        var medidor = new MedidorDeCorreccionesSinConfirmar(consulta, metricas, -1);
        comoServicio(() -> {
            medidor.medir();
            return null;
        });

        assertThat(metricas.get("aportaya.publicidad.correcciones.sin_confirmar")
                        .gauge()
                        .value())
                .isGreaterThanOrEqualTo(1);
    }
}
