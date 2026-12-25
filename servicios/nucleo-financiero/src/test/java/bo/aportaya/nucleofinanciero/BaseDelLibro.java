package bo.aportaya.nucleofinanciero;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * Lo que comparten las pruebas del libro y su control: un operador, y filas sinteticas del mayor y de la billetera.
 *
 * <p>Los asientos rotos no se pueden escribir por el camino normal: la base los rechaza (R-AUD-05, R-AUD-12). Aca se escriben
 * con {@code session_replication_role = replica}, que solo puede usar el duenio de la base, para probar justamente que el
 * control los encuentra si alguien salto esos disparadores. Se borran al terminar: el contenedor es de toda la suite.
 */
abstract class BaseDelLibro extends BaseConRolReal {

    /** Un dia que ninguna otra prueba usa: el control del periodo se puede afirmar entero. */
    static final String DIA = "2026-02-10";

    static final String PERIODO = "?desde=" + DIA + "&hasta=" + DIA;

    UUID operador;

    @BeforeEach
    void operador() {
        operador = fixtura.usuario();
        borrarElDia();
    }

    @AfterEach
    void borrarElDia() {
        sinDisparadores(
                """
                DELETE FROM nucleo_financiero.movimiento_billetera m USING nucleo_financiero.transaccion_billetera t
                 WHERE t.id = m.transaccion_id AND t.clave_idempotencia LIKE 'libro-%'
                """);
        sinDisparadores("DELETE FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia LIKE 'libro-%'");
        sinDisparadores("DELETE FROM nucleo_financiero.movimiento_contable WHERE descripcion = 'Prueba del libro'");
        sinDisparadores("DELETE FROM nucleo_financiero.asiento_contable WHERE glosa LIKE '%Prueba del libro'");
    }

    /** Como entra el personal de Finanzas: rol de sesion BACKOFFICE y el permiso en el token. */
    Http libro(String ruta) {
        return pedirComo(operador, "BACKOFFICE", "/contabilidad/" + ruta, "CONTABILIDAD_LIBRO_LEER");
    }

    static void sinDisparadores(String sql, Object... valores) {
        dslFixtura.transaction(c -> {
            c.dsl().execute("SET LOCAL session_replication_role = replica");
            c.dsl().execute(sql, valores);
        });
    }

    /** Un movimiento de billetera sintetico de {@link #DIA}, con la plata de la persona de la prueba. */
    UUID movimiento(String tipo, String origenTipo, UUID origenId, String monto, String moneda, UUID asiento) {
        return movimientoDe(billetera, tipo, origenTipo, origenId, monto, moneda, asiento);
    }

    UUID movimientoDe(
            UUID cuenta, String tipo, String origenTipo, UUID origenId, String monto, String moneda, UUID asiento) {
        UUID id = UUID.randomUUID();
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.transaccion_billetera
                    (id, tipo, estado, moneda, monto_total, asiento_contable_id, origen_tipo, origen_id, canal,
                     clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
                VALUES (?, ?, 'APLICADA', ?, ?, ?::uuid, ?, ?, 'API', ?, repeat('a', 64), ?::timestamptz, now())
                """,
                id,
                tipo,
                moneda,
                new BigDecimal(monto),
                asiento,
                origenTipo,
                origenId,
                "libro-" + id,
                DIA + "T23:30:00-04:00");
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.movimiento_billetera
                    (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto, saldo_disponible_posterior,
                     saldo_retenido_posterior, glosa, registrado_en)
                VALUES (gen_random_uuid(), ?, ?, 1, 'CREDITO', ?, 0, 0, 'Prueba del libro', now())
                """,
                id,
                cuenta,
                new BigDecimal(monto));
        return id;
    }

    /** Un asiento de {@link #DIA} con esas lineas {@code cuenta|debe|haber|moneda}; ninguna si no se pasan. */
    UUID asiento(String origenTipo, UUID origenId, UUID reversaDe, String glosa, String... lineas) {
        UUID id = UUID.randomUUID();
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.asiento_contable
                    (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                VALUES (?, ?::timestamptz, ?, ?, ?, ?, ?::uuid)
                """,
                id,
                DIA + "T23:30:00-04:00",
                glosa + "Prueba del libro",
                origenTipo,
                origenId,
                reversaDe == null ? "CONFIRMADO" : "REVERSADO",
                reversaDe);
        for (String linea : lineas) {
            String[] l = linea.split("\\|");
            sinDisparadores(
                    """
                    INSERT INTO nucleo_financiero.movimiento_contable
                        (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                    SELECT gen_random_uuid(), ?, id, ?::numeric, ?::numeric, ?, 'Prueba del libro'
                      FROM nucleo_financiero.cuenta_contable WHERE codigo = ?
                    """,
                    id,
                    l[1],
                    l[2],
                    l[3],
                    l[0]);
        }
        return id;
    }

    UUID asientoCuadrado(String origenTipo, UUID origenId, String monto) {
        return asiento(origenTipo, origenId, null, "", debe(monto, "BOB"), haber(monto, "BOB"));
    }

    static String debe(String monto, String moneda) {
        return FixturaDeEspejo.actual().codigoCustodia() + "|" + monto + "|0.00|" + moneda;
    }

    static String haber(String monto, String moneda) {
        return FixturaDeEspejo.actual().codigoSaldoUsuarios() + "|0.00|" + monto + "|" + moneda;
    }

    int rastros(UUID afectado, String operacion) {
        return contar(
                """
                SELECT count(*)::int FROM comun.registro_acceso_datos
                 WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND operacion = ?
                """,
                operador,
                afectado,
                operacion);
    }
}
