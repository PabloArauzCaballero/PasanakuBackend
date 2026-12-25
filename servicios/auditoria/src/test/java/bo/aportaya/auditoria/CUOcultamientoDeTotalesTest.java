package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.dominio.PublicacionParaLasAreas.MotivoOculto;
import bo.aportaya.auditoria.dominio.Publico;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · el año de las areas es la cuenta de sus meses publicados, nunca otro calculo. Datos sinteticos. */
class CUOcultamientoDeTotalesTest extends BaseDeOcultamiento {

    private void meses(String unidad, String valor, int hasta) {
        for (int m = 1; m <= hasta; m++) {
            llega("2044-%02d".formatted(m), valor, unidad, 8);
        }
    }

    private void anioDeLasAreas(String valor) {
        assertThat(ve(Publico.AREAS, "2044").valor())
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo(valor));
    }

    @Test
    @DisplayName("importe: si algo se reversó después, el año que calculó el dueño lo ve el libro; las áreas, la suma")
    void sumaDeLosMeses() {
        meses("BOB", "1000.00", 12);
        llega("2044", "11862.50", "BOB", 90);

        anioDeLasAreas("12000");
        assertThat(ve(Publico.LIBRO, "2044").valor())
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("11862.50"));
    }

    @Test
    @DisplayName("un mes con pocas personas deja el año sin publicar, aunque el año entero tenga noventa")
    void faltaUnMes() {
        meses("BOB", "1000.00", 11);
        llega("2044-12", "275.00", "BOB", 1);
        llega("2044", "11275.00", "BOB", 90);

        assertThat(ve(Publico.AREAS, "2044").oculto()).contains(MotivoOculto.FALTAN_MESES);
    }

    @Test
    @DisplayName("un mes sin nada no frena el año; uno que no llegó, sí, y tampoco vale el vacío de otra moneda")
    void mesesVacios() {
        meses("BOB", "1000.00", 11);
        llega("2044", "11000.00", "BOB", 90);
        assertThat(ve(Publico.AREAS, "2044").oculto()).contains(MotivoOculto.FALTAN_MESES);
        sinDatos("2044-12", "USD");
        assertThat(ve(Publico.AREAS, "2044").oculto()).contains(MotivoOculto.FALTAN_MESES);

        sinDatos("2044-12", "BOB");
        anioDeLasAreas("11000");
    }

    @Test
    @DisplayName("un «sin datos» viejo no vale si después llegó el valor de una sola persona")
    void elHuecoViejoNoVale() {
        meses("BOB", "1000.00", 11);
        sinDatos("2044-12", "BOB");
        llega("2044", "11000.00", "BOB", 90);
        anioDeLasAreas("11000");

        definicion();
        calculo = java.time.OffsetDateTime.parse("2045-01-02T06:15:00Z");
        sinDatos("2044-12", "BOB");
        calculo = null;
        llega("2044-12", "275.00", "BOB", 1);
        meses("BOB", "1000.00", 11);
        llega("2044", "11275.00", "BOB", 90);
        assertThat(ve(Publico.AREAS, "2044").oculto()).contains(MotivoOculto.FALTAN_MESES);
    }

    @Test
    @DisplayName("tasa: el año pondera por los casos de cada mes; saldo: las áreas no ven ni los meses ni el año")
    void tasaYSaldo() {
        meses("PORCENTAJE", "10", 11);
        casos = 440;
        llega("2044-12", "30", "PORCENTAJE", 8);
        llega("2044", "19", "PORCENTAJE", 90);
        // (11 meses x 40 casos x 10 + 440 x 30) / 880
        anioDeLasAreas("20");

        definicion();
        for (int m = 1; m <= 12; m++) {
            llega("2044-%02d".formatted(m), String.valueOf(m * 100), "BOB", new Detras(8L, true, HOLGADO), false);
        }
        llega("2044", "1234", "BOB", new Detras(90L, true, HOLGADO), false);
        assertThat(ve(Publico.AREAS, "2044").oculto()).contains(MotivoOculto.SOLO_LIBRO);
        assertThat(ve(Publico.AREAS, "2044-12").oculto()).contains(MotivoOculto.SOLO_LIBRO);
        assertThat(ve(Publico.LIBRO, "2044").valor())
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("1234"));
    }
}
