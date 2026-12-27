package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Entrada;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Salida;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-113 · con cobro por toque: el dia, el limite del mes y un solo cobro por vista servida. */
class CU113TopesPorToqueTest extends EscenarioDeTopes {

    @Test
    @DisplayName(
            "rechaza cobrar mas que lo del dia: 120 toques en carrera de 1,00 con 50,00 por dia se guardan todos y se cobran 50")
    void losToquesNoPasanLoDelDia() throws Exception {
        var enAire = campanaEnAire("500.00", "50.00", "1.00", "CPC");
        var vistas = Stream.generate(this::mostrar)
                .limit(120)
                .map(Salida::impresionId)
                .toList();

        tocarALaVez(vistas);

        assertThat(toques(enAire.campanaId())).isEqualTo(120);
        assertThat(toquesCobrados(enAire.campanaId())).isEqualTo(50);
        assertThat(consumido(enAire.campanaId())).isEqualByComparingTo("50.00");
        assertThat(consumidoDelMes()).isEqualByComparingTo("50.00");
        assertThat(estado(enAire.campanaId())).isEqualTo("ACTIVA");
        assertThat(mostrar().impresionId()).as("hoy ya no paga otro toque").isNull();
    }

    @Test
    @DisplayName("rechaza · R-PUB-44 · cobrar dos toques de la misma vista: veinte a la vez se guardan y se cobra uno")
    void unSoloCobroPorVista() throws Exception {
        var enAire = campanaEnAire("500.00", "50.00", "1.00", "CPC");
        UUID vista = mostrar().impresionId();

        tocarALaVez(Collections.nCopies(20, vista));

        assertThat(toques(enAire.campanaId())).isEqualTo(20);
        assertThat(toquesCobrados(enAire.campanaId())).isEqualTo(1);
        assertThat(consumido(enAire.campanaId())).isEqualByComparingTo("1.00");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO publicidad.clic_anuncio (impresion_id, clic_en, costo, moneda)
                        VALUES (?, now(), 1.0000, 'BOB')
                        """,
                        vista))
                .contains("uq_clic_anuncio_vista_cobrada");
    }

    @Test
    @DisplayName("fuera de orden: el dia de un toque es el dia de La Paz en que se toca, no el de la vista")
    void elDiaEsElDelToque() {
        campanaEnAire("500.00", "3.00", "3.00", "CPC");
        var medianoche =
                LocalDate.now(Reloj.ZONA).plusDays(1).atStartOfDay(Reloj.ZONA).toInstant();
        var antes = entregaCon(Reloj.fijo(medianoche.minusSeconds(30)));
        var despues = entregaCon(Reloj.fijo(medianoche.plusSeconds(30)));
        var vistas = Stream.generate(
                        () -> transaccion.execute(t -> antes.entregar(new Entrada(espacioId, null), operaciones)))
                .limit(4)
                .map(Salida::impresionId)
                .toList();

        assertThat(tocar(antes, vistas.get(0))).isEqualByComparingTo("3.00");
        assertThat(tocar(antes, vistas.get(1))).as("lo de hoy ya se gasto").isEqualByComparingTo("0");
        assertThat(tocar(despues, vistas.get(2))).as("es otro dia").isEqualByComparingTo("3.00");
        assertThat(tocar(despues, vistas.get(3))).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("rechaza cobrar un toque que pasa el limite mensual: la persona llega igual y no se cobra")
    void elToqueQuePasaElLimiteNoSeCobra() throws Exception {
        var enAire = campanaEnAire("30.00", "30.00", "3.00", "CPC");
        var vistas = List.of(
                mostrar().impresionId(), mostrar().impresionId(), mostrar().impresionId());
        limiteMensual("5.00");

        tocarALaVez(vistas);

        assertThat(toques(enAire.campanaId())).isEqualTo(3);
        assertThat(toquesCobrados(enAire.campanaId())).isEqualTo(1);
        assertThat(consumido(enAire.campanaId())).isEqualByComparingTo("3.00");
        assertThat(consumidoDelMes()).isEqualByComparingTo("3.00");
    }

    @Test
    @DisplayName("rechaza cobrar un toque que pasa el total de la campana: la persona llega igual y no se cobra")
    void elToqueQuePasaElTotalNoSeCobra() throws Exception {
        var enAire = campanaEnAire("5.00", "5.00", "3.00", "CPC");
        var vistas = List.of(
                mostrar().impresionId(), mostrar().impresionId(), mostrar().impresionId());
        dsl.execute(
                "UPDATE publicidad.conjunto_anuncios SET presupuesto_diario = 100 WHERE campana_publicitaria_id = ?",
                enAire.campanaId());

        tocarALaVez(vistas);

        assertThat(toques(enAire.campanaId())).isEqualTo(3);
        assertThat(toquesCobrados(enAire.campanaId())).isEqualTo(1);
        assertThat(consumido(enAire.campanaId())).isEqualByComparingTo("3.00");
        assertThat(estado(enAire.campanaId())).isEqualTo("FINALIZADA");
    }

    @Test
    @DisplayName(
            "fuera de orden: un toque del mes anterior que llega tarde se guarda, no se cobra y no toca el mes nuevo")
    void elToqueAtrasadoNoSeCobra() {
        var enAire = campanaEnAire("30.00", "30.00", "3.00", "CPC");
        var vista = mostrar().impresionId();
        dsl.execute(
                "UPDATE publicidad.cuenta_publicitaria SET mes_consumido = '2999-01', saldo_consumido_mes = 0.7000 WHERE id = ?",
                cuentaId);

        assertThat(tocar(entregaCU, vista)).isEqualByComparingTo("0");
        assertThat(toques(enAire.campanaId())).isEqualTo(1);
        assertThat(consumidoDelMes()).isEqualByComparingTo("0.70");
    }

    @Test
    @DisplayName("rechaza mostrar un anuncio por toque cuando lo del dia ya no paga otro toque")
    void porToqueTambienTieneTopeDiario() {
        campanaEnAire("30.00", "5.00", "3.00", "CPC");
        var vista = mostrar();
        transaccion.execute(t -> entregaCU.registrarClic(vista.impresionId(), operaciones));

        assertThat(mostrar().impresionId()).isNull();
    }

    private BigDecimal tocar(CU113EntregarAnuncio entrega, UUID vista) {
        return transaccion
                .execute(t -> entrega.registrarClic(vista, operaciones))
                .costo();
    }

    private void tocarALaVez(List<UUID> vistas) throws Exception {
        var largada = new CountDownLatch(1);
        try (var piscina = Executors.newFixedThreadPool(40)) {
            var toques = vistas.stream()
                    .map(v -> piscina.submit(() -> {
                        largada.await();
                        return transaccion.execute(t -> entregaCU.registrarClic(v, operaciones));
                    }))
                    .toList();
            largada.countDown();
            for (var toque : toques) {
                assertThat(toque.get().clicId()).isNotNull();
            }
        }
    }

    private int toques(UUID campanaId) {
        return contarToques(campanaId, new BigDecimal("-1"));
    }

    private int toquesCobrados(UUID campanaId) {
        return contarToques(campanaId, BigDecimal.ZERO);
    }

    private int contarToques(UUID campanaId, BigDecimal costoMayorA) {
        return contar(
                """
                SELECT count(*)::int FROM publicidad.clic_anuncio cl
                  JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id
                  JOIN publicidad.anuncio a ON a.id = i.anuncio_id
                  JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                 WHERE cj.campana_publicitaria_id = ? AND cl.costo > ?
                """,
                campanaId,
                costoMayorA);
    }
}
