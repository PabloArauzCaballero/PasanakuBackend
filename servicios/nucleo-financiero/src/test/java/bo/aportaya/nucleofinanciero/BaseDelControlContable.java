package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.CU230ControlarElLibro;
import bo.aportaya.nucleofinanciero.aplicacion.CU230ControlarElLibro.Corrida;
import bo.aportaya.nucleofinanciero.aplicacion.ResolverCasoContable;
import bo.aportaya.nucleofinanciero.infraestructura.CasosContablesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ControlDeMasasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jooq.DSLContext;

/**
 * CU-230 · armado comun. El dueño deja la base coincidiendo dentro de una transaccion que se deshace, y el control corre ahi
 * mismo con {@code svc_nucleo_financiero}: sus permisos son los de verdad.
 */
abstract class BaseDelControlContable extends BaseDeCustodia {

    /** Las 04:20 de La Paz de un dia posterior a cualquier asiento de las otras pruebas. */
    static final Instant PRIMERA = Instant.parse("2090-03-02T08:20:00Z");

    static final Instant SEGUNDA = PRIMERA.plus(Duration.ofMinutes(30));
    static final LocalDate DIA = LocalDate.of(2090, 3, 1);

    void coincidiendo(Consumer<DSLContext> prueba) {
        desdeCero(d -> {
            // Lo que dejaron otras pruebas: el libro pasa a decir lo que dicen sus billeteras.
            igualar(d, "2.1.01", "USUARIO", "CUSTODIA_INVERSION");
            igualar(d, "2.1.02", "GRUPO");
            igualar(d, "2.1.03", "FONDO_GARANTIA", "FONDO_GRUPO");
            igualar(d, "2.1.04", "SUSPENSO_NO_IDENTIFICADO");
            igualar(d, "2.3.02", "SOCIO_COMERCIAL", "OBLIGACION_ALIADOS");
            d.execute("UPDATE nucleo_financiero.cuenta_custodia SET estado = 'INACTIVA' WHERE estado = 'ACTIVA'");
            prueba.accept(d);
        });
    }

    private static void igualar(DSLContext d, String codigo, String... tipos) {
        d.execute(
                """
                UPDATE nucleo_financiero.cuenta_contable SET saldo = (SELECT COALESCE(SUM(saldo_total), 0)
                  FROM nucleo_financiero.cuenta_billetera WHERE moneda = 'BOB' AND tipo = ANY(?))
                 WHERE codigo = ?
                """,
                tipos,
                codigo);
    }

    static UUID custodia(DSLContext d) {
        UUID id = UUID.randomUUID();
        d.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_custodia
                       (id, tipo, entidad_financiera, numero_cuenta_cifrado, version_llave, numero_enmascarado, moneda,
                        saldo_segun_banco, saldo_segun_libro, fecha_saldo, contrato_referencia, es_principal, estado, abierta_en)
                VALUES (?, 'CUENTA_ENCAJE', 'Banco de prueba', 'cifrado', 1, '****0230', 'BOB', 0, 0, now(), 'CTR-230', false,
                        'ACTIVA', now())
                """,
                id);
        return id;
    }

    static void conciliar(DSLContext d, UUID custodia, LocalDate fecha, BigDecimal banco, String transito) {
        d.execute(
                """
                INSERT INTO nucleo_financiero.conciliacion_custodia
                       (id, cuenta_custodia_id, fecha, saldo_dinero_electronico, saldo_custodia, saldo_en_transito, cumple_encaje,
                        estado, ejecutada_en)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, CAST(? AS numeric), true, 'CUADRADA', now())
                """,
                custodia,
                fecha,
                banco,
                banco,
                transito);
    }

    static BigDecimal libroDeCustodia(DSLContext d) {
        return d.fetchSingle(
                        """
                        SELECT COALESCE(SUM(m.debe - m.haber), 0) FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE c.codigo IN ('1.1.01', '1.1.02') AND c.moneda = 'BOB'
                        """)
                .get(0, BigDecimal.class);
    }

    Corrida correr(DSLContext d, Instant cuando) {
        return comoServicio(d, () -> new CU230ControlarElLibro(
                        new Datos(d),
                        new ControlDeMasasRepositorio(),
                        Reloj.fijo(cuando),
                        Duration.ofMinutes(10),
                        Duration.ofHours(26))
                .correr(comoSistema()));
    }

    static ResolverCasoContable casos(DSLContext d) {
        return new ResolverCasoContable(new Datos(d), new CasosContablesRepositorio(), Reloj.fijo(SEGUNDA));
    }

    static ContextoSesion persona(UUID id) {
        return ContextoSesion.de(id, "CONTABILIDAD", new Traza(UUID.randomUUID().toString()));
    }

    static <T> T comoServicio(DSLContext d, Supplier<T> que) {
        d.execute("SET LOCAL ROLE svc_nucleo_financiero");
        T salida = que.get();
        d.execute("RESET ROLE");
        return salida;
    }

    /** Lo que dio la ultima corrida para esa clave: resultado y si quedo confirmada. */
    static List<Object> resultado(DSLContext d, String comparacion, String clave) {
        var fila = d.fetchOne(
                """
                SELECT r.resultado, r.confirmada FROM nucleo_financiero.resultado_control_contable r
                 WHERE r.comparacion = ? AND r.clave = ? AND r.moneda = 'BOB'
                   AND r.control_contable_id = (SELECT id FROM nucleo_financiero.control_contable
                                                 ORDER BY corrido_en DESC, id DESC LIMIT 1)
                """,
                comparacion,
                clave);
        return fila == null ? List.of() : fila.intoList();
    }

    static List<String> casosDe(DSLContext d, String comparacion, String clave) {
        return d.fetch(
                        """
                        SELECT estado || ' ' || diferencia_al_abrir::text AS caso FROM nucleo_financiero.caso_contable
                         WHERE comparacion = ? AND clave = ? AND moneda = 'BOB' ORDER BY abierto_en, id
                        """,
                        comparacion,
                        clave)
                .getValues("caso", String.class);
    }

    static List<Object> alarmaDelControl(DSLContext d) {
        d.execute("SET LOCAL ROLE rol_alarmas");
        var fila = d.fetchSingle(
                        "SELECT casos_sin_cerrar, sin_explicar, sin_dato FROM aportes.fn_ops_control_contable()")
                .intoList();
        d.execute("RESET ROLE");
        return fila;
    }
}
