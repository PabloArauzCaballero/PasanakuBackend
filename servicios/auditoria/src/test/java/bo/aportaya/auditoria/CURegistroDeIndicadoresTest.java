package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.SinValor;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Resultado;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tableros · H4.S0.M3 — lo que un servicio dueño calculo entra a {@code indicador_kpi} y CU-98 lo publica. Cada
 * prueba usa su propio codigo: la tabla es append-only y el contenedor se comparte.
 */
class CURegistroDeIndicadoresTest extends BaseDeRegistroDeIndicadores {

    @Test
    @DisplayName("correcto: un indicador calculado se guarda atado a su definición y CU-98 lo publica con su valor")
    void seGuardaYSePublica() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "FINANZAS", "MAYOR_ES_MEJOR", 0, "v1");

        assertThat(registrar(calculado(codigo, "1500.0000", "2026-09"))).isEqualTo(Resultado.GUARDADO);

        var tablero = transaccion.execute(t -> tableroCU.ejecutar(
                new bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.EntradaTablero(
                        "2026-09", "GLOBAL", Optional.empty(), 0),
                contexto()));
        var publicado = tablero.indicadores().stream()
                .filter(i -> i.codigo().equals(codigo))
                .findFirst()
                .orElseThrow();
        assertThat(publicado.valor()).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("1500"));
        assertThat(publicado.unidad()).isEqualTo("BOB");
    }

    @Test
    @DisplayName("evento duplicado: el mismo evento dos veces deja una sola fila")
    void duplicado() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "FINANZAS", "MAYOR_ES_MEJOR", 0, "v1");
        var e = calculado(codigo, "10.0000", "2026-09-30");

        registrar(e);
        assertThat(registrar(e)).isEqualTo(Resultado.DUPLICADO);
        assertThat(filas(codigo)).isEqualTo(1);
    }

    @Test
    @DisplayName("una foto del momento recalculada más tarde no se corrige: queda el primer valor — append-only")
    void noPisa() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "RIESGO", "MENOR_ES_MEJOR", 0, "v1");

        registrar(calculado(codigo, "10.0000", "2026"));
        assertThat(registrar(calculado(codigo, "99.0000", "2026"))).isEqualTo(Resultado.YA_ESTABA);

        assertThat(filas(codigo)).isEqualTo(1);
        assertThat((BigDecimal) dslFixtura
                        .fetchOne("SELECT valor FROM auditoria.indicador_kpi WHERE codigo = ?", codigo)
                        .get(0))
                .isEqualByComparingTo("10");
    }

    @Test
    @DisplayName("rechaza un código sin definición vigente (AP-CU98-02): no guarda nada")
    void sinDefinicion() {
        String codigo = codigoNuevo();

        assertThat(registrar(calculado(codigo, "1.0000", "2026-09"))).isEqualTo(Resultado.SIN_DEFINICION);
        assertThat(filas(codigo)).isZero();
    }

    @Test
    @DisplayName(
            "corrección: un período reconstruible que cambió agrega el valor nuevo, se publica ese y el viejo queda")
    void corrige() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "FINANZAS", "MAYOR_ES_MEJOR", 0, "v1");
        registrar(calculado(codigo, "100.00", "BOB", "2026-11-03", 8, true));

        assertThat(registrar(calculado(codigo, "80.00", "BOB", "2026-11-03", 7, true)))
                .isEqualTo(Resultado.CORREGIDO);
        assertThat(registrar(calculado(codigo, "100.00", "BOB", "2026-11-03", 8, true)))
                .isEqualTo(Resultado.CORREGIDO);
        assertThat(registrar(calculado(codigo, "90.00", "BOB", "2026-11-03", 8, true)))
                .isEqualTo(Resultado.CORREGIDO);

        assertThat(filas(codigo)).isEqualTo(4);
        assertThat(publicados(codigo, "2026-11-03")).singleElement().satisfies(i -> {
            assertThat(i.valor()).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("90"));
            assertThat(i.corregido()).isTrue();
        });
        registrar(calculado(codigo, "45.00", "BOB", "2026-11-04", 8, true));
        assertThat(publicados(codigo, "2026-11-04")).singleElement().satisfies(i -> {
            assertThat(i.serie()).singleElement().satisfies(p -> assertThat(p.valor())
                    .isEqualByComparingTo("90"));
            assertThat(i.variacionPeriodoAnterior()).contains(new BigDecimal("-50.00"));
            assertThat(i.corregido()).isFalse();
        });
    }

    @Test
    @DisplayName(
            "límite: publicar lo mismo cada noche no genera correcciones, tampoco con más decimales que la columna")
    void lomismoNoCorrige() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "RIESGO", "MENOR_ES_MEJOR", 0, "v1");
        for (int noche = 0; noche < 7; noche++) {
            registrar(calculado(codigo, "33.33335", "PORCENTAJE", "2026-11-05", 9, true));
        }
        assertThat(filas(codigo)).isEqualTo(1);
    }

    @Test
    @DisplayName("una moneda no pisa ni corrige a la otra: el mismo indicador sale con las dos, sin sumar")
    void dosMonedas() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "FINANZAS", "MAYOR_ES_MEJOR", 0, "v1");
        registrar(calculado(codigo, "100.00", "BOB", "2026-11-05", 8, true));
        registrar(calculado(codigo, "50.00", "BOB", "2026-11-06", 8, true));

        assertThat(registrar(calculado(codigo, "7.00", "USD", "2026-11-05", 6, true)))
                .isEqualTo(Resultado.GUARDADO);
        assertThat(registrar(calculado(codigo, "14.00", "USD", "2026-11-06", 6, true)))
                .isEqualTo(Resultado.GUARDADO);

        assertThat(publicados(codigo, "2026-11-06"))
                .extracting(
                        Indicador::unidad,
                        i -> i.variacionPeriodoAnterior().orElseThrow().intValue())
                .containsExactly(tuple("BOB", -50), tuple("USD", 100));
    }

    @Test
    @DisplayName("sin valor: se publica el motivo, solo a quien ve esa familia; si llega el valor, manda el valor")
    void motivoDelHueco() {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "RIESGO", "MENOR_ES_MEJOR", 0, "v1");
        sinValor(codigo, "2026-11-07", "SIN_DATOS");
        // Lo que dice una foto pedida dias despues no tapa el motivo de verdad.
        sinValor(codigo, "2026-11-07", "SIN_HISTORIA");

        assertThat(tableroDe("2026-11-07", Set.of("Riesgos")).sinValor())
                .extracting(SinValor::codigo, SinValor::motivo)
                .contains(tuple(codigo, "SIN_DATOS"));
        assertThat(tableroDe("2026-11-07", Set.of("Comercial")).sinValor())
                .extracting(SinValor::codigo)
                .doesNotContain(codigo);

        registrar(calculado(codigo, "3.00", "BOB", "2026-11-07", 6, true));
        assertThat(tableroDe("2026-11-07", Set.of("Riesgos")).sinValor())
                .extracting(SinValor::codigo)
                .doesNotContain(codigo);
        assertThat(publicados(codigo, "2026-11-07")).hasSize(1);
    }
}
