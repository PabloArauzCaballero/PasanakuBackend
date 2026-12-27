package bo.aportaya.grupos;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static bo.aportaya.plataforma.dominio.Moneda.USD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo.EntradaCreacion;
import bo.aportaya.grupos.dominio.GrupoNuevo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** R-GRP-24 · cada grupo fija al crearse el tope de su recargo por mora, en su moneda y hasta 100. PostgreSQL y rol reales. */
class CU20TopeDelRecargoTest extends BaseDeCU20 {

    private EntradaCreacion pedido(Moneda moneda, Optional<Dinero> tope, UUID clave) {
        UUID tarifario = UUID.randomUUID();
        dobles.publicarTarifario(tarifario);
        return new EntradaCreacion(
                new GrupoNuevo(
                        "Pasanaku de la cuadra",
                        Dinero.de("500.00", moneda),
                        "MENSUAL",
                        5,
                        4,
                        LocalDate.now().plusDays(7)),
                Optional.of(tarifario),
                true,
                clave,
                "Rosa Quispe",
                BigDecimal.ZERO,
                null,
                tope);
    }

    private UUID crear(EntradaCreacion e) {
        return transaccion.execute(t -> crearGrupo.ejecutar(e, contexto())).grupoId();
    }

    private BigDecimal topeDe(UUID grupo) {
        return (BigDecimal) dslFixtura.fetchValue("SELECT tope_recargo_mora FROM grupos.grupo WHERE id = ?", grupo);
    }

    private String reglamentoDe(UUID grupo) {
        return (String)
                dslFixtura.fetchValue("SELECT contenido FROM grupos.reglamento_grupo WHERE grupo_id = ?", grupo);
    }

    @ParameterizedTest(name = "{1} {0}")
    @DisplayName(
            "Dado quien crea un grupo y fija el tope de su recargo por mora · Cuando pide hasta 100,00, en bolivianos o en dolares · Entonces el grupo lo guarda en su moneda y el reglamento que se firma lo dice")
    @CsvSource({"100.00, BOB", "0.01, BOB", "100.00, USD", "35.50, USD"})
    void entra(String monto, Moneda moneda) {
        UUID grupo = crear(pedido(moneda, Optional.of(Dinero.de(monto, moneda)), UUID.randomUUID()));

        assertThat(topeDe(grupo)).isEqualByComparingTo(monto);
        assertThat(reglamentoDe(grupo)).contains("Recargo por mora: como maximo " + moneda + " " + monto);
    }

    @ParameterizedTest(name = "{1} {0}")
    @DisplayName("rechaza: 100,01, cero, negativo u otra moneda es AP-CU20-11 y no se crea nada")
    @CsvSource({"100.01, BOB", "0.00, BOB", "-1.00, BOB", "50.00, USD"})
    void rechaza(String monto, Moneda moneda) {
        UUID clave = UUID.randomUUID();
        var e = pedido(BOB, Optional.of(Dinero.de(monto, moneda)), clave);

        assertThatThrownBy(() -> crear(e)).isInstanceOfSatisfying(ErrorDeNegocio.class, x -> assertThat(
                        x.codigo().valor())
                .isEqualTo("AP-CU20-11"));
        assertThat(dslFixtura.fetch("SELECT 1 FROM grupos.alta_grupo WHERE clave_idempotencia = ?", clave))
                .isEmpty();
    }

    @Test
    @DisplayName(
            "Dado quien crea un grupo sin fijar el tope de su recargo · Cuando el grupo se guarda · Entonces no queda ningun tope propio y el reglamento es el de siempre")
    void sinTope() {
        UUID grupo = crear(pedido(USD, Optional.empty(), UUID.randomUUID()));

        assertThat(topeDe(grupo)).isNull();
        assertThat(reglamentoDe(grupo)).doesNotContain("Recargo por mora");
    }

    @Test
    @DisplayName("reintento: la misma clave con el mismo tope devuelve el grupo; con otro tope es AP-CU20-02")
    void reintento() {
        UUID clave = UUID.randomUUID();
        var primera = pedido(BOB, Optional.of(Dinero.de("40.00", BOB)), clave);
        UUID grupo = crear(primera);

        assertThat(crear(primera)).isEqualTo(grupo);
        assertThatThrownBy(() -> crear(pedido(BOB, Optional.of(Dinero.de("60.00", BOB)), clave)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        x -> assertThat(x.codigo().valor()).isEqualTo("AP-CU20-02"));
        assertThat(topeDe(grupo)).isEqualByComparingTo("40.00");
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("rechaza: la base sostiene el maximo sola, 100,01 y cero no entran aunque el servicio los mandara")
    @ValueSource(strings = {"100.01", "0.00"})
    void laBaseLoSostiene(String monto) {
        UUID grupo = crear(pedido(BOB, Optional.empty(), UUID.randomUUID()));

        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE grupos.grupo SET tope_recargo_mora = ? WHERE id = ?", new BigDecimal(monto), grupo))
                .hasMessageContaining("ck_grupo_tope_recargo_mora");
    }
}
