package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.ConsultarObligacionParaDeclaracion;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionParaDeclaracion.Obligacion;
import bo.aportaya.aportes.infraestructura.CuotasDelRetiradoRepositorio;
import bo.aportaya.aportes.infraestructura.RecaudoDiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R1 sobre #1188 · los dias de mora que {@code garantia} lee para abrir un expediente, con la cuota pasada a mora por la
 * corrida diaria real y sin tocar {@code dias_mora} a mano: esa columna nace en cero y nadie la actualiza, y leida tal cual
 * decia «0 dias» de toda cuota vencida. PostgreSQL real, rol {@code svc_aportes}, datos sinteticos.
 */
class CU25DiasDeMoraQueLeeGarantiaTest extends BaseDeMoraAlAbrir {

    private Obligacion leida(UUID cuota, LocalDate dia) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            var ctx = ContextoSesion.de(
                    UUID.randomUUID(),
                    "SERVICIO_GARANTIA",
                    new Traza(UUID.randomUUID().toString()));
            return new ConsultarObligacionParaDeclaracion(new Datos(dsl), new RecaudoDiarioRepositorio(), el(dia))
                    .de(cuota, ctx)
                    .orElseThrow();
        });
    }

    @Test
    @DisplayName(
            "cuadre: la cuota que la corrida diaria paso a mora tiene un dia de mora, los mismos que lleva el aviso, "
                    + "y uno mas cada dia que pasa")
    void losDiasDelAvisoYLosQuePasan() {
        UUID cuota = cuotasDelUno(grupoConPeriodoUnoGenerado(1)).get(0);
        assertThat(vencer(el(GRACIA_1.plusDays(1)))).isEqualTo(1);
        int delAviso = contar(
                "SELECT (payload->>'diasMora')::int FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?",
                cuota);

        var primerDia = leida(cuota, GRACIA_1.plusDays(1));

        assertThat(primerDia.estado()).isEqualTo("EN_MORA");
        assertThat(primerDia.diasMora()).isEqualTo(1).isEqualTo(delAviso);
        assertThat(leida(cuota, GRACIA_1.plusDays(20)).diasMora()).isEqualTo(20);
    }

    @Test
    @DisplayName(
            "rechaza contar mora donde no la hay: en el ultimo dia de gracia o con la fecha corrida son cero dias, "
                    + "nunca negativos")
    void ceroDiasSinMora() {
        UUID cuota = cuotasDelUno(grupoConPeriodoUnoGenerado(1)).get(0);
        assertThat(leida(cuota, GRACIA_1).diasMora()).isZero();
        assertThat(leida(cuota, GRACIA_1.minusDays(3)).diasMora()).isZero();
        vencer(el(GRACIA_1.plusDays(1)));

        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET fecha_vencimiento = ?, fecha_fin_gracia = ? WHERE id = ?",
                LIMITE_2,
                GRACIA_2,
                cuota);
        var corrida = leida(cuota, GRACIA_1.plusDays(9));
        assertThat(corrida.diasMora()).isZero();
        assertThat(corrida.finDeGracia()).isEqualTo(GRACIA_2);
    }

    @Test
    @DisplayName("rechaza decir que se debe la cuota de quien se retiro: queda anulada con su saldo en la fila, y se "
            + "contesta cero y sin dias")
    void laAnuladaNoSeDebe() {
        UUID cuota = cuotasDelUno(grupoConPeriodoUnoGenerado(1)).get(0);
        vencer(el(GRACIA_1.plusDays(1)));
        assertThat(leida(cuota, GRACIA_1.plusDays(2)).saldoPendiente()).isEqualByComparingTo("500.00");

        assertThat(new CuotasDelRetiradoRepositorio().anular(dslFixtura, cuota)).isTrue();

        assertThat(contar("SELECT saldo_pendiente::int FROM aportes.obligacion_aporte WHERE id = ?", cuota))
                .as("la fila conserva el saldo")
                .isEqualTo(500);
        var anulada = leida(cuota, GRACIA_1.plusDays(9));
        assertThat(anulada.estado()).isEqualTo("ANULADO");
        assertThat(anulada.saldoPendiente()).isEqualByComparingTo("0.00");
        assertThat(anulada.diasMora()).isZero();
    }
}
