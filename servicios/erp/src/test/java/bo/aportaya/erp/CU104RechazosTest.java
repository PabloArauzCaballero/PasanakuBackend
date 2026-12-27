package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCobro;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-104 · Lo que la base y el caso de uso rechazan. */
class CU104RechazosTest extends BaseDeErp {

    private UUID cliente;
    private ContextoSesion ctx;
    private ContextoSesion abre;

    @BeforeEach
    void escenario() {
        cliente = fixtura.tercero(
                "CLIENTE", "NIT-104R-" + UUID.randomUUID().toString().substring(0, 8));
        ctx = contextoDe(fixtura.usuario());
        abre = contextoDe(fixtura.usuario());
    }

    private UUID cuenta(String monto) {
        return transaccion.execute(t -> cobroCU.abrir(
                new EntradaCuenta(
                        "FACTURA_PUBLICIDAD",
                        fixtura.facturaDePublicidad(UUID.randomUUID(), monto, "BOB"),
                        cliente,
                        new BigDecimal(monto),
                        "BOB",
                        LocalDate.now().plusDays(30)),
                abre));
    }

    @Test
    @DisplayName("rechaza por R-CTB-54 · la clave de un cobro no sirve para otro distinto, ni en la base")
    void rechazaRCTB54() {
        UUID cuentaId = cuenta("900.00");
        UUID clave = UUID.randomUUID();
        transaccion.execute(
                t -> cobroCU.cobrar(new EntradaCobro(cuentaId, new BigDecimal("100.00"), "TRANSFERENCIA", clave), ctx));

        assertThatThrownBy(() -> transaccion.execute(t -> cobroCU.cobrar(
                        new EntradaCobro(cuentaId, new BigDecimal("200.00"), "TRANSFERENCIA", clave), ctx)))
                .hasMessageContaining("ya se uso para otro cobro");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.cobro_cuenta_por_cobrar
                            (id, cuenta_por_cobrar_id, monto, moneda, fecha_cobro, forma_cobro, registrado_por, clave_idempotencia)
                        SELECT gen_random_uuid(), cuenta_por_cobrar_id, monto, moneda, now(), forma_cobro, registrado_por,
                               clave_idempotencia
                          FROM erp.cobro_cuenta_por_cobrar WHERE cuenta_por_cobrar_id = ?
                        """,
                        cuentaId))
                .contains("uq_cobro_cuenta_por_cobrar_clave");
    }

    @Test
    @DisplayName(
            "Dada una cuenta por cobrar pendiente, cuando Tesorería registra un cobro de cero, negativo o con tres decimales, entonces el sistema devuelve IMPORTE_NO_ADMITIDO y no queda cobro")
    void unCobroSinImporteSeRechaza() {
        UUID cuentaId = cuenta("900.00");
        for (String monto : List.of("0.00", "-1.00", "10.001")) {
            assertThatThrownBy(() -> transaccion.execute(t -> cobroCU.cobrar(
                            new EntradaCobro(cuentaId, new BigDecimal(monto), "TRANSFERENCIA", UUID.randomUUID()),
                            ctx)))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU104-09"));
        }
        // Limite: el centavo se cobra.
        transaccion.execute(t -> cobroCU.cobrar(
                new EntradaCobro(cuentaId, new BigDecimal("0.01"), "TRANSFERENCIA", UUID.randomUUID()), ctx));
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.cobro_cuenta_por_cobrar WHERE cuenta_por_cobrar_id = ?",
                        cuentaId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza por R-AUD-01")
    void rechazaRAUD01() {
        UUID cuentaId = cuenta("1800.00");
        transaccion.execute(t -> cobroCU.cobrar(
                new EntradaCobro(cuentaId, new BigDecimal("600.00"), "TRANSFERENCIA", UUID.randomUUID()), ctx));

        // Cuenta y cobro son append-only: el monto adeudado no se reescribe y un cobro
        // no se borra. Una cobranza corregible a mano no se puede auditar.
        assertThat(rechazaLaBase("UPDATE erp.cuenta_por_cobrar SET monto = 1 WHERE id = ?", cuentaId))
                .contains("R-AUD-01");
        assertThat(rechazaLaBase("DELETE FROM erp.cobro_cuenta_por_cobrar WHERE cuenta_por_cobrar_id = ?", cuentaId))
                .contains("R-AUD-01");
    }

    @Test
    @DisplayName("rechaza por R-AUD-05")
    void rechazaRAUD05() {
        UUID cuentaId = cuenta("900.00");
        var cobro = transaccion.execute(t -> cobroCU.cobrar(
                new EntradaCobro(cuentaId, new BigDecimal("900.00"), "TRANSFERENCIA", UUID.randomUUID()), ctx));

        // Apertura y cobro dejan su evento en la misma transaccion que la fila.
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM erp.evento_dominio
                         WHERE tipo = 'erp.cuenta_por_cobrar_abierta' AND agregado_id = ?
                        """,
                        cuentaId))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM erp.evento_dominio
                         WHERE tipo = 'erp.cobro_registrado' AND agregado_id = ?
                        """,
                        cobro.cobroId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza por R-AUD-06")
    void rechazaRAUD06() {
        UUID cuentaId = cuenta("750.00");
        var cobro = transaccion.execute(t -> cobroCU.cobrar(
                new EntradaCobro(cuentaId, new BigDecimal("750.00"), "TRANSFERENCIA", UUID.randomUUID()), ctx));

        // El cobro guarda su fecha y su forma: sin eso, conciliar contra el banco es
        // adivinar cual deposito corresponde a cual cuenta.
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM erp.cobro_cuenta_por_cobrar
                         WHERE id = ? AND fecha_cobro IS NOT NULL AND forma_cobro IS NOT NULL
                        """,
                        cobro.cobroId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza por R-CTB-06")
    void rechazaRCTB06() {
        UUID cuentaId = cuenta("1000.00");
        transaccion.execute(t -> cobroCU.cobrar(
                new EntradaCobro(cuentaId, new BigDecimal("400.00"), "TRANSFERENCIA", UUID.randomUUID()), ctx));

        // No se cobra por encima del saldo: el excedente no es una cobranza, es dinero
        // que le pertenece al cliente y hay que devolverle.
        assertThatThrownBy(() -> transaccion.execute(t -> cobroCU.cobrar(
                        new EntradaCobro(cuentaId, new BigDecimal("700.00"), "TRANSFERENCIA", UUID.randomUUID()), ctx)))
                .satisfies(e -> assertThat(raizDe(e)).contains("excede el saldo pendiente"));

        // Y la base sostiene el limite aunque se escriba por fuera.
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.cuenta_por_cobrar
                            (origen_tipo, origen_id, tercero_comercial_id, monto, moneda,
                             monto_cobrado, fecha_vencimiento, estado, abierta_por)
                        VALUES ('OTRO', gen_random_uuid(), ?, 100, 'BOB', 150, current_date + 10, 'PENDIENTE',
                                gen_random_uuid())
                        """,
                        cliente))
                .contains("ck_cxc_cobrado");

        // Una cuenta dada por incobrable no admite cobros.
        UUID incobrable = fixtura.cuentaIncobrable(cliente, "500.00");
        assertThatThrownBy(() -> transaccion.execute(t -> cobroCU.cobrar(
                        new EntradaCobro(incobrable, new BigDecimal("100.00"), "TRANSFERENCIA", UUID.randomUUID()),
                        ctx)))
                .satisfies(e -> assertThat(raizDe(e)).contains("incobrable"));
    }

    @Test
    @DisplayName("rechaza por R-CTB-30")
    void rechazaRCTB30() {
        String cuenta =
                """
                INSERT INTO erp.cuenta_por_cobrar
                    (origen_tipo, origen_id, monto, moneda, monto_cobrado, fecha_vencimiento, estado,
                     abierta_por)
                VALUES (?, ?, 100, 'BOB', 0, current_date + 10, 'PENDIENTE', gen_random_uuid())
                """;
        UUID factura = fixtura.facturaDePublicidad(UUID.randomUUID(), "100.00", "BOB");
        dsl.execute(cuenta, "FACTURA_PUBLICIDAD", factura);

        // Dos cuentas de la misma factura le cobrarian dos veces lo mismo al anunciante.
        assertThat(rechazaLaBase(cuenta, "FACTURA_PUBLICIDAD", factura))
                .contains("uq_cuenta_por_cobrar_factura_publicidad");
    }
}
