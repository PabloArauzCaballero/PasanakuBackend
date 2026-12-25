package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.ConsultarObligacionParaDeclaracion;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionParaDeclaracion.Obligacion;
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
    @DisplayName("rechaza contar mora donde no la hay: en el ultimo dia de gracia, pagada o reprogramada son cero dias")
    void ceroDiasSinMora() {
        UUID cuota = cuotasDelUno(grupoConPeriodoUnoGenerado(1)).get(0);
        assertThat(leida(cuota, GRACIA_1).diasMora()).isZero();
        vencer(el(GRACIA_1.plusDays(1)));

        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET estado = 'REPROGRAMADO' WHERE id = ?", cuota);
        assertThat(leida(cuota, GRACIA_1.plusDays(9)).diasMora()).isZero();
        pagada(cuota);
        assertThat(leida(cuota, GRACIA_1.plusDays(9)).diasMora()).isZero();
    }
}
