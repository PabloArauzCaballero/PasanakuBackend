package bo.aportaya.erp.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.dominio.CruceDeBanco.Candidato;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CruceDeBancoTest {

    private static final LocalDate DIA = LocalDate.of(2026, 12, 10);

    private static List<ExtractoDeBanco.Linea> extracto(String... movimientos) {
        return ExtractoDeBanco.leer(ExtractoDeBanco.CABECERA + "\n" + String.join("\n", movimientos), 2000);
    }

    private static Candidato asiento(String monto, String sentido, LocalDate fecha) {
        return new Candidato("ASIENTO", UUID.randomUUID(), fecha, sentido, new BigDecimal(monto), null);
    }

    @Test
    @DisplayName("un solo asiento igual y cercano: propuesta única")
    void unica() {
        var mayor = asiento("100.00", "EGRESO", DIA.plusDays(3));
        var salida = CruceDeBanco.cruzar(extracto("2026-12-10;A1;Alquiler;;100"), List.of(mayor), List.of(), 3);

        assertThat(salida.lineas()).singleElement().satisfies(l -> assertThat(l.situacion())
                .isEqualTo("UNA"));
        assertThat(salida.delMayorSinLinea()).isEmpty();
    }

    @Test
    @DisplayName("fuera de la tolerancia, de otro sentido o de otro importe: ninguna, y el asiento queda sin línea")
    void ninguna() {
        var mayor = List.of(
                asiento("100.00", "EGRESO", DIA.plusDays(4)),
                asiento("100.00", "INGRESO", DIA),
                asiento("100.01", "EGRESO", DIA));
        var salida = CruceDeBanco.cruzar(extracto("2026-12-10;;Alquiler;;100.00"), mayor, List.of(), 3);

        assertThat(salida.lineas().get(0).situacion()).isEqualTo("NINGUNA");
        assertThat(salida.delMayorSinLinea()).hasSize(3);
    }

    @Test
    @DisplayName("dos líneas iguales para un solo asiento quedan ambiguas: no se elige por la persona")
    void ambigua() {
        var salida = CruceDeBanco.cruzar(
                extracto("2026-12-10;;Uno;;50", "2026-12-10;;Dos;;50"),
                List.of(asiento("50.00", "EGRESO", DIA)),
                List.of(),
                3);

        assertThat(salida.lineas()).extracting(CruceDeBanco.Cruzada::situacion).containsOnly("AMBIGUA");
    }

    @Test
    @DisplayName("un archivo mal formado se rechaza diciendo la línea y sin repetir su contenido")
    void malFormado() {
        for (var mala : List.of(
                "2026-12-10;;x;1;1",
                "2026-12-10;;x;;",
                "2026-12-10;;x;-5;",
                "10/12/2026;;x;5;",
                "2026-12-10;;x;0;",
                "2026-12-10;;x;5")) {
            assertThatThrownBy(() -> extracto(mala))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("movimiento 1");
        }
        assertThatThrownBy(() -> ExtractoDeBanco.leer("otra cabecera\n1", 2000)).isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> ExtractoDeBanco.leer(ExtractoDeBanco.CABECERA, 2000))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("un archivo con mas lineas que el maximo configurado se rechaza; justo en el maximo, entra")
    void maximoDeLineas() {
        var dos = ExtractoDeBanco.CABECERA + "\n2026-12-01;;Uno;1.00;\n2026-12-02;;Dos;2.00;";

        assertThat(ExtractoDeBanco.leer(dos, 2)).hasSize(2);
        assertThatThrownBy(() -> ExtractoDeBanco.leer(dos, 1)).isInstanceOf(ErrorDeNegocio.class);
    }
}
