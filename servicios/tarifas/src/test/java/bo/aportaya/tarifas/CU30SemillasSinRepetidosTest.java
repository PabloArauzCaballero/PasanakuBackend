package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-TAR-32 · la siembra se corre cualquier dia y un impuesto rige una sola vez. Con los archivos reales; todo se deshace. */
class CU30SemillasSinRepetidosTest {

    private static final String RIGEN =
            """
            SELECT count(*) FROM catalogo.%s
             WHERE %s AND (vigente_hasta IS NULL OR vigente_hasta >= (now() AT TIME ZONE 'America/La_Paz')::date)
            """;

    private Connection conexion;

    @BeforeEach
    void catalogosVacios() throws Exception {
        conexion = ComoElServicio.dueno().getConnection();
        conexion.setAutoCommit(false);
        ejecutar("SET LOCAL search_path = catalogo, nucleo_financiero, public");
        ejecutar("SET LOCAL session_replication_role = replica"); // otras clases dejaron calculos que los nombran
        ejecutar("DELETE FROM catalogo.impuesto");
        ejecutar("DELETE FROM catalogo.umbral_reporte_uif");
    }

    @AfterEach
    void deshacer() throws SQLException {
        conexion.rollback();
        conexion.close();
    }

    @Test
    @DisplayName("reintento: sembrar otro dia no agrega ningun impuesto ni umbral")
    void sembrarOtroDia() throws Exception {
        sembrar();
        int impuestos = contar("SELECT count(*) FROM catalogo.impuesto");
        int umbrales = contar("SELECT count(*) FROM catalogo.umbral_reporte_uif");
        assertThat(impuestos).isEqualTo(2);

        pasanDiezDias();
        sembrar();

        assertThat(contar("SELECT count(*) FROM catalogo.impuesto")).isEqualTo(impuestos);
        assertThat(contar("SELECT count(*) FROM catalogo.umbral_reporte_uif")).isEqualTo(umbrales);
        assertThatThrownBy(() -> ejecutar(otroIva("0.13"))).hasMessageContaining("ex_impuesto_vigencia");
    }

    @Test
    @DisplayName(
            "cuadre: una base ya repetida queda con uno vigente por codigo, sin borrar filas, y repetirlo no cambia nada")
    void baseRepetida() throws Exception {
        repetida("0.13");

        for (int vez = 0; vez < 2; vez++) {
            ejecutar(leer("sql/15_infra/correccion_303_semillas_sin_repetidos.sql"));
            assertThat(contar(RIGEN.formatted("impuesto", "codigo = 'IVA'"))).isEqualTo(1);
            assertThat(contar(RIGEN.formatted("umbral_reporte_uif", "concepto_operacion = 'ACTIVO_VIRTUAL'")))
                    .isEqualTo(1);
            assertThat(contar("SELECT count(*) FROM catalogo.impuesto")).isEqualTo(3);
        }
        assertThat(
                        contar(
                                """
                        SELECT count(*) FROM catalogo.impuesto a
                          JOIN catalogo.impuesto b ON b.codigo = a.codigo AND a.vigente_hasta + 1 = b.vigente_desde
                        """))
                .as("ningun dia queda sin impuesto")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza: si las dos vigentes dicen alicuotas distintas, no elige: se detiene y nombra el codigo")
    void alicuotasDistintas() throws Exception {
        repetida("0.14");

        assertThatThrownBy(() -> ejecutar(leer("sql/15_infra/correccion_303_semillas_sin_repetidos.sql")))
                .hasMessageContaining("R-TAR-32")
                .hasMessageContaining("IVA");
    }

    private void repetida(String alicuota) throws Exception {
        sembrar();
        pasanDiezDias();
        ejecutar("ALTER TABLE catalogo.impuesto DROP CONSTRAINT ex_impuesto_vigencia");
        ejecutar(otroIva(alicuota));
        ejecutar(
                """
                INSERT INTO catalogo.umbral_reporte_uif (formulario, inciso, concepto_operacion, es_acumulado, umbral_usd,
                       reinicia_tras_superar, base_normativa, vigente_desde, activo)
                SELECT formulario, inciso, concepto_operacion, es_acumulado, umbral_usd, reinicia_tras_superar,
                       base_normativa, vigente_desde + 10, activo
                  FROM catalogo.umbral_reporte_uif WHERE concepto_operacion = 'ACTIVO_VIRTUAL'
                """);
    }

    private static String otroIva(String alicuota) {
        return """
               INSERT INTO catalogo.impuesto (codigo, nombre, alicuota, tipo_calculo, base_legal, vigente_desde)
               VALUES ('IVA', 'IVA', %s, 'INCLUIDO_EN_PRECIO', 'de prueba', (now() AT TIME ZONE 'America/La_Paz')::date)
               """
                .formatted(alicuota);
    }

    private void sembrar() throws Exception {
        ejecutar(leer("sql/60_semillas/05-impuestos.sql"));
        ejecutar(leer("sql/60_semillas/06-umbrales-uif.sql"));
    }

    private void pasanDiezDias() throws SQLException {
        ejecutar("UPDATE catalogo.impuesto SET vigente_desde = vigente_desde - 10");
        ejecutar("UPDATE catalogo.umbral_reporte_uif SET vigente_desde = vigente_desde - 10");
    }

    private void ejecutar(String sql) throws SQLException {
        try (Statement st = conexion.createStatement()) {
            st.execute(sql);
        }
    }

    private int contar(String sql) throws SQLException {
        try (Statement st = conexion.createStatement();
                var filas = st.executeQuery(sql)) {
            filas.next();
            return filas.getInt(1);
        }
    }

    private static String leer(String ruta) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("sql/60_semillas"))) {
            raiz = raiz.getParent();
        }
        return Files.readString(raiz.resolve(ruta));
    }
}
