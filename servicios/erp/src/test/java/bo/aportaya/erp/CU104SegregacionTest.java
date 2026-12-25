package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCobro;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-104 · R-CTB-52: quien abre una cuenta por cobrar no registra su cobro. Con el rol {@code svc_erp}. */
class CU104SegregacionTest extends BaseDeErp {

    private static final String COBRO =
            """
            INSERT INTO erp.cobro_cuenta_por_cobrar
                (cuenta_por_cobrar_id, monto, moneda, fecha_cobro, forma_cobro, registrado_por)
            VALUES (?, 10, 'BOB', now(), 'TRANSFERENCIA', ?)
            """;

    private final CU102ReconfirmarAutor reconfirmacionCU =
            new CU102ReconfirmarAutor(new Datos(dsl), Reloj.delSistema());
    private ContextoSesion ana;
    private ContextoSesion beto;

    @BeforeEach
    void personas() {
        ana = contextoDe(fixtura.usuario());
        beto = contextoDe(fixtura.usuario());
    }

    private UUID abrir(ContextoSesion quien) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            return cobroCU.abrir(
                    new EntradaCuenta(
                            "OTRO",
                            UUID.randomUUID(),
                            null,
                            new BigDecimal("100.00"),
                            "BOB",
                            LocalDate.now().plusDays(30)),
                    quien);
        });
    }

    private String cobrar(UUID cuenta, ContextoSesion quien) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            return cobroCU.cobrar(
                            new EntradaCobro(cuenta, new BigDecimal("100.00"), "TRANSFERENCIA", UUID.randomUUID()),
                            quien)
                    .estado();
        });
    }

    private UUID deAntes() {
        UUID id = UUID.randomUUID();
        dslFixtura.transaction(t -> {
            t.dsl().execute("SET LOCAL session_replication_role = replica");
            t.dsl()
                    .execute(
                            """
                            INSERT INTO erp.cuenta_por_cobrar
                                (id, origen_tipo, origen_id, monto, moneda, monto_cobrado, fecha_vencimiento, estado)
                            VALUES (?, 'OTRO', gen_random_uuid(), 100, 'BOB', 0, current_date, 'PENDIENTE')
                            """,
                            id);
        });
        return id;
    }

    private static void esElCinco(Throwable e) {
        assertThat(((ErrorDeNegocio) e).codigo().toString()).contains("CU104-05");
    }

    @Test
    @DisplayName("rechaza por R-CTB-52 · la misma persona abre y cobra: lo frena el servicio y tambien la base")
    void laMismaPersona() {
        UUID cuenta = abrir(ana);
        assertThatThrownBy(() -> cobrar(cuenta, ana)).satisfies(CU104SegregacionTest::esElCinco);
        assertThat(rechazaLaBase(COBRO, cuenta, ana.usuarioId())).contains("R-CTB-52");
        assertThat(rechazaLaBase(COBRO, cuenta, null)).contains("R-CTB-52");
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.cobro_cuenta_por_cobrar WHERE cuenta_por_cobrar_id = ?", cuenta))
                .isZero();

        assertThat(cobrar(cuenta, beto)).isEqualTo("COBRADA");
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.cobro_cuenta_por_cobrar WHERE cuenta_por_cobrar_id = ? AND registrado_por = ?",
                        cuenta,
                        beto.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-52 · una cuenta de antes, sin autor, espera a que alguien la reconfirme y la cobra otro")
    void sinAutor() {
        UUID vieja = deAntes();
        assertThatThrownBy(() -> cobrar(vieja, beto)).satisfies(CU104SegregacionTest::esElCinco);
        assertThat(rechazaLaBase(COBRO, vieja, beto.usuarioId())).contains("R-CTB-52");
        assertThat(transaccion
                        .execute(t -> reconfirmacionCU.pendientes(Optional.empty(), Optional.empty(), 100, ana))
                        .items())
                .anySatisfy(d -> assertThat(d.id()).isEqualTo(vieja));

        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            reconfirmacionCU.reconfirmar(
                    CU102ReconfirmarAutor.Tipo.CUENTA_POR_COBRAR, vieja, "Revise el contrato", ana);
            return null;
        });

        assertThatThrownBy(() -> cobrar(vieja, ana)).satisfies(CU104SegregacionTest::esElCinco);
        assertThat(cobrar(vieja, beto)).isEqualTo("COBRADA");
    }

    @Test
    @DisplayName("cuadre · la que abre el sistema por un evento la cobra cualquier persona habilitada")
    void laDelSistema() {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        assertThat(cobrar(abrir(sistema), ana)).isEqualTo("COBRADA");
    }

    @Test
    @DisplayName("rechaza por R-CTB-52 · una cuenta nueva sin decir quien la abrio")
    void nuevaSinAutor() {
        assertThat(
                        rechazaLaBase(
                                """
                        INSERT INTO erp.cuenta_por_cobrar
                            (origen_tipo, origen_id, monto, moneda, monto_cobrado, fecha_vencimiento, estado)
                        VALUES ('OTRO', gen_random_uuid(), 100, 'BOB', 0, current_date, 'PENDIENTE')
                        """))
                .contains("R-CTB-52");
    }
}
