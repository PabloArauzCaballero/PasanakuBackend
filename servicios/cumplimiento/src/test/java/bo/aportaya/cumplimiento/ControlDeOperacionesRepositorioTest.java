package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El control de debidos contra generados recorre toda la plataforma: su costo no puede crecer con el cuadrado. */
class ControlDeOperacionesRepositorioTest extends EscenarioDeUmbrales {

    @Test
    @DisplayName("rendimiento: con 40.000 operaciones responde dentro del tope y cuenta las que faltan")
    void noCreceConElCuadrado() throws Exception {
        // Medido con 100.000 filas: 1,6 s. Comparando todas contra todas, 10.000 ya tardaban 6 s y 40.000 no entran.
        try (var conexion = BaseDePrueba.conexion()) {
            conexion.setAutoCommit(false);
            try {
                var d = DSL.using(conexion, SQLDialect.POSTGRES);
                d.execute("SET LOCAL session_replication_role = replica");
                d.execute(
                        """
                        INSERT INTO cumplimiento.operacion_evaluada_uif
                            (transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto, moneda,
                             tipo_cambio_aplicado, monto_equivalente_usd, fecha_operacion, ocurrida_en, estado,
                             evaluada_en)
                        SELECT gen_random_uuid(), 90000000 + g, md5('persona-' || (g % 4000))::uuid, 'RECARGA',
                               'CARGA_BILLETERA', x.usd, 'USD', 1, x.usd, ?::date, ?::timestamptz, 'EVALUADA', now()
                          FROM generate_series(1, 40000) g
                         CROSS JOIN LATERAL (SELECT CASE WHEN g <= 25 THEN 1000 ELSE 1 END AS usd) x
                        """,
                        DIA, mediodia(0));
                d.execute("ANALYZE cumplimiento.operacion_evaluada_uif");
                d.execute("SET LOCAL statement_timeout = '20s'");
                int faltan = d.fetchOne(
                                """
                                SELECT count(DISTINCT usuario_id)::int
                                  FROM cumplimiento.fn_uif_formularios_faltantes(?::date, ?::date)
                                """,
                                DIA,
                                DIA)
                        .get(0, Integer.class);
                assertThat(faltan).isEqualTo(25);
            } finally {
                conexion.rollback();
            }
        }
    }
}
