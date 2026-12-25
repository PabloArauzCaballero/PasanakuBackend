package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-139 · comprar (CORR-C H5.S1.M1): idempotencia, stock, precio, plazo y la billetera que rechaza o no responde, contra
 * PostgreSQL real y el doble declarado de nucleo en tres niveles (correcto, limite, invalido).
 */
class CU139CompraAAliadoTest extends BaseDeCompras {

    // ------------------------------------------------------------------ comprar

    @Test
    @DisplayName(
            "Dado un participante con saldo y una oferta a la venta · Cuando confirma la compra dos veces con la misma clave · Entonces queda una sola compra RETENIDA y una sola retención")
    void dobleEnvioMismaCompra() {
        String clave = UUID.randomUUID().toString();
        Vista una = comprar(clave, oferta, "120.00");
        Vista otra = comprar(clave, oferta, "120.00");

        assertThat(otra.compraId()).isEqualTo(una.compraId());
        assertThat(una.estado()).isEqualTo("RETENIDA");
        assertThat(una.venceEn()).isPresent();
        assertThat(nucleo.retenciones).hasSize(1);
        assertThat(stockReservado(oferta)).isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM publicidad.compra_a_aliado WHERE clave_idempotencia = ?", clave))
                .isEqualTo(1);
        System.out.println("IDEMPOTENCIA | comprarAAliado x2 misma clave -> compraId=" + una.compraId() + " / "
                + otra.compraId() + " retenciones en nucleo=" + nucleo.retenciones.size());
    }

    @Test
    @DisplayName(
            "concurrencia: dos envíos simultáneos con la misma clave dejan una sola fila y una sola reserva de stock (la UNIQUE de R-PUB-08 decide)")
    void dobleEnvioConcurrente() throws Exception {
        String clave = UUID.randomUUID().toString();
        var listo = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        List<Future<Object>> futuros = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futuros.add(hilos.submit(() -> {
                listo.await();
                try {
                    return comprar(clave, oferta, "120.00").compraId();
                } catch (RuntimeException e) {
                    return e;
                }
            }));
        }
        listo.countDown();
        List<Object> resultados = new ArrayList<>();
        for (var f : futuros) {
            resultados.add(f.get());
        }
        hilos.shutdown();
        assertThat(contar("SELECT count(*) FROM publicidad.compra_a_aliado WHERE clave_idempotencia = ?", clave))
                .isEqualTo(1);
        assertThat(stockReservado(oferta)).isEqualTo(1);
        // El perdedor ve la violacion de unicidad (el manejador comun la traduce a 409) o la misma compra.
        System.out.println("CONCURRENCIA | comprarAAliado x2 simultaneo -> " + resultados);
        // Reintentar despues devuelve la compra que quedo.
        assertThat(comprar(clave, oferta, "120.00").estado()).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName("rechaza la compra si el precio cambió (AP-CU139-01) y no reserva nada")
    void precioCambio() {
        assertThatThrownBy(() -> comprar(UUID.randomUUID().toString(), oferta, "100.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-01"));
        assertThat(stockReservado(oferta)).isZero();
        assertThat(nucleo.retenciones).isEmpty();
    }

    @Test
    @DisplayName("rechaza la segunda compra con stock de 1 (AP-CU139-03, R-PUB-08): la reserva no pasa del total")
    void sinStock() {
        dslFixtura.execute("UPDATE publicidad.publicacion_comercial SET stock_total = 1 WHERE id = ?", oferta);
        comprar(UUID.randomUUID().toString(), oferta, "120.00");
        assertThatThrownBy(() -> comprar(UUID.randomUUID().toString(), oferta, "120.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-03"));
        assertThat(stockReservado(oferta)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza la oferta con entrega de 7 días y retención de 7 (AP-CU139-05, A-H5-1): nada se reserva")
    void plazoFueraDeLaRetencion() {
        UUID larga = publicacion(socio, fixtura.piezaAprobada(anuncianteDe(socio)), "50.00", 7, null);
        assertThatThrownBy(() -> comprar(UUID.randomUUID().toString(), larga, "50.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-05"));
        assertThat(stockReservado(larga)).isZero();
    }

    @Test
    @DisplayName("rechaza por saldo insuficiente en núcleo (AP-CU139-04): la compra queda RECHAZADA y el stock vuelve")
    void saldoInsuficiente() {
        nucleo.alRetener = BilleteraDeCompras.Resultado.SALDO_INSUFICIENTE;
        String clave = UUID.randomUUID().toString();
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-04"));
        assertThat(estadoPorClave(clave)).isEqualTo("RECHAZADA");
        assertThat(stockReservado(oferta)).isZero();
    }

    @Test
    @DisplayName(
            "reintento: con núcleo caído la compra queda PENDIENTE (503) y el reintento con la misma clave la retiene con la MISMA clave hacia núcleo")
    void nucleoCaidoYReintento() {
        nucleo.alRetener = BilleteraDeCompras.Resultado.NO_DISPONIBLE;
        String clave = UUID.randomUUID().toString();
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00")).isInstanceOf(BilleteraNoDisponible.class);
        assertThat(estadoPorClave(clave)).isEqualTo("PENDIENTE_RETENCION");
        assertThat(stockReservado(oferta)).isEqualTo(1);

        nucleo.alRetener = BilleteraDeCompras.Resultado.HECHO;
        Vista retomada = comprar(clave, oferta, "120.00");
        assertThat(retomada.estado()).isEqualTo("RETENIDA");
        assertThat(stockReservado(oferta)).isEqualTo(1);
        assertThat(nucleo.clavesDeRetencion).hasSize(2).containsOnly(nucleo.clavesDeRetencion.get(0));
        System.out.println("CAIDA | nucleo NO_DISPONIBLE -> compra PENDIENTE_RETENCION, stock reservado 1; reintento"
                + " misma clave -> RETENIDA, clave hacia nucleo identica en los 2 intentos: "
                + nucleo.clavesDeRetencion);
    }

    @Test
    @DisplayName("rechaza la misma clave con otra oferta (AP-CU139-08)")
    void claveDeOtraCompra() {
        String clave = UUID.randomUUID().toString();
        comprar(clave, oferta, "120.00");
        UUID otra = publicacion(socio, fixtura.piezaAprobada(anuncianteDe(socio)), "10.00", 2, null);
        assertThatThrownBy(() -> comprar(clave, otra, "10.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-08"));
    }

    @Test
    @DisplayName(
            "Dada una sucursal inactiva o de otro negocio · Cuando alguien compra para retirar ahí · Entonces recibe AP-CU139-11 y no se reserva stock ni saldo")
    void sucursalDeRetiro() {
        UUID activa = sucursal(socio, "ACTIVA");
        UUID inactiva = sucursal(socio, "INACTIVA");
        UUID ajena = sucursal(fixtura.socio("ACTIVO"), "ACTIVA");
        UUID conStock = publicacion(socio, fixtura.piezaAprobada(anuncianteDe(socio)), "120.00", 3, 5);
        for (UUID mala : java.util.List.of(inactiva, ajena, UUID.randomUUID())) {
            assertThatThrownBy(() -> comprarEn(conStock, mala))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-11"));
        }
        assertThat(stockReservado(conStock)).isZero();
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.compra_a_aliado WHERE publicacion_comercial_id = ?", conStock))
                .isZero();
        Vista compra = comprarEn(conStock, activa);
        assertThat(compra.estado()).isEqualTo("RETENIDA");
        assertThat(compra.sucursal().orElseThrow().id()).isEqualTo(activa);
        assertThat(rechazaLaBase(
                        "UPDATE publicidad.compra_a_aliado SET sucursal_socio_id = NULL WHERE id = ?",
                        compra.compraId()))
                .contains("R-PUB-17");
    }
}
