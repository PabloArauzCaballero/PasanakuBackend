package bo.aportaya.inversiones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.inversiones.aplicacion.IndicadoresDeInversion;
import bo.aportaya.inversiones.infraestructura.IndicadoresDeInversionRepositorio;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.MinimosDeIndicadores;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · H4.S1.M6 — saldo invertido al cierre, reconstruible por fecha. Se mide el DELTA de cada prueba. */
class CUIndicadoresDeInversionTest extends BaseDeInversiones {

    private static final MinimosDeIndicadores MINIMOS =
            new MinimosDeIndicadores(java.util.Map.of("SALDO_INVERTIDO", 5));

    private final IndicadoresDeInversionRepositorio repositorio = new IndicadoresDeInversionRepositorio();

    private IndicadoresDeInversionRepositorio.Suma invertidoAl(LocalDate dia) {
        return tx.en(() -> datos.conContexto(sistema(), d -> repositorio.invertido(d, dia))).stream()
                .filter(s -> s.moneda().equals("BOB"))
                .findFirst()
                .orElse(new IndicadoresDeInversionRepositorio.Suma("BOB", BigDecimal.ZERO, 0));
    }

    private LocalDate constitucion(UUID posicion) {
        return dslFixtura
                .fetchOne("select fecha_constitucion from inversiones.posicion_inversion where id = ?", posicion)
                .get(0, LocalDate.class);
    }

    @Test
    @DisplayName("cuadre: una posición abierta de Bs 1000 suma 1000 al saldo invertido desde su constitución")
    void abiertaSuma() {
        conSaldo("5000.00");
        LocalDate hoyLibro = LocalDate.now().plusYears(50);
        var antes = invertidoAl(hoyLibro);

        UUID posicion = posicionConfirmada(PRODUCTO_DPF, "1000.00");

        assertThat(invertidoAl(hoyLibro).total().subtract(antes.total())).isEqualByComparingTo("1000.00");
        assertThat(invertidoAl(constitucion(posicion).minusDays(1)).total())
                .isLessThanOrEqualTo(invertidoAl(constitucion(posicion)).total());
    }

    @Test
    @DisplayName("límite: una posición cerrada deja de contar desde el día siguiente a su cierre")
    void cerradaNoCuenta() {
        conSaldo("5000.00");
        UUID posicion = posicionConfirmada(PRODUCTO_DPF, "700.00");
        LocalDate dia = constitucion(posicion);
        var abierta = invertidoAl(dia.plusDays(10));

        dslFixtura.execute(
                """
                UPDATE inversiones.posicion_inversion
                   SET estado = 'CERRADA', cerrada_en = (?::date + time '12:00') AT TIME ZONE 'America/La_Paz'
                 WHERE id = ?
                """,
                dia.plusDays(5).toString(),
                posicion);

        assertThat(abierta.total().subtract(invertidoAl(dia.plusDays(10)).total()))
                .isEqualByComparingTo("700.00");
    }

    @Test
    @DisplayName("límite: antes de toda posición no hay saldo invertido (SIN_DATOS), nunca un cero")
    void sinDatos() {
        var c = tx.en(() -> datos.conContexto(sistema(), d -> new IndicadoresDeInversion(repositorio, MINIMOS)
                .calcular(d, PeriodoDeTablero.de("1990"))));

        assertThat(c.get(0).indicador().codigo()).isEqualTo("SALDO_INVERTIDO");
        assertThat(c.get(0).indicador().valor()).isNull();
    }

    @Test
    @DisplayName(
            "Dadas posiciones abiertas en BOB y en USD · Cuando se calcula el tablero · Entonces SALDO_INVERTIDO no publica un numero en BOB que omite las USD")
    void dosMonedasNoSePublicanComoUna() {
        conSaldo("5000.00");
        posicionConfirmada(PRODUCTO_DPF, "600.00");
        UUID usd = posicionConfirmada(PRODUCTO_DPF, "700.00");
        // Fixtura: ningun flujo real crea posiciones USD todavia (el aliado no informa la moneda del producto).
        dslFixtura.execute("update inversiones.posicion_inversion set moneda = 'USD' where id = ?", usd);

        var c = tx.en(() -> datos.conContexto(sistema(), d -> new IndicadoresDeInversion(repositorio, MINIMOS)
                .calcular(
                        d,
                        PeriodoDeTablero.de(
                                String.valueOf(LocalDate.now().plusYears(50).getYear())))));

        assertThat(c.get(0).indicador().codigo()).isEqualTo("SALDO_INVERTIDO");
        assertThat(c.get(0).indicador().valor())
                .as("con dos monedas no hay un saldo honesto en una sola: regla 91.1.2")
                .isNull();
        assertThat(c.get(0).indicador().motivo()).isEqualTo(Indicador.Motivo.NO_IMPLEMENTADO);
    }

    private long personasDel(LocalDate dia) {
        return tx.en(() -> datos.conContexto(sistema(), d -> repositorio.personas(d, PeriodoDeTablero.dia(dia), 5)))
                .total();
    }

    @Test
    @DisplayName(
            "privacidad: dos posiciones de la misma persona son una persona, y un día sin movimientos no tiene ninguna")
    void personas() {
        conSaldo("5000.00");
        LocalDate dia = constitucion(posicionConfirmada(PRODUCTO_DPF, "600.00"));
        long conUna = personasDel(dia);

        posicionConfirmada(PRODUCTO_DPF, "700.00");

        assertThat(conUna).isPositive();
        assertThat(personasDel(dia)).isEqualTo(conUna);
        // Hay quien tiene saldo ese dia, pero nadie lo movio: restando dos cierres no se deduce a nadie, y no se
        // cuenta.
        assertThat(personasDel(dia.plusYears(50))).isZero();
    }
}
