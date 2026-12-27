package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.ApagarPagosAutomaticos;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.DatosAjenosNoDisponibles;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.trabajos.PagoAutomaticoDiario;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Quien ya tenia encendido el pago automatico, que no cobra: se le apaga y se le avisa una vez. Con el rol real de la base
 * y el adaptador que corre hoy ({@link DatosAjenosNoDisponibles}).
 */
class CU21PagoAutomaticoApagadoTest extends BaseDeObligacionesDelParticipante {

    private void corridaDelDia() {
        conElTrabajo(PagoAutomaticoDiario::correr);
    }

    private void conElTrabajo(java.util.function.Consumer<PagoAutomaticoDiario> que) {
        var apagar = new ApagarPagosAutomaticos(
                datosDelServicio,
                new PagoAutomaticoRepositorio(),
                new AuditoriaRepositorio(),
                new Outbox("aportes"),
                Reloj.delSistema());
        // El cobro no se arma: sin conexion no se lo llama, y si se lo llamara esto fallaria.
        var diario = new PagoAutomaticoDiario(null, apagar, new DatosAjenosNoDisponibles());
        new TransactionTemplate(transaccionesDelServicio).executeWithoutResult(t -> que.accept(diario));
    }

    private void encendido(UUID participante) {
        dslFixtura.execute(
                "INSERT INTO aportes.preferencia_pago_automatico (participante_id, activo, actualizado_en) VALUES (?, true, now())",
                participante);
    }

    private int avisos(UUID participante) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.pago_automatico_apagado' AND agregado_id = ?",
                participante);
    }

    private int encendidas(UUID participante) {
        return contar(
                "SELECT count(*)::int FROM aportes.preferencia_pago_automatico WHERE activo AND participante_id = ?",
                participante);
    }

    @Test
    @DisplayName(
            "cuadre · al arrancar apagado lo apaga y avisa enseguida, sin esperar a la corrida; la corrida no avisa de nuevo")
    void alArrancar() {
        UUID participante = caso().primera().participanteId();
        encendido(participante);

        conElTrabajo(PagoAutomaticoDiario::alArrancar);

        assertThat(encendidas(participante)).isZero();
        corridaDelDia();
        assertThat(avisos(participante)).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre · la corrida lo apaga, deja rastro y avisa una sola vez; la cuota sigue igual y sin pagos")
    void apagaYAvisaUnaVez() {
        Caso c = caso();
        UUID participante = c.primera().participanteId();
        encendido(participante);

        corridaDelDia();
        corridaDelDia();

        assertThat(encendidas(participante)).isZero();
        assertThat(avisos(participante)).isEqualTo(1);
        var carga = dslFixtura.fetchOne(
                """
                SELECT payload->>'participanteId' AS participante, payload->>'grupoId' AS grupo, payload->>'motivo' AS motivo,
                       (SELECT count(*)::int FROM jsonb_object_keys(payload::jsonb)) AS campos
                  FROM aportes.evento_dominio WHERE tipo = 'aportes.pago_automatico_apagado' AND agregado_id = ?
                """,
                participante);
        assertThat(carga.get("participante", String.class)).isEqualTo(participante.toString());
        assertThat(carga.get("grupo", String.class))
                .isEqualTo(c.primera().grupoId().toString());
        assertThat(carga.get("motivo", String.class)).isEqualTo("NO_DISPONIBLE");
        assertThat(carga.get("campos", Integer.class)).isEqualTo(3);
        // La consulta de docs/operacion/pago-automatico-apagado.md
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'preferencia_pago_automatico' AND entidad_id = ?",
                        participante))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?",
                        c.primera().id()))
                .isZero();
    }

    @Test
    @DisplayName("cuadre · si la persona ya pago una cuota con su saldo, el aviso dice a quien; si no, el campo no va")
    void diceAQuien() {
        Caso c = caso();
        UUID sinPagos = caso().primera().participanteId();
        encendido(c.primera().participanteId());
        encendido(sinPagos);
        dslFixtura.execute(
                """
                INSERT INTO aportes.pago (obligacion_id, monto, moneda, canal, estado, fecha_hora_pago, referencia_proveedor,
                                          registrado_por, clave_idempotencia)
                VALUES (?, 10.00, 'BOB', 'BILLETERA_MOVIL', 'ACREDITADO', now(), 'ref-' || gen_random_uuid(), ?, 'k-aviso')
                """,
                c.primera().id(),
                c.usuario());

        corridaDelDia();

        assertThat(aQuien(c.primera().participanteId())).isEqualTo(c.usuario().toString());
        assertThat(aQuien(sinPagos)).isNull();
    }

    private String aQuien(UUID participante) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT payload->>'usuarioId' FROM aportes.evento_dominio
                         WHERE tipo = 'aportes.pago_automatico_apagado' AND agregado_id = ?
                        """,
                        participante)
                .get(0, String.class);
    }

    @Test
    @DisplayName("rechaza avisar a quien no lo tenia encendido")
    void apagadaNoAvisa() {
        Caso c = caso();
        encendido(c.primera().participanteId());
        dslFixtura.execute(
                "UPDATE aportes.preferencia_pago_automatico SET activo = false WHERE participante_id = ?",
                c.primera().participanteId());

        corridaDelDia();

        assertThat(avisos(c.primera().participanteId())).isZero();
    }

    @Test
    @DisplayName("concurrencia · dos replicas a la vez: un solo aviso")
    void dosReplicas() throws Exception {
        Caso c = caso();
        encendido(c.primera().participanteId());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var una = pool.submit(this::corridaDelDia);
            var otra = pool.submit(this::corridaDelDia);
            una.get();
            otra.get();
        }

        assertThat(encendidas(c.primera().participanteId())).isZero();
        assertThat(avisos(c.primera().participanteId())).isEqualTo(1);
    }
}
