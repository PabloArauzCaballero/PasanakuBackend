package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.kyc.aplicacion.IndicadoresDeRevisionDeIdentidad;
import bo.aportaya.kyc.infraestructura.IndicadoresDeRevisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Tableros · la revision de identidades. Datos sinteticos, en años futuros propios. */
class CUIndicadoresDeRevisionTest {

    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_kyc");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
    }

    private static List<Calculado> calcular(String periodo) {
        ContextoSesion sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        var calculador = new IndicadoresDeRevisionDeIdentidad(new IndicadoresDeRevisionRepositorio());
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema, d -> calculador.calcular(d, PeriodoDeTablero.de(periodo))));
    }

    private static Indicador de(List<Calculado> c, int posicion) {
        return c.get(posicion).indicador();
    }

    private static BigDecimal directo(String sql) {
        return dslFixtura.fetchSingle(sql).get(0, BigDecimal.class);
    }

    private static void verificacion(UUID usuario, String estado, String iniciada, String resuelta) {
        dslFixtura.execute(
                """
                INSERT INTO kyc.verificacion_kyc (id, usuario_id, nivel_solicitado, estado, iniciada_en, resuelta_en)
                VALUES (gen_random_uuid(), ?, 'BASICO', ?, ?::timestamptz, ?::timestamptz)
                """,
                usuario,
                estado,
                iniciada,
                resuelta);
    }

    @Test
    @DisplayName("por revisar, horas de revision y rechazo coinciden con la consulta directa")
    void losTres() {
        BigDecimal antes = de(calcular("2165-01"), 0).valor();
        UUID repetida = UUID.randomUUID();
        verificacion(repetida, "RECHAZADA", "2165-01-05T10:00:00-04:00", "2165-01-05T12:00:00-04:00");
        verificacion(repetida, "APROBADA", "2165-01-06T10:00:00-04:00", "2165-01-06T14:00:00-04:00");
        verificacion(UUID.randomUUID(), "APROBADA", "2165-01-07T10:00:00-04:00", "2165-01-07T10:30:00-04:00");
        verificacion(UUID.randomUUID(), "PENDIENTE", "2165-01-08T10:00:00-04:00", null);
        verificacion(UUID.randomUUID(), "APROBADA", "2165-01-09T10:00:00-04:00", "2165-02-09T10:00:00-04:00");
        verificacion(UUID.randomUUID(), "NO_INICIADA", "2165-01-09T10:00:00-04:00", null);

        var c = calcular("2165-01");

        assertThat(de(c, 0).codigo()).isEqualTo("IDENTIDADES_POR_REVISAR");
        assertThat(de(c, 0).valor().subtract(antes == null ? BigDecimal.ZERO : antes))
                .isEqualByComparingTo("2");
        assertThat(de(c, 0).valor())
                .isEqualByComparingTo(
                        directo(
                                """
                        SELECT count(*)::numeric FROM kyc.verificacion_kyc
                         WHERE iniciada_en < '2165-02-01T00:00:00-04:00'
                           AND (resuelta_en >= '2165-02-01T00:00:00-04:00'
                                OR (resuelta_en IS NULL AND estado IN ('PENDIENTE', 'EN_REVISION')))
                        """));
        String resueltas = " FROM kyc.verificacion_kyc WHERE resuelta_en >= '2165-01-01T00:00:00-04:00'"
                + " AND resuelta_en < '2165-02-01T00:00:00-04:00'";
        assertThat(de(c, 1).codigo()).isEqualTo("TIEMPO_REVISION_IDENTIDAD");
        assertThat(de(c, 1).unidad()).isEqualTo(Indicador.Unidad.HORAS);
        assertThat(de(c, 1).valor())
                .isEqualByComparingTo("2.17")
                .isEqualByComparingTo(directo(
                        """
                SELECT round((sum(EXTRACT(EPOCH FROM resuelta_en) - EXTRACT(EPOCH FROM iniciada_en)) / 3600 /
                count(*))::numeric, 2)%s"""
                                .formatted(resueltas)));
        assertThat(c.get(1).personas().total()).isEqualTo(2);
        assertThat(de(c, 2).codigo()).isEqualTo("RECHAZO_DE_IDENTIDAD");
        assertThat(de(c, 2).denominador()).isEqualByComparingTo("3");
        assertThat(de(c, 2).valor())
                .isEqualByComparingTo(directo(
                        """
                SELECT round(100.0 * count(*) FILTER (WHERE estado = 'RECHAZADA') / count(*), 2)%s"""
                                .formatted(resueltas)));
        // Una persona con rechazo y una sin ninguno: el menor de los dos grupos.
        assertThat(c.get(2).personas().total()).isEqualTo(1);
    }

    @Test
    @DisplayName("sin revisiones en el periodo: el tiempo y el rechazo no tienen valor")
    void vacio() {
        var c = calcular("1981-01");

        assertThat(de(c, 1).motivo()).isEqualTo(Motivo.SIN_DATOS);
        assertThat(de(c, 2).motivo()).isEqualTo(Motivo.SIN_DATOS);
    }
}
