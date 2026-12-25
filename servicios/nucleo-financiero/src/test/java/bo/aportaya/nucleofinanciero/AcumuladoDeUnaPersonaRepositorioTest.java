package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El acumulado de una persona cuesta lo mismo con pocas o con muchas operaciones ajenas: corre en cada operacion de dinero.
 * Se cuentan paginas leidas y no milisegundos, y todo ocurre en una transaccion que se deshace.
 */
class AcumuladoDeUnaPersonaRepositorioTest {

    @Test
    @DisplayName("rendimiento: con 20.000 operaciones ajenas lee casi las mismas paginas que con 100")
    void noCreceConLasAjenas() throws Exception {
        try (var conexion = BaseDePrueba.conexion()) {
            conexion.setAutoCommit(false);
            try {
                DSLContext dsl = DSL.using(conexion, SQLDialect.POSTGRES);
                // Carga masiva sintetica: sin los triggers del libro, que confirman de a una y no son lo que se mide.
                dsl.execute("SET LOCAL session_replication_role = replica");
                UUID persona = UUID.randomUUID();
                UUID umbral = dsl.fetchOne(
                                """
                                INSERT INTO catalogo.umbral_reporte_uif
                                    (formulario, inciso, concepto_operacion, es_acumulado, umbral_usd,
                                     ventana_dias_calendario, exige_declaracion_origen_destino, reinicia_tras_superar,
                                     base_normativa, vigente_desde, activo)
                                VALUES ('PCC-01', 'z', 'CARGA_BILLETERA', true, 1000, 3, true, true, 'Sintetico',
                                        DATE '2001-01-01', false)
                                RETURNING id
                                """)
                        .get(0, UUID.class);
                sembrar(dsl, persona, 20, 1);
                sembrar(dsl, null, 100, 100);
                long conPocas = paginas(dsl, persona, umbral);
                sembrar(dsl, null, 20_000, 500);
                long conMuchas = paginas(dsl, persona, umbral);
                assertThat(conMuchas).as("con pocas fueron %d", conPocas).isLessThanOrEqualTo(conPocas * 2 + 50);
            } finally {
                conexion.rollback();
            }
        }
    }

    private static long paginas(DSLContext dsl, UUID persona, UUID umbral) throws Exception {
        for (String tabla : new String[] {"cuenta_billetera", "transaccion_billetera", "movimiento_billetera"}) {
            dsl.execute("ANALYZE nucleo_financiero." + tabla);
        }
        String consulta = "SELECT * FROM aportes.fn_uif_acumulado(?, ?, current_date, 9223372036854775807)";
        assertThat(dsl.fetchOne(consulta, persona, umbral).get("monto", java.math.BigDecimal.class))
                .as("suma las veinte de la persona")
                .isEqualByComparingTo("200");
        String plan = dsl.fetchOne("EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON) " + consulta, persona, umbral)
                .get(0)
                .toString();
        var raiz = new ObjectMapper().readTree(plan).get(0).get("Plan");
        return raiz.get("Shared Hit Blocks").asLong()
                + raiz.get("Shared Read Blocks").asLong();
    }

    /** Transacciones en dolares con sus dos patas, repartidas entre {@code cuentas} billeteras. */
    private static void sembrar(DSLContext dsl, UUID persona, int cuantas, int cuentas) {
        dsl.execute(
                """
                WITH cuentas AS (
                  INSERT INTO nucleo_financiero.cuenta_billetera
                      (numero_cuenta, tipo, usuario_id, moneda, estado, nivel_debida_diligencia, fecha_apertura)
                  SELECT 'R-' || left(replace(gen_random_uuid()::text, '-', ''), 18), 'USUARIO',
                         COALESCE(?::uuid, gen_random_uuid()), 'USD', 'ACTIVA', 'ESTANDAR', now()
                    FROM generate_series(1, ?)
                  RETURNING id
                ), numeradas AS (
                  SELECT id, row_number() OVER () AS n FROM cuentas
                ), nuevas AS (
                  INSERT INTO nucleo_financiero.transaccion_billetera
                      (tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal, clave_idempotencia, hash_registro)
                  SELECT 'RECARGA', 'APLICADA', 'USD', 10, 'ORDEN_RECARGA', gen_random_uuid(), 'APP', gen_random_uuid(),
                         md5(g::text)
                    FROM generate_series(1, ?) g
                  RETURNING id, secuencia
                )
                INSERT INTO nucleo_financiero.movimiento_billetera
                    (transaccion_id, cuenta_billetera_id, orden, sentido, monto, glosa)
                SELECT t.id, c.id, pata, CASE pata WHEN 1 THEN 'DEBITO' ELSE 'CREDITO' END, 10, 'prueba'
                  FROM nuevas t
                  JOIN numeradas c ON c.n = 1 + t.secuencia % ?
                 CROSS JOIN generate_series(1, 2) pata
                """,
                persona, cuentas, cuantas, cuentas);
    }
}
