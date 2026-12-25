package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.IndicadoresDeMora;
import bo.aportaya.aportes.infraestructura.IndicadoresDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.PersonasDeAportesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · la mora en cada moneda: los importes no se suman entre si y una cuota en dolares no queda afuera en silencio. */
class CUIndicadoresDeMoraPorMonedaTest extends BaseDeAportes {

    private static final LocalDate DIA = LocalDate.parse("2004-03-10");

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Un dia propio y viejo: nadie mas tiene una cuota que venza ahi. */
    private void vencida(String monto, String moneda) {
        var o = fixtura.obligacion(fixtura.usuario(), monto, -10, moneda);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET fecha_vencimiento = ?, fecha_fin_gracia = ? WHERE id = ?",
                DIA,
                DIA,
                o.id());
    }

    private List<bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado> alDiaSiguiente() {
        var reloj = Reloj.fijo(DIA.plusDays(1)
                .atTime(2, 15)
                .atZone(ZoneId.of("America/La_Paz"))
                .toInstant());
        var ctx = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        var calculador =
                new IndicadoresDeMora(new IndicadoresDeAportesRepositorio(), new PersonasDeAportesRepositorio(), reloj);
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(ctx, d -> calculador.calcular(d, PeriodoDeTablero.dia(DIA))));
    }

    private BigDecimal enMora(Moneda moneda) {
        return alDiaSiguiente().stream()
                .map(c -> c.indicador())
                .filter(i -> i.codigo().equals("DINERO_EN_MORA") && i.moneda() == moneda)
                .findFirst()
                .orElseThrow()
                .valor();
    }

    @Test
    @DisplayName("cuadre: una cuota de Bs 500 y otra de USD 70 en mora dan dos importes, y la tasa cuenta las dos")
    void cadaMonedaPorSuLado() {
        vencida("500.00", "BOB");
        vencida("70.00", "USD");

        assertThat(enMora(Moneda.BOB)).isEqualByComparingTo("500.00");
        assertThat(enMora(Moneda.USD)).isEqualByComparingTo("70.00");
        var tasa = transaccion.execute(t -> new IndicadoresDeAportesRepositorio().mora(dslFixtura, DIA, DIA));
        assertThat(tasa.exigibles()).isEqualTo(2);
        assertThat(tasa.enMora()).isEqualTo(2);
    }
}
