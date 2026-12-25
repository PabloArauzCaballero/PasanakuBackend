package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.kyc.aplicacion.IndicadoresDeKyc;
import bo.aportaya.kyc.infraestructura.IndicadoresDeKycRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.LocalDate;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tableros · H5.S1.M1 — KYC aprobados por dia. Se mide el DELTA de cada prueba.
 *
 * <p>H4.S3.M4 (inventario §4.7): los casos de KYC de {@code CUIndicadoresDeIdentidadTest}, con el mismo SQL sobre
 * {@code kyc.verificacion_kyc}. La verificacion ya no necesita una fila en {@code identidad.usuario} (no hay FK). El
 * caso «sin datos» ahora espera solo el indicador de kyc.
 */
class CUIndicadoresDeKycTest {

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private final IndicadoresDeKycRepositorio repositorio = new IndicadoresDeKycRepositorio();

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private <T> T leer(java.util.function.Function<DSLContext, T> consulta) {
        return transaccion.execute(t -> new Datos(dsl).conContexto(sistema(), consulta));
    }

    private void kyc(String estado, String resueltaEn) {
        dsl.execute(
                """
                INSERT INTO kyc.verificacion_kyc (id, usuario_id, nivel_solicitado, estado, iniciada_en, resuelta_en)
                VALUES (gen_random_uuid(), ?, 'BASICO', ?, now(), CAST(? AS timestamptz))
                """,
                UUID.randomUUID(),
                estado,
                resueltaEn);
    }

    @Test
    @DisplayName("cuadre: un KYC aprobado se cuenta el día en que se resolvió, no el día en que empezó")
    void kycPorResolucion() {
        LocalDate d = LocalDate.of(2160, 3, 3);
        long antes = leer(x -> repositorio.kycAprobados(x, d, d));

        kyc("APROBADA", d + " 10:00:00-04");

        assertThat(leer(x -> repositorio.kycAprobados(x, d, d)) - antes).isEqualTo(1);
    }

    @Test
    @DisplayName("límite: un período sin aprobaciones no tiene valor (SIN_DATOS)")
    void sinDatos() {
        var c = leer(d -> new IndicadoresDeKyc(repositorio).calcular(d, PeriodoDeTablero.de("1980-01-01")));

        assertThat(c).extracting(x -> x.indicador().codigo()).containsExactly("EMBUDO_KYC_APROBADO");
        assertThat(c).extracting(x -> x.nombre()).containsExactly("KYC aprobados");
        assertThat(c).allSatisfy(x -> assertThat(x.indicador().valor()).isNull());
    }

    @Test
    @DisplayName("rechaza contar como aprobado un KYC RECHAZADO")
    void rechazadoNoCuenta() {
        LocalDate d = LocalDate.of(2160, 4, 4);
        long antes = leer(x -> repositorio.kycAprobados(x, d, d));

        kyc("RECHAZADA", d + " 10:00:00-04");

        long despues = leer(x -> repositorio.kycAprobados(x, d, d));
        assertThat(despues).isEqualTo(antes);
    }
}
