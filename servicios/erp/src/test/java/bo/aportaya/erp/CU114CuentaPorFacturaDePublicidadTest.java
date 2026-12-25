package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CuentaPorFacturaDePublicidad;
import bo.aportaya.erp.aplicacion.CuentaPorFacturaDePublicidad.FacturaGenerada;
import bo.aportaya.erp.aplicacion.CuentaPorFacturaDePublicidad.Resultado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-114 → CU-104 · una cuenta por cobrar por factura de publicidad, con el rol {@code svc_erp} y PostgreSQL real. */
class CU114CuentaPorFacturaDePublicidadTest extends BaseDeErp {

    private static CuentaPorFacturaDePublicidad conPlazo(int dias) {
        return new CuentaPorFacturaDePublicidad(new Datos(dsl), cobroCU, Reloj.delSistema(), "erp", dias);
    }

    private static Resultado abrir(UUID evento, UUID factura) {
        var hecho = new FacturaGenerada(evento, factura, new BigDecimal("125.50"), Moneda.BOB);
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            return conPlazo(30).abrir(hecho, sistema);
        });
    }

    private int cuentas(UUID factura) {
        return contar(
                """
                SELECT count(*)::int FROM erp.cuenta_por_cobrar
                 WHERE origen_tipo = 'FACTURA_PUBLICIDAD' AND origen_id = ? AND monto = 125.50 AND moneda = 'BOB'
                   AND estado = 'PENDIENTE' AND fecha_vencimiento = ?::date
                """,
                factura,
                LocalDate.now(Reloj.ZONA).plusDays(30).toString());
    }

    @Test
    @DisplayName("Correcto: abre la cuenta con el importe, la moneda y el plazo, y sin asiento (nace al cobrar)")
    void abre() {
        UUID factura = UUID.randomUUID();
        assertThat(abrir(UUID.randomUUID(), factura)).isEqualTo(Resultado.ABIERTA);
        assertThat(cuentas(factura)).isEqualTo(1);
    }

    @Test
    @DisplayName("Limite: el mismo mensaje dos veces, y la misma factura en otro mensaje, dejan una sola cuenta")
    void repetido() {
        UUID factura = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        abrir(evento, factura);
        assertThat(abrir(evento, factura)).isEqualTo(Resultado.YA_TIENE_CUENTA);
        assertThat(abrir(UUID.randomUUID(), factura)).isEqualTo(Resultado.YA_TIENE_CUENTA);
        assertThat(cuentas(factura)).isEqualTo(1);
    }

    @Test
    @DisplayName("Limite: la misma factura en dos mensajes a la vez deja una sola cuenta")
    void aLaVez() throws Exception {
        UUID factura = UUID.randomUUID();
        var barrera = new CyclicBarrier(2);
        Callable<Resultado> uno = () -> {
            barrera.await();
            return abrir(UUID.randomUUID(), factura);
        };
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var resultados = hilos.invokeAll(List.of(uno, uno));
            assertThat(List.of(resultados.get(0).get(), resultados.get(1).get()))
                    .containsExactlyInAnyOrder(Resultado.ABIERTA, Resultado.YA_TIENE_CUENTA);
        }
        assertThat(cuentas(factura)).isEqualTo(1);
    }

    private static UUID aMano(UUID factura) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            return cobroCU.abrir(
                    new bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta(
                            "FACTURA_PUBLICIDAD",
                            factura,
                            null,
                            new BigDecimal("125.50"),
                            "BOB",
                            LocalDate.now(Reloj.ZONA).plusDays(30)),
                    ContextoSesion.deSistema(
                            UUID.randomUUID(), new Traza(UUID.randomUUID().toString())));
        });
    }

    @Test
    @DisplayName(
            "rechaza · R-CTB-12 · una cuenta por factura, la abra quien la abra: a mano y despues el evento, o al reves")
    void aManoYPorEvento() {
        UUID primeroAMano = UUID.randomUUID();
        aMano(primeroAMano);
        assertThat(abrir(UUID.randomUUID(), primeroAMano)).isEqualTo(Resultado.YA_TIENE_CUENTA);
        assertThat(cuentas(primeroAMano)).isEqualTo(1);

        UUID primeroElEvento = UUID.randomUUID();
        abrir(UUID.randomUUID(), primeroElEvento);
        assertThatThrownBy(() -> aMano(primeroElEvento)).hasMessageContaining("ya tiene su cuenta");
        assertThat(cuentas(primeroElEvento)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia · R-CTB-12 · una cuenta por factura: a mano y por evento a la vez, veinte veces, siempre queda una")
    void aManoYPorEventoALaVez() throws Exception {
        for (int i = 0; i < 20; i++) {
            UUID factura = UUID.randomUUID();
            var barrera = new CyclicBarrier(2);
            try (var hilos = Executors.newFixedThreadPool(2)) {
                hilos.invokeAll(List.<Callable<Object>>of(
                        () -> {
                            barrera.await();
                            return abrir(UUID.randomUUID(), factura);
                        },
                        () -> {
                            barrera.await();
                            return aMano(factura);
                        }));
            }
            assertThat(cuentas(factura)).as("intento " + i).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("Invalido: un plazo negativo no arranca")
    void plazoInvalido() {
        assertThatThrownBy(() -> conPlazo(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
