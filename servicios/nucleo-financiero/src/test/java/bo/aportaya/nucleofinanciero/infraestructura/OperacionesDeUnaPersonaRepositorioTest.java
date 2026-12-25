package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La ventana de una persona cuesta lo mismo con pocas o con muchas operaciones ajenas. Se cuentan paginas leidas y no
 * milisegundos: el resultado no depende de la maquina. Todo ocurre en una transaccion que se deshace.
 */
class OperacionesDeUnaPersonaRepositorioTest {

    private static final int AJENAS = 20_000;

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
                sembrar(dsl, persona, 20, 1);
                sembrar(dsl, null, 100, 100);
                long conPocas = paginas(dsl, persona);
                sembrar(dsl, null, AJENAS, 500);
                long conMuchas = paginas(dsl, persona);
                assertThat(conMuchas).as("con pocas fueron %d", conPocas).isLessThanOrEqualTo(conPocas * 2 + 50);
            } finally {
                conexion.rollback();
            }
        }
    }

    private static long paginas(DSLContext dsl, UUID persona) throws Exception {
        for (String tabla : new String[] {"cuenta_billetera", "transaccion_billetera", "movimiento_billetera"}) {
            dsl.execute("ANALYZE nucleo_financiero." + tabla);
        }
        String plan = dsl.fetchOne(
                        "EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON) " + OperacionesConfirmadasRepositorio.DE_LA_PERSONA,
                        persona,
                        OffsetDateTime.now().minusDays(10),
                        0L,
                        500)
                .get(0)
                .toString();
        var raiz = new ObjectMapper().readTree(plan).get(0).get("Plan");
        assertThat(raiz.get("Actual Rows").asInt()).as("trae las de la persona").isEqualTo(20);
        return raiz.get("Shared Hit Blocks").asLong()
                + raiz.get("Shared Read Blocks").asLong();
    }

    /** Transacciones con sus dos patas, repartidas entre {@code cuentas} billeteras. */
    private static void sembrar(DSLContext dsl, UUID persona, int cuantas, int cuentas) {
        dsl.execute(
                """
                WITH cuentas AS (
                  INSERT INTO nucleo_financiero.cuenta_billetera
                      (numero_cuenta, tipo, usuario_id, moneda, estado, nivel_debida_diligencia, fecha_apertura)
                  SELECT 'R-' || left(replace(gen_random_uuid()::text, '-', ''), 18), 'USUARIO', COALESCE(?::uuid, gen_random_uuid()), 'BOB', 'ACTIVA',
                         'ESTANDAR', now()
                    FROM generate_series(1, ?)
                  RETURNING id
                ), numeradas AS (
                  SELECT id, row_number() OVER () AS n FROM cuentas
                ), nuevas AS (
                  INSERT INTO nucleo_financiero.transaccion_billetera
                      (tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal, clave_idempotencia, hash_registro)
                  SELECT 'RECARGA', 'APLICADA', 'BOB', 10, 'ORDEN_RECARGA', gen_random_uuid(), 'APP', gen_random_uuid(),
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
