package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.IndicadoresDeLaTienda;
import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · VENDIDO_EN_LA_TIENDA sale del mayor y cuadra con la consulta directa. */
class CUIndicadoresDeLaTiendaTest extends BaseDePagoAlAliado {

    @Test
    @DisplayName("cuadre: lo pagado a comercios hoy es la suma del debe de sus asientos en el mayor, por moneda")
    void vendido() {
        pagar("pago-tienda", retencion, publicidad);
        var hoy = PeriodoDeTablero.dia(Reloj.delSistema().hoy());
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));

        var calculados = transaccion.execute(t -> new Datos(dsl)
                .conContexto(sistema, d -> new IndicadoresDeLaTienda(new IndicadoresDelMayorRepositorio())
                        .calcular(d, hoy)));

        var bob = calculados.stream()
                .filter(c -> c.indicador().moneda() == Moneda.BOB)
                .findFirst()
                .orElseThrow();
        // Los asientos de compra y, restando, sus contra-asientos del mismo dia: otras pruebas reversan compras hoy.
        var directo = dslFixtura.fetchOne(
                """
                SELECT SUM(x.signo * m.debe), count(DISTINCT x.id)
                  FROM (SELECT a.id, 1 AS signo, a.fecha FROM nucleo_financiero.asiento_contable a
                          JOIN nucleo_financiero.transaccion_billetera t ON t.id = a.origen_id
                         WHERE t.tipo = 'COMPRA_A_ALIADO' AND a.estado = 'CONFIRMADO'
                        UNION ALL
                        SELECT r.id, -1, r.fecha FROM nucleo_financiero.asiento_contable r
                          JOIN nucleo_financiero.asiento_contable a ON a.id = r.asiento_reversa_id
                          JOIN nucleo_financiero.transaccion_billetera t ON t.id = a.origen_id
                         WHERE t.tipo = 'COMPRA_A_ALIADO') x
                  JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = x.id AND m.moneda = 'BOB'
                 WHERE (x.fecha AT TIME ZONE 'America/La_Paz')::date = ?::date
                """,
                hoy.codigo());
        assertThat(bob.indicador().valor()).isEqualByComparingTo(directo.get(0, BigDecimal.class));
        assertThat(bob.indicador().muestra()).isEqualTo(directo.get(1, Long.class));
        assertThat(bob.personas().total()).isPositive();
        assertThat(calculados)
                .filteredOn(c -> c.indicador().moneda() == null || c.indicador().moneda() == Moneda.USD)
                .allSatisfy(c -> assertThat(c.indicador().valor()).isNull());
    }
}
