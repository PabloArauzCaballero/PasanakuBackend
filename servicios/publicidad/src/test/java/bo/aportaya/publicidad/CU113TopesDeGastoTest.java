package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Entrada;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Salida;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-113 · los tres topes de quien anuncia: el total de la campana, lo del dia y el limite mensual de su cuenta. */
class CU113TopesDeGastoTest extends EscenarioDeCampana {

    @Test
    @DisplayName("rechaza redondear lo gastado: tres vistas de 0,0040 suman 0,0120 y no cero")
    void loGastadoNoSeRedondea() {
        var enAire = campanaEnAire("1.00", "1.00", "4.00", "CPM");
        mostrar();
        mostrar();
        mostrar();

        assertThat(consumido(enAire.campanaId())).isEqualByComparingTo("0.0120");
        assertThat(consumidoDelMes()).isEqualByComparingTo("0.0120");
    }

    @Test
    @DisplayName("rechaza seguir compitiendo con un resto que no paga una vista: termina y deja el lugar a otra")
    void elRestoQueNoAlcanzaTerminaLaCampana() {
        var chica = campanaEnAire("0.05", "0.05", "20.00", "CPM");
        mostrar();
        mostrar();

        assertThat(consumido(chica.campanaId())).isEqualByComparingTo("0.04");
        assertThat(estado(chica.campanaId())).isEqualTo("FINALIZADA");
        assertThat(mostrar().impresionId()).isNull();
        var otra = campanaEnAire("1.00", "1.00", "10.00", "CPM");
        assertThat(mostrar().anuncioId()).isEqualTo(otra.anuncioId());
    }

    @Test
    @DisplayName(
            "rechaza · R-PUB-02 · gastar mas que el limite mensual, aunque sean dos campanas y a cada una le quede")
    void elLimiteMensualFrenaATodasLasCampanas() {
        var una = campanaEnAire("1.00", "1.00", "20.00", "CPM");
        var otra = campanaEnAire("1.00", "1.00", "20.00", "CPM");
        limiteMensual("0.05");
        mostrar();
        mostrar();

        assertThat(mostrar().impresionId()).isNull();
        assertThat(consumidoDelMes()).isEqualByComparingTo("0.04");
        assertThat(estado(una.campanaId())).isEqualTo("ACTIVA");
        assertThat(estado(otra.campanaId())).isEqualTo("ACTIVA");

        // El mes siguiente vuelve a tener su limite entero, sin que nadie lo ponga en cero.
        dsl.execute("UPDATE publicidad.cuenta_publicitaria SET mes_consumido = '2020-01' WHERE id = ?", cuentaId);
        assertThat(mostrar().impresionId()).isNotNull();
        assertThat(consumidoDelMes()).isEqualByComparingTo("0.02");
    }

    @Test
    @DisplayName("rechaza · R-PUB-02 · un toque que pasa el limite mensual no se registra ni se cobra")
    void elToqueQuePasaElLimiteNoSeCobra() {
        var enAire = campanaEnAire("30.00", "30.00", "3.00", "CPC");
        var primera = mostrar();
        var segunda = mostrar();
        limiteMensual("5.00");
        transaccion.execute(t -> entregaCU.registrarClic(primera.impresionId(), operaciones));

        assertThatThrownBy(() -> transaccion.execute(t -> entregaCU.registrarClic(segunda.impresionId(), operaciones)))
                .satisfies(e -> assertThat(raizDe(e)).contains("limite mensual"));
        assertThat(consumido(enAire.campanaId())).isEqualByComparingTo("3.00");
        assertThat(consumidoDelMes()).isEqualByComparingTo("3.00");
    }

    @Test
    @DisplayName("rechaza mostrar un anuncio por toque cuando lo del dia ya no paga otro toque")
    void porToqueTambienTieneTopeDiario() {
        campanaEnAire("30.00", "5.00", "3.00", "CPC");
        var vista = mostrar();
        transaccion.execute(t -> entregaCU.registrarClic(vista.impresionId(), operaciones));

        assertThat(mostrar().impresionId()).isNull();
    }

    @Test
    @DisplayName(
            "rechaza · R-PUB-02 · aprobar una campana que no entra en lo que queda del mes, contando lo gastado de verdad")
    void aprobarMiraLoGastadoEsteMes() {
        campanaEnAire("6.00", "6.00", "3.00", "CPC");
        transaccion.execute(t -> entregaCU.registrarClic(mostrar().impresionId(), operaciones));
        limiteMensual("8.00");
        var nueva = transaccion.execute(t -> campanaCU.crear(campana("6.00", "6.00", "3.00", "CPC"), operaciones));

        assertThatThrownBy(() -> transaccion.execute(t -> campanaCU.aprobar(nueva.campanaPublicitariaId(), aprobadora)))
                .satisfies(e -> assertThat(raizDe(e)).contains("excede lo disponible del mes"));
    }

    private Salida mostrar() {
        return transaccion.execute(t -> entregaCU.entregar(new Entrada(espacioId, null), operaciones));
    }

    private void limiteMensual(String monto) {
        dsl.execute(
                "UPDATE publicidad.cuenta_publicitaria SET limite_gasto_mensual = ? WHERE id = ?",
                new BigDecimal(monto),
                cuentaId);
    }

    private BigDecimal consumido(UUID campanaId) {
        return dsl.fetchOne("SELECT presupuesto_consumido FROM publicidad.campana_publicitaria WHERE id = ?", campanaId)
                .get(0, BigDecimal.class);
    }

    private BigDecimal consumidoDelMes() {
        return dsl.fetchOne("SELECT saldo_consumido_mes FROM publicidad.cuenta_publicitaria WHERE id = ?", cuentaId)
                .get(0, BigDecimal.class);
    }

    private String estado(UUID campanaId) {
        return dsl.fetchOne("SELECT estado FROM publicidad.campana_publicitaria WHERE id = ?", campanaId)
                .get(0, String.class);
    }
}
