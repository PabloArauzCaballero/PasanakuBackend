package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CuentaPorFacturaDePublicidad;
import bo.aportaya.erp.aplicacion.CuentaPorFacturaDePublicidad.FacturaGenerada;
import bo.aportaya.erp.aplicacion.CuentaPorFacturaDePublicidad.Resultado;
import bo.aportaya.erp.infraestructura.CobranzasRepositorio;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-114 → CU-104 · una cuenta por cobrar por factura de publicidad, con el rol {@code svc_erp} y PostgreSQL real. */
class CU114CuentaPorFacturaDePublicidadTest extends BaseDeErp {

    private static CuentaPorFacturaDePublicidad conPlazo(int dias) {
        return new CuentaPorFacturaDePublicidad(
                new Datos(dsl), cobroCU, new CobranzasRepositorio(), Reloj.delSistema(), "erp", dias);
    }

    private static Resultado abrir(UUID evento, UUID factura) {
        return abrir(evento, factura, "125.50");
    }

    private static Resultado abrir(UUID evento, UUID factura, String monto) {
        var hecho = new FacturaGenerada(evento, factura, new BigDecimal(monto), Moneda.BOB);
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            return conPlazo(30).abrir(hecho, sistema);
        });
    }

    private static UUID facturada() {
        return fixtura.facturaDePublicidad(UUID.randomUUID(), "125.50", "BOB");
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
    @DisplayName("Correcto: abre la cuenta con el importe, la moneda y el plazo, y la informa al libro una vez")
    void abre() {
        UUID factura = facturada();
        assertThat(abrir(UUID.randomUUID(), factura)).isEqualTo(Resultado.ABIERTA);
        assertThat(cuentas(factura)).isEqualTo(1);
        assertThat(abrir(UUID.randomUUID(), factura)).isEqualTo(Resultado.YA_TIENE_CUENTA);
        // R-CTB-52 y 53: la abrio el proceso, y su hecho contable sale en la misma transaccion, uno solo.
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM erp.cuenta_por_cobrar c
                          JOIN erp.evento_dominio e ON e.agregado_id = c.id AND e.tipo = 'erp.hecho_contable'
                         WHERE c.origen_id = ? AND c.abierta_por IS NOT NULL AND e.payload->>'hecho' = 'CUENTA_ABIERTA'
                           AND e.payload->>'documentoId' = c.origen_id::text AND e.payload->>'conceptos' LIKE '%125.50%'
                        """,
                        factura))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Limite: el mismo mensaje dos veces, y la misma factura en otro mensaje, dejan una sola cuenta")
    void repetido() {
        UUID factura = facturada();
        UUID evento = UUID.randomUUID();
        abrir(evento, factura);
        assertThat(abrir(evento, factura)).isEqualTo(Resultado.YA_TIENE_CUENTA);
        assertThat(abrir(UUID.randomUUID(), factura)).isEqualTo(Resultado.YA_TIENE_CUENTA);
        assertThat(cuentas(factura)).isEqualTo(1);
    }

    @Test
    @DisplayName("Limite: la misma factura en dos mensajes a la vez deja una sola cuenta")
    void aLaVez() throws Exception {
        UUID factura = facturada();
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
        return aMano(factura, "125.50", "BOB");
    }

    private static UUID aMano(UUID factura, String monto, String moneda) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            return cobroCU.abrir(
                    new bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta(
                            "FACTURA_PUBLICIDAD",
                            factura,
                            null,
                            new BigDecimal(monto),
                            moneda,
                            LocalDate.now(Reloj.ZONA).plusDays(30)),
                    ContextoSesion.deSistema(
                            UUID.randomUUID(), new Traza(UUID.randomUUID().toString())));
        });
    }

    @Test
    @DisplayName(
            "rechaza · R-CTB-30 · una cuenta por factura, la abra quien la abra: a mano y despues el evento, o al reves")
    void aManoYPorEvento() {
        UUID primeroAMano = facturada();
        aMano(primeroAMano);
        assertThat(abrir(UUID.randomUUID(), primeroAMano)).isEqualTo(Resultado.YA_TIENE_CUENTA);
        assertThat(cuentas(primeroAMano)).isEqualTo(1);

        UUID primeroElEvento = facturada();
        abrir(UUID.randomUUID(), primeroElEvento);
        assertThatThrownBy(() -> aMano(primeroElEvento)).hasMessageContaining("ya tiene su cuenta");
        assertThat(cuentas(primeroElEvento)).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"1.00, USD", "125.50, USD", "125.49, BOB", "125.51, BOB"})
    @DisplayName("rechaza · una cuenta abierta a mano por otro importe o moneda no tapa la factura")
    void aManoPorOtroImporte(String monto, String moneda) {
        UUID factura = facturada();
        UUID evento = UUID.randomUUID();
        // Hoy la base no la deja abrir (R-PUB-52); esta es una de antes de esa regla.
        assertThatThrownBy(() -> aMano(factura, monto, moneda))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class)
                .hasMessageContaining("no coincide con la factura");
        fixtura.sinDisparadores(
                """
                INSERT INTO erp.cuenta_por_cobrar (origen_tipo, origen_id, monto, moneda, monto_cobrado,
                       fecha_vencimiento, estado, abierta_por)
                VALUES ('FACTURA_PUBLICIDAD', ?, ?::numeric, ?, 0, current_date + 30, 'PENDIENTE', gen_random_uuid())
                """,
                factura,
                monto,
                moneda);

        // Dos veces: rechazar no lo deja marcado como atendido, asi que un reproceso vuelve a avisar.
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> abrir(evento, factura))
                    .isInstanceOf(CuentaPorFacturaDePublicidad.DiferenciaConLaCuenta.class)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(factura.toString())
                    .hasMessageNotContaining(monto);
        }
        assertThat(contar("SELECT count(*)::int FROM erp.evento_consumido WHERE id_evento IN (?, ?)", evento, factura))
                .isZero();
        assertThat(contar("SELECT count(*)::int FROM erp.cuenta_por_cobrar WHERE origen_id = ?", factura))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · la misma factura en otro mensaje y por otro importe no se da por atendida")
    void otroImporteDespues() {
        UUID factura = facturada();
        abrir(UUID.randomUUID(), factura);
        assertThatThrownBy(() -> abrir(UUID.randomUUID(), factura, "300.00"))
                .isInstanceOf(CuentaPorFacturaDePublicidad.DiferenciaConLaCuenta.class);
        assertThat(cuentas(factura)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia · R-CTB-30 · una cuenta por factura: a mano y por evento a la vez, veinte veces, siempre queda una")
    void aManoYPorEventoALaVez() throws Exception {
        for (int i = 0; i < 20; i++) {
            UUID factura = facturada();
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

    @Test
    @DisplayName("rechaza · R-PUB-52 · no se abre la cuenta de una factura de publicidad que no existe")
    void facturaInexistente() {
        UUID factura = UUID.randomUUID();
        assertThatThrownBy(() -> aMano(factura)).hasMessageContaining("no coincide con la factura");
        assertThat(contar("SELECT count(*)::int FROM erp.cuenta_por_cobrar WHERE origen_id = ?", factura))
                .isZero();
    }
}
