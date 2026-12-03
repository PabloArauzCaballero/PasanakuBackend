package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.SalidaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes.Resultado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.Record;
import org.junit.jupiter.api.AfterEach;

/**
 * B-47 · el armado comun de las pruebas del contra-asiento de CU-14 ({@code CU14ContraAsiento*Test}): aportes
 * aplicados de verdad, actos de CU-14 con el rol real de la aplicacion, lectura del mayor y la consulta de CUADRE.
 */
abstract class BaseDeContraAsiento extends BaseDeAportes {

    private static final String MOTIVO = "El aporte se cobro por error de conciliacion y se devuelve completo";

    @AfterEach
    void limpiar() {
        // Solo lo que se puede borrar (limites, solicitudes): el libro y el mayor son append-only (R-AUD-01).
        fixtura.limpiarBilleteras();
    }

    /** Un aporte de {@code monto} aplicado de verdad: transaccion de billetera + asiento PAGO enlazados. */
    record Aplicado(Aporte aporte, UUID transaccion, UUID asiento) {}

    Aplicado aporteAplicado(String monto) {
        Aporte a = aporte("1000.00");
        var salida = procesar(cobrado(a, monto));
        assertThat(salida.resultado()).isEqualTo(Resultado.APLICADO);
        return new Aplicado(
                a, salida.transaccionId().orElseThrow(), salida.asientoId().orElseThrow());
    }

    /** Un acto de CU-14 con el rol real de la aplicacion. {@code SET LOCAL ROLE} muere con la transaccion. */
    <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return acto.get();
        });
    }

    /**
     * Quien pide y quien autoriza un reverso es un operador: {@code REVERSO_AUTORIZAR} es un permiso de backoffice y su
     * token trae {@code rol = BACKOFFICE}. Con {@code PARTICIPANTE} la politica de fila (pol_movimiento_billetera_titular)
     * esconde los movimientos de cuentas ajenas y R-BIL-01 no los ve al cerrar: no es el camino real.
     */
    static ContextoSesion operador(UUID usuario) {
        return ContextoSesion.de(
                usuario, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    UUID solicitar(UUID original, String clave, ContextoSesion solicita) {
        return comoServicio(
                        () -> reversoCU.solicitar(new EntradaReverso(clave, original, "ANULACION", MOTIVO), solicita))
                .solicitudId();
    }

    SalidaReverso autorizar(UUID solicitud, UUID autoriza) {
        return comoServicio(() -> reversoCU.autorizar(solicitud, operador(autoriza)));
    }

    /** Los contra-asientos del asiento original: los que lo nombran en {@code asiento_reversa_id}. */
    List<UUID> contraAsientosDe(UUID asientoOriginal) {
        return dsl.fetch(
                        "SELECT id FROM nucleo_financiero.asiento_contable WHERE asiento_reversa_id = ?",
                        asientoOriginal)
                .map(r -> r.get(0, UUID.class));
    }

    /** debe/haber de un asiento, por cuenta, con su moneda: para comparar el inverso exacto. */
    List<String> lineasDe(UUID asiento) {
        return dsl.fetch(
                        """
                        SELECT c.codigo, m.debe, m.haber, m.moneda FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE m.asiento_id = ? ORDER BY c.codigo
                        """,
                        asiento)
                .map(r -> r.get(0) + "|" + r.get(1, BigDecimal.class).setScale(2) + "|"
                        + r.get(2, BigDecimal.class).setScale(2) + "|"
                        + r.get(3, String.class).trim());
    }

    /**
     * CUADRE mayor contra billetera para la operacion y su reverso (la consulta que se pega en la evidencia). Por
     * transaccion: lo que movio la billetera y lo que asento el mayor. Y en neto, original + espejo: cada billetera y cada
     * cuenta del mayor vuelven a cero.
     */
    static final String CUADRE =
            """
            WITH par AS (SELECT unnest(?::uuid[]) AS transaccion_id)
            SELECT
              (SELECT COALESCE(SUM(t.monto_total), 0) FROM nucleo_financiero.transaccion_billetera t
                 JOIN par ON par.transaccion_id = t.id)                                          AS billetera_movida,
              (SELECT COALESCE(SUM(m.debe), 0) FROM nucleo_financiero.movimiento_contable m
                 JOIN nucleo_financiero.transaccion_billetera t ON t.asiento_contable_id = m.asiento_id
                 JOIN par ON par.transaccion_id = t.id)                                          AS mayor_debe,
              (SELECT COALESCE(SUM(m.haber), 0) FROM nucleo_financiero.movimiento_contable m
                 JOIN nucleo_financiero.transaccion_billetera t ON t.asiento_contable_id = m.asiento_id
                 JOIN par ON par.transaccion_id = t.id)                                          AS mayor_haber,
              (SELECT count(*) FROM (
                 SELECT mb.cuenta_billetera_id FROM nucleo_financiero.movimiento_billetera mb
                   JOIN par ON par.transaccion_id = mb.transaccion_id
                  GROUP BY mb.cuenta_billetera_id
                 HAVING SUM(CASE WHEN mb.sentido = 'CREDITO' THEN mb.monto ELSE -mb.monto END) <> 0) x)
                                                                                                  AS billeteras_sin_volver_a_cero,
              (SELECT count(*) FROM (
                 SELECT m.cuenta_id FROM nucleo_financiero.movimiento_contable m
                   JOIN nucleo_financiero.transaccion_billetera t ON t.asiento_contable_id = m.asiento_id
                   JOIN par ON par.transaccion_id = t.id
                  GROUP BY m.cuenta_id HAVING SUM(m.debe - m.haber) <> 0) y)                    AS cuentas_del_mayor_sin_volver_a_cero
            """;

    Record cuadre(UUID... transacciones) {
        return dsl.fetchOne(CUADRE, (Object) transacciones);
    }

    /** CU-24 armado como en la aplicacion, para el camino que corrige el mayor por fuera de CU-14. */
    static bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento mayorCU() {
        return new bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento(
                new bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio(),
                new bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio(),
                new bo.aportaya.plataforma.mensajeria.Outbox("nucleo_financiero"),
                bo.aportaya.plataforma.dominio.Reloj.delSistema());
    }

    /**
     * El grupo gasta {@code monto}: una transaccion cuadrada por el LIBRO hacia la cuenta puente (sintetica, como
     * {@code FixturaDeBilletera.acreditar}). Las tres sentencias en una transaccion porque R-BIL-01 es diferido.
     */
    void sacarDelGrupo(UUID cuentaGrupo, BigDecimal monto) {
        UUID destino = fixtura.puenteDeCustodia();
        dslFixtura.transaction(config -> {
            var tx = org.jooq.impl.DSL.using(config);
            UUID id = UUID.randomUUID();
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.transaccion_billetera
                        (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal,
                         clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
                    VALUES (?, 'AJUSTE_OPERATIVO', 'APLICADA', 'BOB', ?, 'AJUSTE', gen_random_uuid(), 'API',
                            ?, repeat('a', 64), now(), now())
                    """,
                    id,
                    monto,
                    "gasto-" + id);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_billetera
                        (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                         saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                    VALUES (gen_random_uuid(), ?, ?, 1, 'DEBITO', ?, 0, 0, 'El grupo gasta lo cobrado', now())
                    """,
                    id,
                    cuentaGrupo,
                    monto);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_billetera
                        (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                         saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                    VALUES (gen_random_uuid(), ?, ?, 2, 'CREDITO', ?, 0, 0, 'Salida a custodia', now())
                    """,
                    id,
                    destino,
                    monto);
        });
    }
}
