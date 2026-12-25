package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Entrada;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Salida;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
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

        assertThatThrownBy(
                        () -> transaccion.execute(t -> campanaCU.aprobar(nueva.campanaPublicitariaId(), operaciones)))
                .satisfies(e -> assertThat(raizDe(e)).contains("excede lo disponible del mes"));
    }

    @Test
    @DisplayName(
            "concurrencia · R-PUB-02 · ocho vistas a la vez de dos campanas de la misma cuenta: entra una y el limite no se pasa")
    void elLimiteMensualAguantaLaCarrera() throws Exception {
        campanaEnAire("1.00", "1.00", "20.00", "CPM");
        UUID otroEspacio =
                fixtura.espacio("ESP-" + UUID.randomUUID().toString().substring(0, 8), "BANNER_INICIO", 3, true);
        var otra = transaccion.execute(
                t -> campanaCU.crear(campana("1.00", "1.00", "20.00", "CPM", otroEspacio), operaciones));
        transaccion.execute(t -> campanaCU.aprobar(otra.campanaPublicitariaId(), operaciones));
        UUID conjunto = dsl.fetchOne(
                        "SELECT id FROM publicidad.conjunto_anuncios WHERE campana_publicitaria_id = ?",
                        otra.campanaPublicitariaId())
                .get(0, UUID.class);
        transaccion.execute(t -> entregaCU.programar(conjunto, fixtura.piezaAprobada(anuncianteId), operaciones));
        limiteMensual("0.03");
        var largada = new CountDownLatch(1);
        var mostradas = new AtomicInteger();

        try (var piscina = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 8; i++) {
                UUID espacio = i % 2 == 0 ? espacioId : otroEspacio;
                piscina.submit(() -> {
                    largada.await();
                    var vista = transaccion.execute(t -> entregaCU.entregar(new Entrada(espacio, null), operaciones));
                    return vista.impresionId() == null ? 0 : mostradas.incrementAndGet();
                });
            }
            largada.countDown();
        }

        assertThat(mostradas).hasValue(1);
        assertThat(consumidoDelMes()).isEqualByComparingTo("0.02");
        assertThat(cobradoEnVistas()).isEqualByComparingTo("0.02");
    }

    @Test
    @DisplayName(
            "cuadre: lo gastado, la suma de las vistas y la factura coinciden, y la factura no pasa el limite mensual")
    void laFacturaNoPasaElLimite() {
        var enAire = campanaEnAire("1.00", "1.00", "15.00", "CPM");
        limiteMensual("0.05");
        while (mostrar().impresionId() != null) {
            assertThat(consumidoDelMes()).isLessThanOrEqualTo(new BigDecimal("0.05"));
        }

        assertThat(consumidoDelMes()).isEqualByComparingTo("0.0450");
        assertThat(consumido(enAire.campanaId())).isEqualByComparingTo("0.0450");
        assertThat(cobradoEnVistas()).isEqualByComparingTo("0.0450");
        // Se redondea una sola vez, al facturar: 0,0450 son 0,05, que es justo el limite.
        String mes = YearMonth.now(Reloj.ZONA).toString();
        var factura = transaccion.execute(t ->
                liquidacionCU.liquidar(new CU114LiquidarPublicidad.Entrada(cuentaId, mes, null, null), operaciones));
        assertThat(factura.montoTotal()).isEqualByComparingTo("0.05");
    }

    @Test
    @DisplayName("fuera de orden: un cargo del mes anterior que llega tarde no entra ni borra lo contado del mes nuevo")
    void elMesNoRetrocede() {
        campanaEnAire("1.00", "1.00", "20.00", "CPM");
        dsl.execute(
                "UPDATE publicidad.cuenta_publicitaria SET mes_consumido = '2999-01', saldo_consumido_mes = 0.7000 WHERE id = ?",
                cuentaId);

        assertThatThrownBy(this::mostrar).satisfies(e -> assertThat(raizDe(e)).contains("limite mensual"));
        assertThat(consumidoDelMes()).isEqualByComparingTo("0.70");
        assertThat(cobradoEnVistas()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName(
            "rechaza cobrar mas que lo del dia: seis toques a la vez de 5,00 con 5,00 por dia guardan los seis y cobran uno")
    void losToquesNoPasanLoDelDia() throws Exception {
        var enAire = campanaEnAire("30.00", "5.00", "5.00", "CPC");
        var vistas = java.util.stream.Stream.generate(this::mostrar).limit(6).toList();
        var largada = new CountDownLatch(1);

        try (var piscina = Executors.newFixedThreadPool(6)) {
            var toques = vistas.stream()
                    .map(v -> piscina.submit(() -> {
                        largada.await();
                        return transaccion.execute(t -> entregaCU.registrarClic(v.impresionId(), operaciones));
                    }))
                    .toList();
            largada.countDown();
            for (var toque : toques) {
                assertThat(toque.get().clicId()).isNotNull();
            }
        }

        assertThat(consumido(enAire.campanaId())).isEqualByComparingTo("5.00");
        assertThat(consumidoDelMes()).isEqualByComparingTo("5.00");
        assertThat(estado(enAire.campanaId())).isEqualTo("ACTIVA");
        assertThat(mostrar().impresionId()).as("hoy ya no paga otro toque").isNull();
    }

    private BigDecimal cobradoEnVistas() {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT COALESCE(SUM(i.costo), 0) FROM publicidad.impresion_anuncio i
                          JOIN publicidad.anuncio a ON a.id = i.anuncio_id
                          JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                          JOIN publicidad.campana_publicitaria c ON c.id = cj.campana_publicitaria_id
                         WHERE c.cuenta_publicitaria_id = ?
                        """,
                        cuentaId)
                .get(0, BigDecimal.class);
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
