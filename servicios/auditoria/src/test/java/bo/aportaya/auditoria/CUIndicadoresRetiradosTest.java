package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.PuntoDeSerie;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.SinValor;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.IndicadorSinValor;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Resultado;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio.Hueco;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · manda lo calculado mas tarde: un importe cuyas operaciones se reversaron deja de publicarse. */
class CUIndicadoresRetiradosTest extends BaseDeRegistroDeIndicadores {

    @Test
    @DisplayName(
            "reverso total: si se reversaron todas las operaciones del día, el importe deja de publicarse y lo dice")
    void retirado() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "FINANZAS", "MAYOR_ES_MEJOR", 0, "v1");
        registrar(calculado(codigo, "50.00", "BOB", "2026-10-14", 8, true));
        registrar(calculado(codigo, "100.00", "BOB", "2026-10-15", 8, true));
        registrar(calculado(codigo, "70.00", "BOB", "2026-10-16", 8, true));

        sinValor(codigo, "2026-10-15", "BOB", "SIN_DATOS", true);

        assertThat(publicados(codigo, "2026-10-15")).isEmpty();
        assertThat(tableroDe("2026-10-15", Set.of("Tesorería")).sinValor())
                .filteredOn(s -> s.codigo().equals(codigo))
                .extracting(SinValor::motivo, SinValor::corregido)
                .containsExactly(tuple("SIN_DATOS", true));
        assertThat(publicados(codigo, "2026-10-16")).singleElement().satisfies(i -> {
            assertThat(i.serie()).extracting(PuntoDeSerie::periodo).containsExactly("2026-10-14");
            assertThat(i.variacionPeriodoAnterior()).isEmpty();
        });
        assertThat(filas(codigo)).as("append-only: la fila sigue").isEqualTo(3);

        // Y si despues vuelve a haber lo mismo, vuelve a publicarse, dicho como correccion.
        assertThat(registrar(calculado(codigo, "100.00", "BOB", "2026-10-15", 8, true)))
                .isEqualTo(Resultado.CORREGIDO);
        assertThat(publicados(codigo, "2026-10-15")).singleElement().satisfies(i -> assertThat(i.corregido())
                .isTrue());
    }

    @Test
    @DisplayName("reverso total en una moneda: la otra se sigue publicando")
    void retiradaUnaMoneda() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "FINANZAS", "MAYOR_ES_MEJOR", 0, "v1");
        registrar(calculado(codigo, "100.00", "BOB", "2026-10-17", 8, true));
        registrar(calculado(codigo, "9.00", "USD", "2026-10-17", 8, true));

        sinValor(codigo, "2026-10-17", "USD", "SIN_DATOS", true);

        assertThat(publicados(codigo, "2026-10-17"))
                .extracting(Indicador::unidad)
                .containsExactly("BOB");
    }

    @Test
    @DisplayName("una foto que ya no se puede reconstruir no retira el valor que se tomó en su momento")
    void laFotoNoRetira() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "RIESGO", "MENOR_ES_MEJOR", 0, "v1");
        registrar(calculado(codigo, "100.00", "BOB", "2026-10-18", 8, false));

        sinValor(codigo, "2026-10-18", "BOB", "SIN_HISTORIA", false);

        assertThat(publicados(codigo, "2026-10-18")).hasSize(1);
    }

    @Test
    @DisplayName("llegada cruzada: un cálculo viejo que llega tarde no pisa al nuevo, ni como valor ni como hueco")
    void llegadaCruzada() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "FINANZAS", "MAYOR_ES_MEJOR", 0, "v1");
        var viejo = calculado(codigo, "100.00", "BOB", "2026-10-19", 8, true);
        var huecoViejo = new IndicadorSinValor(
                UUID.randomUUID(),
                UUID.randomUUID(),
                new Hueco(codigo, "2026-10-19", "BOB", "SIN_DATOS", true, viejo.calculadoEn()));
        registrar(calculado(codigo, "60.00", "BOB", "2026-10-19", 7, true));

        assertThat(registrar(viejo)).isEqualTo(Resultado.YA_ESTABA);
        transaccion.executeWithoutResult(t -> registro.registrarSinValor(huecoViejo));

        assertThat(publicados(codigo, "2026-10-19")).singleElement().satisfies(i -> assertThat(i.valor())
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("60")));
    }
}
