package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-230 · R-CTB-25: el libro contra las billeteras y contra el banco. */
class CU230ControlTest extends BaseDelControlContable {

    @Test
    @DisplayName(
            "Dado un libro que coincide con las billeteras y con el banco · Cuando corre el control · Entonces deja su constancia y no abre ningún caso")
    void todoIgual() {
        coincidiendo(d -> {
            conciliar(d, custodia(d), DIA, libroDeCustodia(d), "0");
            correr(d, PRIMERA);
            var segunda = correr(d, SEGUNDA);

            for (String masa :
                    new String[] {"PERSONAS", "GRUPOS", "FONDO_DE_GARANTIA", "SIN_IDENTIFICAR", "NEGOCIOS"}) {
                assertThat(resultado(d, "MASA", masa)).as(masa).containsExactly("IGUAL", false);
                assertThat(casosDe(d, "MASA", masa)).as(masa).isEmpty();
            }
            assertThat(resultado(d, "CUSTODIA", "BANCO")).containsExactly("IGUAL", false);
            assertThat(segunda.control().comparaciones()).isGreaterThanOrEqualTo(6);
            assertThat(d.fetchSingle("SELECT ultima_corrida FROM aportes.fn_ops_control_contable()")
                            .get(0, java.time.OffsetDateTime.class)
                            .toInstant())
                    .isEqualTo(SEGUNDA);
        });
    }

    @Test
    @DisplayName(
            "Dado un movimiento de billetera sin su asiento · Cuando el control corre dos veces · Entonces la segunda confirma la diferencia y abre un solo caso")
    void movimientoSinAsiento() {
        // Antes de la transaccion que se deshace: la fixtura abre la suya y confirmaria tambien lo que hay que
        // revertir.
        var billeteras = new FixturaDeBilletera(dsl);
        billeteras.billetera(billeteras.usuario(), "SIMPLIFICADA", new BigDecimal("50.00"));
        coincidiendo(d -> {
            // coincidiendo() ya la conto en el libro: se le quita para que la billetera tenga plata sin su asiento.
            d.execute("UPDATE nucleo_financiero.cuenta_contable SET saldo = saldo - 50.00 WHERE codigo = '2.1.01'");

            correr(d, PRIMERA);
            assertThat(casosDe(d, "MASA", "PERSONAS")).isEmpty();

            correr(d, SEGUNDA);
            assertThat(resultado(d, "MASA", "PERSONAS")).containsExactly("DISTINTO", true);
            assertThat(casosDe(d, "MASA", "PERSONAS")).containsExactly("ABIERTO -50.00");
        });
    }

    @Test
    @DisplayName("cuadre: un asiento de un centavo sin billetera se confirma en la segunda corrida y abre un solo caso")
    void unCentavo() {
        coincidiendo(d -> {
            asiento(d, "1.1.01", "2.1.01", "0.01");

            correr(d, PRIMERA);
            assertThat(resultado(d, "MASA", "PERSONAS")).containsExactly("DISTINTO", false);
            assertThat(casosDe(d, "MASA", "PERSONAS"))
                    .as("una sola corrida no alcanza")
                    .isEmpty();

            correr(d, SEGUNDA);
            assertThat(resultado(d, "MASA", "PERSONAS")).containsExactly("DISTINTO", true);
            assertThat(casosDe(d, "MASA", "PERSONAS")).containsExactly("ABIERTO 0.01");

            correr(d, SEGUNDA.plus(Duration.ofHours(23)));
            assertThat(casosDe(d, "MASA", "PERSONAS"))
                    .as("reintento: el mismo caso")
                    .containsExactly("ABIERTO 0.01");
        });
    }

    @Test
    @DisplayName(
            "cuadre, limite: si la diferencia cambia de importe no se confirma hasta que dos corridas den la misma")
    void cambiaDeImporte() {
        coincidiendo(d -> {
            asiento(d, "1.1.01", "2.1.01", "0.01");
            correr(d, PRIMERA);
            asiento(d, "1.1.01", "2.1.01", "0.01");

            correr(d, SEGUNDA);
            assertThat(resultado(d, "MASA", "PERSONAS")).containsExactly("DISTINTO", false);
            assertThat(casosDe(d, "MASA", "PERSONAS")).isEmpty();

            correr(d, SEGUNDA.plus(Duration.ofHours(1)));
            assertThat(casosDe(d, "MASA", "PERSONAS")).containsExactly("ABIERTO 0.02");
        });
    }

    @Test
    @DisplayName("concurrencia: dos replicas a la vez no se confirman entre si, ni una corrida de hace mas de un dia")
    void loQueNoConfirma() {
        coincidiendo(d -> {
            asiento(d, "1.1.01", "2.1.02", "5.00");
            correr(d, PRIMERA);
            correr(d, PRIMERA.plus(Duration.ofSeconds(3)));
            assertThat(casosDe(d, "MASA", "GRUPOS")).as("la otra replica").isEmpty();

            correr(d, PRIMERA.plus(Duration.ofHours(30)));
            assertThat(casosDe(d, "MASA", "GRUPOS")).as("una corrida vieja").isEmpty();
        });
    }

    @Test
    @DisplayName("cuadre: un asiento que llega entre las dos corridas no abre caso")
    void llegaTarde() {
        coincidiendo(d -> {
            asiento(d, "1.1.01", "2.3.02", "80.00");
            correr(d, PRIMERA);
            asiento(d, "2.3.02", "1.1.01", "80.00");
            correr(d, SEGUNDA);
            assertThat(resultado(d, "MASA", "NEGOCIOS")).containsExactly("IGUAL", false);
            assertThat(casosDe(d, "MASA", "NEGOCIOS")).isEmpty();
        });
    }

    @Test
    @DisplayName("cuadre: lo que debe el moroso se resta solo del fondo, sin dar diferencia en nadie")
    void recargoDelMoroso() {
        coincidiendo(d -> {
            asiento(d, "1.2.02", "2.1.03", "35.00");
            correr(d, PRIMERA);
            assertThat(resultado(d, "MASA", "FONDO_DE_GARANTIA")).containsExactly("IGUAL", false);
            assertThat(resultado(d, "MASA", "PERSONAS")).containsExactly("IGUAL", false);
        });
    }

    @Test
    @DisplayName(
            "cuadre: una billetera con un saldo que no es la suma de sus movimientos aparece ella, no solo su masa")
    void billeteraApartada() {
        var billeteras = new FixturaDeBilletera(dsl);
        UUID sana = billeteras.billetera(billeteras.usuario(), "SIMPLIFICADA", new BigDecimal("50.00"));
        UUID rota = billeteras.billetera(billeteras.usuario(), "SIMPLIFICADA", new BigDecimal("50.00"));
        coincidiendo(d -> {
            d.execute(
                    "UPDATE nucleo_financiero.cuenta_billetera SET saldo_disponible = saldo_disponible + 0.01 WHERE id = ?",
                    rota);
            correr(d, PRIMERA);
            correr(d, SEGUNDA);
            assertThat(resultado(d, "BILLETERA", rota.toString())).containsExactly("DISTINTO", true);
            assertThat(resultado(d, "BILLETERA", sana.toString())).isEmpty();
            assertThat(casosDe(d, "BILLETERA", rota.toString())).containsExactly("ABIERTO -0.01");
        });
    }

    @Test
    @DisplayName("cuadre: el banco con un centavo de menos da distinto, y lo que va en transito cuenta")
    void contraElBanco() {
        coincidiendo(d -> {
            UUID custodia = custodia(d);
            conciliar(d, custodia, DIA.minusDays(1), libroDeCustodia(d).subtract(new BigDecimal("40.00")), "40.00");
            correr(d, PRIMERA);
            assertThat(resultado(d, "CUSTODIA", "BANCO")).containsExactly("IGUAL", false);

            conciliar(d, custodia, DIA, libroDeCustodia(d).subtract(new BigDecimal("0.01")), "0");
            correr(d, SEGUNDA);
            assertThat(resultado(d, "CUSTODIA", "BANCO")).containsExactly("DISTINTO", false);
        });
    }

    @Test
    @DisplayName(
            "Dado un día sin conciliación de la custodia · Cuando corre el control · Entonces la comparación con el banco queda SIN_DATO")
    void sinDato() {
        coincidiendo(d -> {
            conciliar(d, custodia(d), DIA, libroDeCustodia(d), "0");
            custodia(d);
            correr(d, PRIMERA);
            correr(d, SEGUNDA);
            assertThat(resultado(d, "CUSTODIA", "BANCO")).containsExactly("SIN_DATO", false);
            assertThat(casosDe(d, "CUSTODIA", "BANCO")).isEmpty();
            assertThat(alarmaDelControl(d).get(2)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("rechaza que el servicio edite una constancia o invente el paso de un caso (R-AUD-01, R-CTB-22)")
    void constanciaInmutable() {
        for (String sql : new String[] {
            "UPDATE nucleo_financiero.control_contable SET distintas = 0",
            "DELETE FROM nucleo_financiero.resultado_control_contable",
            "UPDATE nucleo_financiero.paso_caso_contable SET nota = 'x'",
            """
            INSERT INTO nucleo_financiero.paso_caso_contable (id, caso_contable_id, paso, ocurrido_en)
            VALUES (gen_random_uuid(), gen_random_uuid(), 'CERRADO', now())
            """,
            "DELETE FROM nucleo_financiero.caso_contable",
            "UPDATE nucleo_financiero.cuenta_contable SET saldo = 0"
        }) {
            assertThat(rechazaLaBase("SET LOCAL ROLE svc_nucleo_financiero; %s".formatted(sql)))
                    .as(sql)
                    .contains("permission denied");
        }
    }
}
