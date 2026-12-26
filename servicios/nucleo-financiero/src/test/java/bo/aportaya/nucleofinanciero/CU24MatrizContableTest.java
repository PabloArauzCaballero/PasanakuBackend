package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Cada hecho que otro servicio propone al mayor, contra el plan de cuentas que se siembra y la configuracion que se
 * despliega. Las demas pruebas de consumo inventan sus cuentas: por eso ninguna vio que el ingreso por comisiones viajaba
 * con {@code 4.1}, un titulo que la base rechaza (R-CTB-02). Los eventos llevan la forma exacta que arma su productor.
 */
class CU24MatrizContableTest extends BaseDeMatrizContable {

    private static final List<Hecho> HECHOS = List.of(
            comision("tarifas.comision_devengada", "4.1.01"),
            comision("tarifas.comision_devengada (publicada antes, con el titulo)", "4.1"),
            // entregas: AsientoDeEntrega
            new Hecho(
                    "entregas.desembolso_acreditado",
                    "ENTREGA",
                    p("POZO_GRUPO", "100.00", "0.00") + "," + p("DESEMBOLSO_CONFIRMADO", "0.00", "100.00")),
            new Hecho(
                    "entregas.desembolso_acreditado (repone el fondo)",
                    "ENTREGA",
                    p("POZO_GRUPO", "100.00", "0.00") + "," + p("DESEMBOLSO_CONFIRMADO", "0.00", "90.00") + ","
                            + p("FONDO_DE_GARANTIA", "0.00", "10.00")),
            deduccion("AJUSTE_ACORDADO"),
            deduccion("APORTE_PROPIO_DEL_PERIODO"),
            deduccion("COMISION_PLATAFORMA"),
            deduccion("COSTO_TRANSFERENCIA"),
            deduccion("DEUDA_VENCIDA_PROPIA"),
            deduccion("RECARGO_MORA_PROPIO"),
            deduccion("RETENCION_IMPUESTO"),
            // garantia: AsientosDeLaCobertura, RecargoPorMora, CierreDelCiclo, AsientoDeDevolucionDelFondo
            new Hecho(
                    "garantia.cobertura_aplicada",
                    "COBERTURA",
                    p("FONDO_DEL_GRUPO", "50.00", "0.00") + "," + p("POZO_DEL_GRUPO", "0.00", "50.00") + ","
                            + p("CUENTA_POR_COBRAR_AL_MOROSO", "50.00", "0.00") + ","
                            + p("FONDO_DEL_GRUPO", "0.00", "50.00")),
            new Hecho(
                    "garantia.deuda_abonada",
                    "COBRO_CXC",
                    p("CAJA_CUSTODIA_POR_LIQUIDAR", "50.00", "0.00") + ","
                            + p("CUENTA_POR_COBRAR_AL_MOROSO", "0.00", "50.00")),
            new Hecho(
                    "garantia.recargo_aplicado",
                    "AJUSTE",
                    p("CUENTA_POR_COBRAR_AL_MOROSO", "3.00", "0.00") + "," + p("FONDO_DEL_GRUPO", "0.00", "3.00")),
            new Hecho(
                    "garantia.fondo_cerrado",
                    "AJUSTE",
                    p("FONDO_DEL_GRUPO", "5.00", "0.00") + "," + p("CUENTA_POR_COBRAR_AL_MOROSO", "0.00", "5.00")),
            new Hecho(
                    "garantia.fondo_devuelto",
                    "AJUSTE",
                    p("FONDO_DE_GARANTIA", "40.00", "0.00") + "," + p("SALDO_USUARIOS", "0.00", "40.00")));

    private static Hecho deduccion(String tipo) {
        return new Hecho(
                "entregas.desembolso_acreditado (" + tipo + ")",
                "ENTREGA",
                p("POZO_GRUPO", "100.00", "0.00") + "," + p("DESEMBOLSO_CONFIRMADO", "0.00", "93.00") + ","
                        + p("DEDUCCION_" + tipo, "0.00", "7.00"),
                true);
    }

    @Test
    @DisplayName("cuadre: todo asiento que propone otro servicio entra al mayor con el plan y la configuracion reales")
    void losHechosDeOtrosServicios() throws IOException {
        var consumo = consumoCon(configuracionReal());
        List<String> rechazados = new ArrayList<>();
        for (Hecho h : HECHOS) {
            String salida = transaccion.execute(t -> {
                t.setRollbackOnly();
                sembrarPlan();
                try {
                    var r = consumo.procesar(new EventoRecibido(
                            UUID.randomUUID(), h.evento().split(" ")[0], UUID.randomUUID(), carga(h)));
                    return r.resultado() + " " + lineas(r.asientoId().orElseThrow());
                } catch (RuntimeException e) {
                    return "RECHAZADO " + causa(e);
                }
            });
            System.out.println("MATRIZ | " + h.evento() + " | " + salida);
            if (h.pendiente()) {
                assertThat(salida).as(h.evento()).contains("no tiene codigo en el plan de cuentas");
            } else if (!salida.startsWith("REGISTRADO")) {
                rechazados.add(h.evento() + ": " + salida);
            }
        }
        assertThat(rechazados).isEmpty();
    }

    private static String causa(Throwable e) {
        Throwable raiz = e;
        while (raiz.getCause() != null) {
            raiz = raiz.getCause();
        }
        return raiz.getMessage().lines().findFirst().orElse("");
    }
}
