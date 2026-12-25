package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.dominio.VisibilidadDeIndicador.MotivoOculto;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · los totales contra sus partes: reversos tardios, huecos viejos y razones entre importes. Datos sinteticos. */
class CUOcultamientoDeTotalesTest extends BaseDeOcultamiento {

    private void doceMeses(String importe) {
        for (int m = 1; m <= 12; m++) {
            llega("2044-%02d".formatted(m), importe, "BOB", 8, Set.of(), 0);
        }
    }

    @Test
    @DisplayName("año con todos sus meses a la vista: sale si suman; si algo se reversó después, la resta lo delataría")
    void elAnioTieneQueCuadrar() {
        doceMeses("1000.00");
        casos = 479;
        llega("2044", "11862.50", "BOB", 90, Set.of(), 0);
        assertThat(ve(Publico.AREAS, "2044").oculto()).contains(MotivoOculto.SE_DEDUCE);
        assertThat(ve(Publico.LIBRO, "2044").valor()).isPresent();

        definicion();
        casos = 40;
        doceMeses("1000.00");
        casos = 480;
        llega("2044", "12000.00", "BOB", 90, Set.of(), 0);
        assertThat(ve(Publico.AREAS, "2044").valor()).isPresent();
    }

    @Test
    @DisplayName("un «sin datos» viejo no destapa al valor que llegó después de una sola persona, ni el de otra moneda")
    void elHuecoViejoNoVale() {
        for (String moneda : new String[] {"BOB", "USD"}) {
            definicion();
            casos = 40;
            calculo = OffsetDateTime.parse("2046-01-01T06:15:00Z");
            transaccion.executeWithoutResult(
                    t -> registro.registrarSinValor(new RegistroDeIndicadores.IndicadorSinValor(
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            new IndicadorSinValorRepositorio.Hueco(
                                    codigo, "2044-03", moneda, "SIN_DATOS", true, calculo))));
            calculo = calculo.plusDays(1);
            for (int m = 1; m <= 12; m++) {
                llega("2044-%02d".formatted(m), m == 3 ? "275.00" : "1000.00", "BOB", m == 3 ? 1 : 8, Set.of(), 0);
            }
            casos = 480;
            llega("2044", "11275.00", "BOB", 90, Set.of("2044-03"), 1);

            assertThat(ve(Publico.AREAS, "2044").oculto()).contains(MotivoOculto.SE_DEDUCE);
        }
    }

    @Test
    @DisplayName("razón entre importes: las áreas la ven con el mínimo; quien ve el libro la puede calcular solo")
    void razonEntreImportes() {
        llega("2044-02-01", "4.25", "PORCENTAJE", new Detras(1L, Set.of(), 0, true, true));

        assertThat(ve(Publico.AREAS, "2044-02-01").oculto()).contains(MotivoOculto.POCAS_PERSONAS);
        assertThat(ve(Publico.LIBRO, "2044-02-01").valor()).isPresent();
    }
}
