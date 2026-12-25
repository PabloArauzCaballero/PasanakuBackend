package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** Condicion 102 · los bordes de la carga manual, con el rol real. */
class CotizacionManualRepositorioTest extends BaseDeCotizacionManual {

    @Test
    @DisplayName("limite: hoy y hace cinco dias se admiten; mañana y hace seis no (AP-CU30-09)")
    void fechas() {
        assertThat(codigoDe(() -> pedir(hoy.plusDays(1), "6.97", UUID.randomUUID(), una)))
                .isEqualTo("AP-CU30-09");
        assertThat(codigoDe(() -> pedir(hoy.minusDays(6), "6.97", UUID.randomUUID(), una)))
                .isEqualTo("AP-CU30-09");
        assertThat(pedir(hoy.minusDays(5), "6.97", UUID.randomUUID(), una).estado())
                .isEqualTo("PEDIDA");
        assertThat(pedir(hoy, "6.97", UUID.randomUUID(), una).estado()).isEqualTo("PEDIDA");
    }

    @Test
    @DisplayName("con la oficial de ese dia no se pide ni se autoriza (AP-CU30-08); la de otro dia no estorba")
    void conOficial() {
        var ayer = pedir(hoy.minusDays(1), "6.97", UUID.randomUUID(), una);
        var pedida = pedir(hoy, "6.97", UUID.randomUUID(), una);
        cargaDeHoy("12,10").cargar(traza());
        assertThat(codigoDe(() -> autorizar(pedida.id(), otra))).isEqualTo("AP-CU30-08");
        assertThat(rechazar(pedida.id(), "Ya esta la oficial", otra).estado()).isEqualTo("RECHAZADA");
        assertThat(codigoDe(() -> pedir(hoy, "6.97", UUID.randomUUID(), una))).isEqualTo("AP-CU30-08");
        assertThat(autorizar(ayer.id(), otra).estado()).isEqualTo("AUTORIZADA");
    }

    @Test
    @DisplayName(
            "un solo pedido vivo por dia; repetir la clave devuelve el mismo, y la clave de otro pedido se rechaza")
    void unoVivoYReintento() {
        UUID clave = UUID.randomUUID();
        var primera = pedir(hoy, "6.97", clave, una);
        assertThat(pedir(hoy, "6.970", clave, una).id()).isEqualTo(primera.id());
        assertThat(codigoDe(() -> pedir(hoy, "7.00", clave, una))).isEqualTo("AP-CU30-07");
        assertThat(codigoDe(() -> pedir(hoy, "6.97", clave, otra))).isEqualTo("AP-CU30-07");
        assertThat(codigoDe(() -> pedir(hoy, "7.00", UUID.randomUUID(), otra))).isEqualTo("AP-CU30-12");
        rechazar(primera.id(), "No coincide con el boletin", otra);
        assertThat(pedir(hoy, "7.00", UUID.randomUUID(), una).estado()).isEqualTo("PEDIDA");
    }

    @Test
    @DisplayName(
            "resuelta no cambia: repetir la misma firma devuelve lo mismo; otra resolucion, u otra persona, se rechaza")
    void resuelta() {
        var pedida = pedir(hoy, "6.97", UUID.randomUUID(), una);
        var autorizada = autorizar(pedida.id(), otra);
        assertThat(autorizar(pedida.id(), otra)).isEqualTo(autorizada);
        assertThat(enElCatalogo("MANUAL")).isEqualTo(1);
        assertThat(codigoDe(() -> rechazar(pedida.id(), "Me arrepenti del valor", otra)))
                .isEqualTo("AP-CU30-11");
        assertThat(codigoDe(() -> autorizar(pedida.id(), tesoreria()))).isEqualTo("AP-CU30-11");
        assertThat(codigoDe(() -> autorizar(UUID.randomUUID(), otra))).isEqualTo("AP-CU30-11");
        assertThat(rechazaLaBase("UPDATE tarifas.cotizacion_manual SET bolivianos_por_dolar = 1"))
                .contains("R-TAR-28");
        assertThat(rechazaLaBase("DELETE FROM tarifas.cotizacion_manual")).contains("R-TAR-28");
    }

    @Test
    @DisplayName("el panorama trae la oficial con su vigencia y las cargas, la mas nueva primero")
    void panorama() {
        pedir(hoy.minusDays(2), "6.97", UUID.randomUUID(), una);
        pedir(hoy, "6.98", UUID.randomUUID(), una);
        var sinOficial = comoServicio(() -> cotizaciones.panorama(otra));
        assertThat(sinOficial.oficial()).isEmpty();
        assertThat(sinOficial.cargadas()).extracting(c -> c.fecha()).containsExactly(hoy, hoy.minusDays(2));
        cargaDeHoy("12,10").cargar(traza());
        assertThat(comoServicio(() -> cotizaciones.panorama(otra))
                        .oficial()
                        .orElseThrow()
                        .tasa())
                .isEqualByComparingTo("12.10");
    }

    @RepeatedTest(5)
    @DisplayName("dos personas resuelven a la vez: una sola resolucion y una sola fila en el catalogo")
    void aLaVez() throws Exception {
        var pedida = pedir(hoy, "6.97", UUID.randomUUID(), una);
        var tercera = tesoreria();
        var largada = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var tareas = new ArrayList<java.util.concurrent.Future<String>>();
            for (var quien : java.util.List.of(otra, tercera)) {
                tareas.add(hilos.submit(() -> {
                    largada.await(20, TimeUnit.SECONDS);
                    return codigoDe(() -> autorizar(pedida.id(), quien));
                }));
            }
            var salidas = new ArrayList<String>();
            for (var tarea : tareas) {
                salidas.add(tarea.get(60, TimeUnit.SECONDS));
            }
            assertThat(salidas).containsExactlyInAnyOrder("sin rechazo", "AP-CU30-11");
        }
        assertThat(enElCatalogo("MANUAL")).isEqualTo(1);
    }
}
