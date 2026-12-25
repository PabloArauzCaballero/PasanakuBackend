package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D34 · el evento {@code aportes.aporte_cobrado} de un RECARGO_MORA dice si el fondo del grupo alcanzo a cubrir la cuota de
 * origen ({@code fondoNoAlcanzo}); {@code nucleo-financiero} decide con eso si el recargo va al fondo o a quien espero.
 */
class CU21FondoNoAlcanzoTest extends BaseDeAportes {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private void pagar(UUID obligacionId, String monto, String clave, UUID usuario) {
        transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        clave,
                        obligacionId,
                        Dinero.de(monto, Moneda.BOB),
                        Dinero.de("0.00", Moneda.BOB),
                        "BILLETERA_MOVIL",
                        "ref-" + clave,
                        Optional.empty(),
                        true,
                        Optional.empty()),
                contextoDe(usuario)));
    }

    private String fondoNoAlcanzoEnElEvento(UUID recargoId) {
        return dslFixtura
                .fetchOne(
                        "SELECT payload->>'fondoNoAlcanzo' FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                        recargoId)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "cuadre: D34 · el recargo de una cuota que el fondo NO cubrio sale con fondoNoAlcanzo=true: es de quien espero")
    void elRecargoDeUnaCuotaSinCubrirVaAQuienEspero() {
        var usuario = fixtura.usuario();
        var vencida = fixtura.obligacion(usuario, "500.00", -10);
        fixtura.politicaDeMora(vencida.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");
        UUID recargoId = transaccion
                .execute(t -> cobroCU.generarRecargos(contextoDe(usuario)))
                .obligacionesDeRecargo()
                .get(0);

        pagar(recargoId, "15.00", "cob-fondo-no-alcanzo", usuario);

        assertThat(fondoNoAlcanzoEnElEvento(recargoId)).isEqualTo("true");
    }

    @Test
    @DisplayName(
            "cuadre: D34 · el recargo de una cuota que el fondo cubrio entera sale con fondoNoAlcanzo=false: es del fondo del grupo")
    void elRecargoDeUnaCuotaCubiertaVaAlFondo() {
        var usuario = fixtura.usuario();
        var vencida = fixtura.obligacion(usuario, "500.00", -10);
        fixtura.politicaDeMora(vencida.grupoId(), 0, "PORCENTUAL", "3.00", "100.00");
        UUID recargoId = transaccion
                .execute(t -> cobroCU.generarRecargos(contextoDe(usuario)))
                .obligacionesDeRecargo()
                .get(0);
        // El fondo cubrio la cuota entera DESPUES de generado el recargo (el moroso se la debe al fondo).
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_cubierto_garantia = monto_esperado WHERE id = ?",
                vencida.id());

        pagar(recargoId, "15.00", "cob-fondo-si-alcanzo", usuario);

        assertThat(fondoNoAlcanzoEnElEvento(recargoId)).isEqualTo("false");
    }

    @Test
    @DisplayName("cuadre: D34 · un aporte comun no lleva fondoNoAlcanzo: el campo es solo de un recargo")
    void unAporteComunNoLoLleva() {
        var usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "500.00", 10);

        pagar(obligacion.id(), "500.00", "cob-aporte-sin-campo", usuario);

        assertThat(fondoNoAlcanzoEnElEvento(obligacion.id())).isNull();
    }
}
