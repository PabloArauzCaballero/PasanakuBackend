package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S1.M9 · el recargo por mora YA NO nace en {@code aportes}: ninguna corrida de la mora crea una obligacion
 * {@code RECARGO_MORA}; lo aplica {@code garantia} (modelo A) al recibir {@code aportes.cuota_en_mora}. Lo que si hace
 * {@code aportes} es avisar con {@code finDeGracia}, para que el recargo y la cobertura automaticos tengan la fecha.
 * Tres niveles: correcto (vence la gracia: EN_MORA, un aviso con finDeGracia, ningun recargo), limite (dos corridas el
 * mismo dia, con politica de mora escrita; el ultimo dia de gracia) e invalido (la obligacion RECARGO_MORA historica no se
 * toca). Los nombres siguen el gate de criterios (cuadre / criterio de la boveda / rechaza).
 */
class CU21RecargoPorMoraRetiradoTest extends BaseDeMoraAlAbrir {

    private int recargos() {
        return contar("SELECT count(*)::int FROM aportes.obligacion_aporte WHERE tipo = 'RECARGO_MORA'");
    }

    private UUID cuotaVencida() {
        var p = fixtura.periodoAbierto(1, LIMITE_1, GRACIA_1);
        procesar(evento(periodo(p, p.periodoId(), 1, LIMITE_1, GRACIA_1)), el(LIMITE_1.minusDays(20)));
        return dsl.fetchOne("SELECT id FROM aportes.obligacion_aporte WHERE periodo_id = ?", p.periodoId())
                .get(0, UUID.class);
    }

    @Test
    @DisplayName("cuadre: vence la gracia con la cuota impaga · EN_MORA, un aviso con finDeGracia y NINGUN recargo")
    void vencerNoCreaRecargo() {
        UUID cuota = cuotaVencida();

        assertThat(vencer(el(GRACIA_1.plusDays(2)))).isEqualTo(1);

        assertThat(recargos()).isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora'
                           AND agregado_id = ? AND payload->>'finDeGracia' = ?""",
                        cuota,
                        GRACIA_1.toString()))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.recargo_generado'"))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un aporte vencido con política de mora · Cuando corre el proceso diario · Entonces no se crea ninguna obligación de tipo RECARGO_MORA porque el recargo lo aplica garantía")
    void conPoliticaYDosCorridas() {
        UUID cuota = cuotaVencida();
        UUID grupo = dsl.fetchOne("SELECT grupo_id FROM aportes.obligacion_aporte WHERE id = ?", cuota)
                .get(0, UUID.class);
        fixtura.politicaDeMora(grupo, 0, "PORCENTUAL", "0.05", "100.00");

        assertThat(vencer(el(GRACIA_1.plusDays(2)))).isEqualTo(1);
        assertThat(vencer(el(GRACIA_1.plusDays(2)))).isZero();

        assertThat(recargos()).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?",
                        cuota))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza: el ultimo dia de gracia todavia no es mora, ni recargo ni aviso")
    void elUltimoDiaDeGraciaNoVence() {
        cuotaVencida();

        assertThat(vencer(el(GRACIA_1))).isZero();

        assertThat(recargos()).isZero();
        assertThat(contar("SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora'"))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza: una obligacion RECARGO_MORA historica existe y NO se vuelve a crear ni se borra al correr la mora")
    void elRecargoHistoricoNoSeToca() {
        UUID cuota = cuotaVencida();
        UUID historico = fixtura.recargoHistorico(cuota, "25.00");

        vencer(el(GRACIA_1.plusDays(2)));

        assertThat(recargos()).isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM aportes.obligacion_aporte WHERE id = ?", historico))
                .isEqualTo(1);
    }
}
