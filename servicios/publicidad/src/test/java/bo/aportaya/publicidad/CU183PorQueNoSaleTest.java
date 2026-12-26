package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-183 · un anuncio aprobado que hoy no lo ve nadie lo dice, con el motivo. */
class CU183PorQueNoSaleTest extends EscenarioDeAnuncios {

    @Test
    @DisplayName("Dado un lugar con todos sus anuncios · Cuando se aprueba uno más · Entonces su ficha dice que espera"
            + " lugar, y deja de decirlo cuando se libera uno")
    void esperaLugar() {
        UUID primero = enElAire(pedido());
        UUID segundo = enElAire(pedido());
        dslFixtura.execute(
                "UPDATE publicidad.espacio_publicitario SET capacidad_maxima_simultanea = 1 WHERE codigo LIKE 'INI-%' AND activo");
        assertThat(noSale(segundo)).as("todavia nadie ocupa el lugar").isEmpty();
        marcarEnEntrega(primero);

        assertThat(noSale(primero)).isEmpty();
        assertThat(noSale(segundo)).isEqualTo("SIN_LUGAR");

        comoServicio(() -> gestion.pausar(primero, true, operadora));
        assertThat(noSale(primero)).as("la pausa ya la dice el estado").isEmpty();
        assertThat(noSale(segundo)).isEmpty();
    }

    @Test
    @DisplayName("rechaza decir que sale un anuncio que empieza otro dia, que ya termino o sin saldo del mes")
    void losOtrosMotivos() {
        var otroDia = pedido();
        otroDia.inicio = OffsetDateTime.now().plusDays(2);
        UUID despues = enElAire(otroDia);
        assertThat(noSale(despues)).isEqualTo("EMPIEZA_DESPUES");

        UUID anuncio = enElAire(pedido());
        dslFixtura.execute(
                """
                UPDATE publicidad.cuenta_publicitaria SET limite_gasto_mensual = 10.00, saldo_consumido_mes = 9.9900,
                mes_consumido = to_char(now() AT TIME ZONE 'America/La_Paz', 'YYYY-MM') WHERE id = ?
                """,
                cuentaId);
        assertThat(noSale(anuncio)).isEqualTo("LIMITE_DEL_MES");

        dslFixtura.execute(
                """
                UPDATE publicidad.campana_publicitaria SET fecha_inicio = now() - interval '9 days',
                fecha_fin = now() - interval '1 day' WHERE id = ?
                """,
                anuncio);
        assertThat(noSale(anuncio)).isEqualTo("TERMINO");
    }

    private void marcarEnEntrega(UUID campanaId) {
        dslFixtura.execute(
                """
                UPDATE publicidad.anuncio SET estado = 'EN_ENTREGA' WHERE conjunto_anuncios_id IN
                (SELECT id FROM publicidad.conjunto_anuncios WHERE campana_publicitaria_id = ?)
                """,
                campanaId);
    }

    private String noSale(UUID campanaId) {
        return comoServicio(() -> gestion.ver(campanaId, operadora)).noSalePor().orElse("");
    }
}
