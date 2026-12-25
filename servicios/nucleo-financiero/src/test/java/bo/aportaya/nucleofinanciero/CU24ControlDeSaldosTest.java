package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.ControlarSaldosContables;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.infraestructura.ControlDeSaldosRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ControlDeSaldosRepositorio.Resultado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * R-CTB-22 · el saldo guardado avanza con cada movimiento, el servicio no lo escribe, y si se aparta del mayor el control lo dice
 * y el mes no se cierra. Lo del servicio, con {@code svc_nucleo_financiero}; apartar un saldo solo lo puede el dueño de la base.
 */
class CU24ControlDeSaldosTest extends BaseDeCU24 {

    private static final BigDecimal VEINTE = new BigDecimal("20.00");
    private static TransactionTemplate enSuTransaccion;
    private static DSLContext comoElServicio;
    private static ControlarSaldosContables control;

    private String codigoCaja;
    private String codigoIngreso;
    private UUID caja;
    private UUID ingreso;

    @BeforeAll
    static void conSuRol() {
        var fuente = ComoElServicio.conRol("svc_nucleo_financiero");
        comoElServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        enSuTransaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        control = new ControlarSaldosContables(
                new Datos(comoElServicio), new ControlDeSaldosRepositorio(), Reloj.delSistema());
    }

    @BeforeEach
    void cuentas() {
        codigoCaja = codigoCorto();
        codigoIngreso = codigoCorto();
        caja = fixtura.cuentaDeMovimiento(codigoCaja, "ACTIVO", "DEUDORA");
        ingreso = fixtura.cuentaDeMovimiento(codigoIngreso, "INGRESO", "ACREEDORA");
    }

    @AfterEach
    void dejarElMayorComoEstaba() {
        dsl.execute("SELECT aportes.fn_ctb_recalcular_saldo(cuenta_id) FROM aportes.fn_ctb_saldos_distintos()");
    }

    private <T> T comoServicio(Function<DSLContext, T> que) {
        return enSuTransaccion.execute(e -> new Datos(comoElServicio).conContexto(comoSistema(), que::apply));
    }

    private Resultado correrElControl() {
        return enSuTransaccion.execute(e -> control.correr(comoSistema()));
    }

    private UUID cobrar(DSLContext tx, CU24RegistrarAsiento registrar) {
        return registrar
                .ejecutar(
                        tx,
                        new EntradaAsiento(
                                OrigenAsiento.AJUSTE,
                                UUID.randomUUID(),
                                List.of(
                                        new Partida(codigoCaja, VEINTE, BigDecimal.ZERO),
                                        new Partida(codigoIngreso, BigDecimal.ZERO, VEINTE)),
                                "control de saldos"),
                        comoSistema())
                .asientoId();
    }

    private void apartarElSaldo() {
        dsl.execute("UPDATE nucleo_financiero.cuenta_contable SET saldo = saldo + 0.01 WHERE id = ?", caja);
    }

    @Test
    @DisplayName("cuadre: cada asiento suma lo suyo y el contra-asiento lo devuelve exacto")
    void asientoYReversa() {
        UUID primero = comoServicio(tx -> cobrar(tx, registrar));
        comoServicio(tx -> cobrar(tx, registrar));
        assertThat(fixtura.saldoDe(caja)).isEqualByComparingTo("40.00");
        assertThat(fixtura.saldoDe(ingreso)).isEqualByComparingTo("40.00");

        comoServicio(tx -> registrar.reversar(tx, primero, "control de saldos", comoSistema()));

        assertThat(fixtura.saldoDe(caja)).isEqualByComparingTo("20.00");
        assertThat(fixtura.saldoDe(ingreso)).isEqualByComparingTo("20.00");
        assertThat(correrElControl().distintas()).isZero();
    }

    @Test
    @DisplayName(
            "rechaza R-CTB-22: el rol del servicio no puede escribir el saldo, crear una cuenta ni usar la reparacion")
    void elServicioNoLoEscribe() {
        for (String sql : List.of(
                "UPDATE nucleo_financiero.cuenta_contable SET saldo = 0",
                "UPDATE nucleo_financiero.cuenta_contable SET naturaleza = 'DEUDORA'",
                "INSERT INTO nucleo_financiero.cuenta_contable (codigo, nombre, tipo, naturaleza, nivel, saldo) VALUES ('X', 'X', 'ACTIVO', 'DEUDORA', 1, 5)",
                "SELECT aportes.fn_ctb_recalcular_saldo(id) FROM nucleo_financiero.cuenta_contable",
                "UPDATE nucleo_financiero.control_saldo_contable SET cuentas_distintas = 0",
                "DELETE FROM nucleo_financiero.control_saldo_contable")) {
            assertThatThrownBy(() -> comoServicio(tx -> tx.execute(sql)))
                    .as(sql)
                    .satisfies(e -> assertThat(raizDe(e)).contains("permission denied"));
        }
    }

    @Test
    @DisplayName(
            "cuadre, limite: un centavo de diferencia queda en la constancia, con su cuenta, y otro asiento no la tapa")
    void unCentavo() {
        comoServicio(tx -> cobrar(tx, registrar));
        apartarElSaldo();
        comoServicio(tx -> cobrar(tx, registrar));

        assertThat(correrElControl().distintas()).isEqualTo(1);

        var ultima = dsl.fetchOne("SELECT * FROM aportes.fn_ops_control_de_saldos_contables()");
        assertThat(ultima.get("cuantos", Integer.class)).isEqualTo(1);
        assertThat(dsl.fetchOne(
                                "SELECT detalle->0->>'cuentaId', detalle->0->>'guardado', detalle->0->>'segunElMayor' FROM nucleo_financiero.control_saldo_contable ORDER BY corrido_en DESC, id DESC LIMIT 1")
                        .intoList())
                .containsExactly(caja.toString(), "40.01", "40.00");
    }

    @Test
    @DisplayName("cuadre, limite: un asiento a medio escribir no da una falsa alarma ni detiene el control")
    void asientoEnCurso() throws Exception {
        var visto = comoServicio(tx -> {
            cobrar(tx, registrar);
            // La fila de la cuenta esta tomada y sin confirmar: el control corre en otra conexion y no espera.
            return CompletableFuture.supplyAsync(this::correrElControl)
                    .orTimeout(20, TimeUnit.SECONDS)
                    .join();
        });

        assertThat(visto.distintas()).isZero();
        assertThat(correrElControl().distintas()).isZero();
        assertThat(fixtura.saldoDe(caja)).isEqualByComparingTo("20.00");
    }

    @Test
    @DisplayName("rechaza R-CTB-22: con una diferencia el mes no se cierra; corregida, se cierra")
    void frenaElCierre() throws SQLException {
        comoServicio(tx -> cobrar(tx, registrar));
        apartarElSaldo();

        assertThatThrownBy(this::cerrarUnMesYDeshacer)
                .hasMessageContaining("R-CTB-22")
                .hasMessageContaining("fn_ctb_cierre_con_saldos_del_mayor");

        dejarElMayorComoEstaba();
        cerrarUnMesYDeshacer();
    }

    /** Con el rol del ERP, que no puede leer el mayor: la regla la corre la base. */
    private void cerrarUnMesYDeshacer() throws SQLException {
        UUID quien = new FixturaDeBilletera(dsl).usuario();
        UUID ejercicio = UUID.randomUUID();
        UUID periodo = UUID.randomUUID();
        try (Connection c = BaseDePrueba.conexion()) {
            c.setAutoCommit(false);
            try {
                ejecutar(
                        c,
                        "INSERT INTO erp.ejercicio_fiscal (id, anio, fecha_inicio, fecha_fin, estado) VALUES (?, 1931, '1931-01-01', '1931-12-31', 'ABIERTO')",
                        ejercicio);
                ejecutar(
                        c,
                        "INSERT INTO erp.periodo_contable (id, ejercicio_fiscal_id, mes, fecha_inicio, fecha_fin, estado) VALUES (?, ?, 1, '1931-01-01', '1931-01-31', 'ABIERTO')",
                        periodo,
                        ejercicio);
                ejecutar(c, "SET LOCAL ROLE svc_erp");
                ejecutar(
                        c,
                        "UPDATE erp.periodo_contable SET estado = 'EN_CIERRE', cierre_en_curso = gen_random_uuid() WHERE id = ?",
                        periodo);
                ejecutar(
                        c,
                        "INSERT INTO erp.cierre_periodo_contable (periodo_contable_id, cerrado_en, cerrado_por, total_debe, total_haber) VALUES (?, now(), ?, 0, 0)",
                        periodo,
                        quien);
                ejecutar(
                        c,
                        "UPDATE erp.periodo_contable SET estado = 'CERRADO', cierre_en_curso = NULL WHERE id = ?",
                        periodo);
            } finally {
                c.rollback();
            }
        }
    }

    private static void ejecutar(Connection c, String sql, Object... valores) throws SQLException {
        try (var ps = c.prepareStatement(sql)) {
            for (int i = 0; i < valores.length; i++) {
                ps.setObject(i + 1, valores[i]);
            }
            ps.execute();
        }
    }

    @Test
    @DisplayName(
            "rechaza R-CTB-22: la suma por movimiento no se enciende si un saldo ya venia distinto; igualado, si, y dos veces")
    void primeraVez() throws Exception {
        comoServicio(tx -> cobrar(tx, registrar));
        String reglas = Files.readString(raiz().resolve("sql/40_reglas/restricciones.sql"));
        int desde = reglas.indexOf("DO $$\nDECLARE v_distintos BIGINT;");
        String comparacion = reglas.substring(desde, reglas.indexOf("END $$;", desde) + "END $$;".length());

        try (Connection c = BaseDePrueba.conexion()) {
            c.setAutoCommit(false);
            try {
                ejecutar(c, "SET LOCAL search_path = aportes, nucleo_financiero, public");
                // El trigger de antes: sumaba la cuenta entera.
                ejecutar(
                        c,
                        "CREATE OR REPLACE FUNCTION aportes.fn_ctb_sincronizar_saldo() RETURNS trigger LANGUAGE plpgsql AS $f$ BEGIN PERFORM fn_ctb_recalcular_saldo(NEW.cuenta_id); RETURN NULL; END $f$");
                ejecutar(c, comparacion);
                ejecutar(c, "UPDATE nucleo_financiero.cuenta_contable SET saldo = saldo + 0.01 WHERE id = ?", caja);
                assertThatThrownBy(() -> ejecutar(c, comparacion)).hasMessageContaining("R-CTB-22");
            } finally {
                c.rollback();
            }
        }
    }

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.exists(p.resolve("sql/aplicar.sql"))) {
            p = p.getParent();
        }
        return p;
    }
}
