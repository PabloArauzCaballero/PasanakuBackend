package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.LiberarRetencionesVencidas;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionesVencidasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Condicion 250 · el trabajo que suelta lo vencido, con el reloj que cada prueba necesite. */
abstract class BaseDeRetencionesVencidas extends BaseDePagoAlAliado {

    static final Reloj EN_OCHO_DIAS = () -> Instant.now().plus(Duration.ofDays(8));

    LiberarRetencionesVencidas vencidas;

    @BeforeEach
    void elTrabajo() {
        // El trabajo mira toda la base, y la comparten las demas pruebas: lo que dejaron vigente no es de estos casos.
        dslFixtura.execute(
                """
                UPDATE nucleo_financiero.retencion_saldo
                   SET estado = 'LIBERADA', reclamo_resuelto_en = CASE WHEN reclamo_id IS NOT NULL THEN now() END
                 WHERE estado = 'VIGENTE' AND expira_en IS NOT NULL AND id <> ?
                """,
                retencion);
        vencidas = trabajo(EN_OCHO_DIAS, Duration.ofHours(1));
    }

    final LiberarRetencionesVencidas trabajo(Reloj reloj, Duration margenDeCompra) {
        return new LiberarRetencionesVencidas(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new RetencionesVencidasRepositorio(),
                new CuentaBilleteraRepositorio(),
                retencionConReloj(reloj),
                reloj,
                margenDeCompra);
    }

    static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    final UUID compraDe(String monto) {
        return retenerCompraAAliado(monto, UUID.randomUUID(), Optional.empty());
    }

    /** Las que esta base no crea por un caso de uso desde aca: con su motivo y su referencia, vencidas dentro de ocho dias. */
    final UUID otra(UUID billetera, String motivo, String referencia, boolean vence) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.retencion_saldo (id, cuenta_billetera_id, motivo, referencia_tipo, referencia_id, monto, estado, expira_en)
                VALUES (?, ?, ?, ?, ?, 1.00, 'VIGENTE', CASE WHEN ? THEN now() + interval '7 days' END)
                """,
                id,
                billetera,
                motivo,
                referencia,
                referencia == null ? null : UUID.randomUUID(),
                vence);
        return id;
    }

    final String saldos() {
        var f = dslFixtura.fetchOne(
                "SELECT saldo_disponible::text, saldo_retenido::text FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                cuenta);
        return f.get(0) + " / " + f.get(1);
    }

    /** Lo que dice el libro: disponible mas retenido. Soltar no mueve plata, asi que no cambia. */
    final void cuadraConElLibro(String total) {
        BigDecimal libro = (BigDecimal) dslFixtura.fetchValue(
                "SELECT SUM(CASE sentido WHEN 'CREDITO' THEN monto ELSE -monto END) FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id = ?",
                cuenta);
        BigDecimal cache = (BigDecimal) dslFixtura.fetchValue(
                "SELECT saldo_disponible + saldo_retenido FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                cuenta);
        assertThat(libro).isEqualByComparingTo(total).isEqualByComparingTo(cache);
    }

    final int avisosDe(UUID id) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.retencion_liberada' AND agregado_id = ?",
                id);
    }
}
