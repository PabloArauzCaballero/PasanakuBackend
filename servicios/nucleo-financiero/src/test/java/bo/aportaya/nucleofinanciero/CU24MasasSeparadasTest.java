package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.HechoDelErp.Tipo;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-CTB-24 y lo que la base no deja escribir de un hecho del ERP (R-CTB-23). */
class CU24MasasSeparadasTest extends BaseDeHechosDelErp {

    @Test
    @DisplayName(
            "rechaza R-CTB-24: ni un documento del ERP toca la custodia ni el banco propio se mezcla con plata de la gente")
    void masasSeparadas() {
        mes(1, "ABIERTO");
        UUID custodia = delPlan("1.1.01", "ACTIVO", "DEUDORA");
        UUID usuarios = delPlan("2.1.01", "PASIVO", "ACREEDORA");
        UUID propio = delPlan("1.1.04", "ACTIVO", "DEUDORA");

        logicas.put("BANCO_PROPIO", "1.1.01");
        UUID pago = UUID.randomUUID();
        recibir(hecho(Tipo.PAGO_REGISTRADO, pago, enero(2), "9.00", null));
        assertThatThrownBy(() -> asentar(Tipo.PAGO_REGISTRADO, pago))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-24"));

        assertThatThrownBy(() -> asientoCuadrado(propio, custodia, "1.00", "mezcla"))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-24"));
        assertThatThrownBy(() -> asientoCuadrado(usuarios, propio, "1.00", "mezcla"))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-24"));

        // Un borrador al que las lineas le llegan en otra transaccion tampoco puede mezclarlas.
        UUID borrador = borrador();
        linea(borrador, propio);
        assertThatThrownBy(() -> linea(borrador, custodia))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-24"));

        asientoCuadrado(custodia, usuarios, "1.00", "la gente carga su billetera");
        asientoCuadrado(propio, ingreso, "1.00", "la empresa cobra");
        assertThat(asientosDe(pago)).isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza R-CTB-24: el banco propio contra una cuenta que explica la custodia taparia un faltante o lo inventaria")
    void nadaDeLaEmpresaCambiaLoEsperado() {
        for (String cuenta : List.of("1.2.01", "1.2.02", "2.2.01", "2.2.02", "2.3.02", "4.1.01", "4.1.02")) {
            // Pagar al proveedor bajando la deuda con los negocios (tapa) y cobrar contra comisiones (inventa).
            assertThat(contraElBancoPropio(cuenta, "1.1.04"))
                    .as("debe " + cuenta)
                    .contains("R-CTB-24");
            assertThat(contraElBancoPropio("1.1.04", cuenta))
                    .as("haber " + cuenta)
                    .contains("R-CTB-24");
        }
        // Lo que la empresa le debe a su proveedor no explica la custodia: se paga.
        assertThat(contraElBancoPropio("2.3.01", "1.1.04")).isEqualTo("se confirmaria");
    }

    /** Lo que diria el COMMIT de ese asiento. Se deshace siempre: las cuentas del plan no quedan en la base que comparten las pruebas. */
    private String contraElBancoPropio(String debe, String haber) {
        try {
            dsl.transaction(x -> {
                var d = x.dsl();
                for (String codigo : List.of(debe, haber)) {
                    d.execute(
                            """
                            INSERT INTO nucleo_financiero.cuenta_contable
                                (id, codigo, nombre, tipo, naturaleza, moneda, nivel, es_cuenta_de_movimiento, saldo)
                            VALUES (gen_random_uuid(), ?, 'Cuenta sintetica de prueba', 'PASIVO', 'ACREEDORA', 'BOB', 3, true, 0)
                            ON CONFLICT (codigo) DO NOTHING
                            """,
                            codigo);
                }
                UUID asiento = UUID.randomUUID();
                d.execute(
                        "INSERT INTO nucleo_financiero.asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado) VALUES (?, now(), 'prueba', 'AJUSTE', gen_random_uuid(), 'CONFIRMADO')",
                        asiento);
                d.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_contable (asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                        SELECT ?, id, CASE codigo WHEN ? THEN 100 ELSE 0 END, CASE codigo WHEN ? THEN 100 ELSE 0 END, 'BOB', 'x'
                          FROM nucleo_financiero.cuenta_contable WHERE codigo IN (?, ?)
                        """,
                        asiento,
                        debe,
                        haber,
                        debe,
                        haber);
                d.execute("SET CONSTRAINTS ALL IMMEDIATE");
                throw new IllegalStateException("se confirmaria");
            });
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }

    @Test
    @DisplayName("concurrencia: dos lineas que entran a la vez al mismo borrador, una de cada lado, no pasan las dos")
    void dosLineasALaVez() throws Exception {
        UUID propio = delPlan("1.1.04", "ACTIVO", "DEUDORA");
        UUID custodia = delPlan("1.1.01", "ACTIVO", "DEUDORA");
        UUID borrador = borrador();
        try (var una = BaseDePrueba.conexion();
                var otra = BaseDePrueba.conexion()) {
            una.setAutoCommit(false);
            otra.setAutoCommit(false);
            agregarYMirar(una, borrador, propio);
            var segunda = CompletableFuture.supplyAsync(() -> {
                try {
                    agregarYMirar(otra, borrador, custodia);
                    return "";
                } catch (SQLException e) {
                    return e.getMessage();
                }
            });
            assertThatThrownBy(() -> segunda.get(2, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            una.commit();

            assertThat(segunda.get(20, TimeUnit.SECONDS)).contains("R-CTB-24");
        }
    }

    /** Lo que hace el COMMIT, sin soltar todavia la transaccion. */
    private static void agregarYMirar(Connection c, UUID asiento, UUID cuenta) throws SQLException {
        try (var ps = c.prepareStatement(LINEA);
                var st = c.createStatement()) {
            ps.setObject(1, asiento);
            ps.setObject(2, cuenta);
            ps.execute();
            st.execute("SET CONSTRAINTS ALL IMMEDIATE");
        }
    }

    private static final String LINEA =
            "INSERT INTO nucleo_financiero.movimiento_contable (asiento_id, cuenta_id, debe, haber, moneda, descripcion) VALUES (?, ?, 1, 0, 'BOB', 'x')";

    private static UUID borrador() {
        UUID id = UUID.randomUUID();
        dsl.execute(
                "INSERT INTO nucleo_financiero.asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado) VALUES (?, now(), 'borrador', 'AJUSTE', gen_random_uuid(), 'BORRADOR')",
                id);
        return id;
    }

    private static void linea(UUID asiento, UUID cuenta) {
        dsl.execute(LINEA, asiento, cuenta);
    }

    /** El codigo real, que es lo que mira la regla: otra prueba pudo haberla creado. */
    private UUID delPlan(String codigo, String tipo, String naturaleza) {
        var existente = dsl.fetchOne("SELECT id FROM nucleo_financiero.cuenta_contable WHERE codigo = ?", codigo);
        return existente == null ? fixtura.cuentaDeMovimiento(codigo, tipo, naturaleza) : existente.get(0, UUID.class);
    }

    @Test
    @DisplayName(
            "rechaza R-CTB-23: la base no admite un hecho a medias ni con otro origen, y nadie lo edita ni lo borra")
    void completoEInmutable() {
        UUID id = UUID.randomUUID();
        String alta =
                "INSERT INTO nucleo_financiero.hecho_contable_recibido (hecho, origen_tipo, origen_id, fecha, moneda, conceptos, evento_id, correlacion_id) VALUES ('PAGO_REGISTRADO', ?, ?, current_date, 'BOB', ?::jsonb, gen_random_uuid(), gen_random_uuid())";
        assertThat(rechazaLaBase(alta, "FACTURA_PROVEEDOR", id, "{\"TOTAL\":\"1.00\"}"))
                .contains("ck_hecho_contable_origen");
        assertThat(rechazaLaBase(alta, "PAGO_PROVEEDOR", id, "{}")).contains("ck_hecho_contable_completo");
        assertThat(rechazaLaBase(alta, "PAGO_PROVEEDOR", id, null)).contains("ck_hecho_contable_completo");

        recibir(hecho(Tipo.PAGO_REGISTRADO, id, enero(2), "1.00", null));
        for (String sql : List.of(
                "UPDATE nucleo_financiero.hecho_contable_recibido SET fecha = current_date",
                "DELETE FROM nucleo_financiero.hecho_contable_recibido")) {
            assertThatThrownBy(
                            () -> enSuTransaccion.execute(e -> datos.conContexto(comoSistema(), d -> d.execute(sql))))
                    .satisfies(e -> assertThat(raizDe(e)).contains("permission denied"));
        }
    }
}
