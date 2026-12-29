package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera.Periodo;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ExtractoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.MovimientoBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-13 · los movimientos de un periodo, por dias de Bolivia y por paginas. Datos sinteticos. */
class CU13MovimientosPorPeriodoTest extends BaseDeBilletera {

    private static final LocalDate DIA = LocalDate.of(2026, 11, 10);

    private final ConsultarMovimientosBilletera movimientos = new ConsultarMovimientosBilletera(
            new Datos(dsl),
            new CuentaBilleteraRepositorio(),
            new MovimientoBilleteraRepositorio(),
            new ExtractoRepositorio(),
            Reloj.delSistema(),
            50);

    private UUID duena;
    private UUID cuenta;

    private void conMovimientos() {
        duena = fixtura.usuario();
        cuenta = fixtura.billetera(duena, "ESTANDAR", BigDecimal.ZERO);
        // El borde: 23:30 de La Paz del 9 ya es dia 10 en UTC.
        for (String cuando : List.of(
                "2026-11-09T23:30:00-04:00",
                "2026-11-10T00:00:00-04:00",
                "2026-11-10T12:00:00-04:00",
                "2026-11-10T23:59:59-04:00",
                "2026-11-11T00:00:00-04:00")) {
            fixtura.acreditar(cuenta, new BigDecimal("1.00"), OffsetDateTime.parse(cuando));
        }
    }

    private ConsultarMovimientosBilletera.Salida leer(int limite, Periodo periodo) {
        return transaccion.execute(t -> movimientos.ejecutar(cuenta, limite, periodo, contextoDe(duena), false, null));
    }

    @Test
    @DisplayName("cuadre: el periodo trae los dias de Bolivia pedidos, con los dos extremos y nada de afuera")
    void elPeriodo() {
        conMovimientos();
        var salida = leer(50, new Periodo(DIA, DIA, null));
        assertThat(salida.movimientos()).hasSize(3);
        assertThat(salida.siguiente()).isEmpty();
        assertThat(leer(50, Periodo.TODO).movimientos()).hasSize(5);
    }

    @Test
    @DisplayName("cuadre: por paginas no se repite ni se pierde ninguno, y la ultima no ofrece otra")
    void porPaginas() {
        conMovimientos();
        var una = leer(2, new Periodo(DIA, DIA, null));
        assertThat(una.movimientos()).hasSize(2);
        var otra = leer(2, new Periodo(DIA, DIA, una.siguiente().orElseThrow()));
        assertThat(otra.movimientos()).hasSize(1);
        assertThat(otra.siguiente()).isEmpty();
        assertThat(java.util.stream.Stream.concat(una.movimientos().stream(), otra.movimientos().stream())
                        .map(ConsultarMovimientosBilletera.Movimiento::id))
                .doesNotHaveDuplicates()
                .hasSize(3);
    }

    @Test
    @DisplayName("rechaza: un periodo al reves, y el cursor de otra cuenta no muestra nada")
    void invalido() {
        conMovimientos();
        assertThatThrownBy(() -> leer(10, new Periodo(DIA, DIA.minusDays(1), null)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU13-02"));
        UUID ajeno = leer(1, Periodo.TODO).movimientos().get(0).id();
        conMovimientos();
        assertThat(leer(10, new Periodo(null, null, ajeno)).movimientos()).isEmpty();
    }
}
