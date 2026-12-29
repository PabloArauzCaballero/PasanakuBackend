package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.ConsultarMiCobro;
import bo.aportaya.entregas.aplicacion.LecturaDeMiCobro;
import bo.aportaya.entregas.infraestructura.LecturaDeEntregasRepositorio;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CU-22 · «tu turno esta en proceso» en {@code GET /entregas/mi-cobro} (6.3.0), contra la base real y con el rol real
 * {@code svc_entregas}. Los avisos de {@code aportes} y {@code grupos} son los dobles de {@link BaseDeSagaAutomatica}.
 */
class CU22TurnoEnProcesoTest extends BaseDeSagaAutomatica {

    private LecturaDeMiCobro lectura;

    @BeforeEach
    void armarLaLectura() {
        dslFixtura.execute("DELETE FROM entregas.estado_saga");
        lectura = new LecturaDeMiCobro(
                new Datos(dsl),
                new LecturaDelBeneficiarioRepositorio(),
                new LecturaDeEntregasRepositorio(),
                Reloj.delSistema());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName(
            "Dado un periodo recaudado que todavia no se pudo fondear · Cuando el beneficiario mira su cobro · Entonces su turno esta en proceso, aunque no haya entrega")
    void sinEntregaTodavia() {
        var c = conTurno();
        assertThat(enProceso(c)).as("el turno no llego").isEmpty();

        saga(c, "INICIADA", null);

        assertThat(enProceso(c)).contains(c.e().turnoId());
        var otro = fixtura.miembro(c.e().grupoId());
        assertThat(leer(c, otro.participanteId())).as("no es el turno de otro").isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"AP-CU22-07", "AP-CU22-17"})
    @DisplayName("rls · LIMITE · una FALLIDA que espera a una persona tambien esta en proceso, y no se dice por que")
    void fallida(String motivo) {
        var c = conTurno();
        saga(c, "FALLIDA", motivo);

        assertThat(enProceso(c)).contains(c.e().turnoId());
    }

    @Test
    @DisplayName(
            "Dada una entrega frenada por una medida sobre la cuenta · Cuando el beneficiario mira su cobro · Entonces ve el mismo aviso que ante cualquier demora, sin el motivo")
    void medidaVigente() {
        var c = conTurno();
        cuentaDelBeneficiario(c, true);
        aportesConfirma(c, "6000.00");
        medidaVigente.set(true);
        automatica.recibir(aviso(c, "COMPLETO"));

        assertThat(enProceso(c)).contains(c.e().turnoId());
    }

    @Test
    @DisplayName("rls · LIMITE · con la orden emitida hoy no hace falta aviso; si la fecha paso sin acreditarse, si")
    void ordenadaYDemorada() {
        var c = ordenada();
        assertThat(enProceso(c)).isEmpty();

        seProgramoAyer(c);
        assertThat(enProceso(c)).contains(c.e().turnoId());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "ENTREGADA",
                "ANULADA",
                "REVERSADA",
                "RECHAZADA_POR_BENEFICIARIO",
                "BLOQUEADA_POR_FONDO_INCOMPLETO"
            })
    @DisplayName(
            "rls · INVALIDO · ni pagada, ni cerrada, ni con el pozo incompleto: eso ya lo dice el estado de la entrega")
    void estadosQueNoSon(String estado) {
        var c = ordenada();
        seProgramoAyer(c);
        dslFixtura.execute("UPDATE entregas.entrega_fondo SET estado = ? WHERE id = ?", estado, entregaDe(c));

        assertThat(enProceso(c)).isEmpty();
    }

    @Test
    @DisplayName("rls · INVALIDO · si una persona anulo el pago, no se promete que esta en proceso")
    void anulada() {
        var c = ordenada();
        seProgramoAyer(c);
        dslFixtura.execute("UPDATE entregas.orden_desembolso SET estado = 'RETENIDA' WHERE id = ?", ordenDe(c));
        assertThat(enProceso(c)).as("retenida, sin que nadie decidiera").contains(c.e().turnoId());

        dslFixtura.execute(
                """
                UPDATE entregas.orden_desembolso
                   SET estado = 'ANULACION_PENDIENTE', anulada_por = ?, anulada_en = now(), motivo_anulacion = 'Prueba sintetica de anulacion'
                 WHERE id = ?""",
                fixtura.usuario(), // R-DES-07: la anula otra persona, nunca quien cobra
                ordenDe(c));

        assertThat(enProceso(c)).isEmpty();

        dslFixtura.execute(
                "UPDATE entregas.orden_desembolso SET estado = 'CANCELADA', cancelacion_proveedor_ref = 'ref-sintetica' WHERE id = ?",
                ordenDe(c));
        assertThat(enProceso(c)).isEmpty();
    }

    @Test
    @DisplayName("rls · INVALIDO · cerrada por una persona, sin dueño o a la espera de recaudo: tampoco")
    void sagasQueNoSon() {
        var c = conTurno();
        saga(c, "FALLIDA", "ENTREGA_CERRADA_POR_UNA_PERSONA");
        assertThat(enProceso(c)).isEmpty();
        saga(c, "INICIADA", null);
        dslFixtura.execute(
                "UPDATE entregas.estado_saga SET datos = datos || jsonb_build_object('retenida', 'TURNO_SIN_TITULAR')");
        assertThat(enProceso(c)).isEmpty();
        saga(c, "EN_CURSO", null);
        assertThat(enProceso(c)).isEmpty();
        saga(c, "COMPLETADA", null);
        assertThat(enProceso(c)).isEmpty();
    }

    @Test
    @DisplayName("rls · LIMITE · con dos turnos, lo que se muestra es del que esta en proceso, no el pago del otro")
    void dosTurnos() {
        var c = ordenada();
        dslFixtura.execute("UPDATE entregas.entrega_fondo SET estado = 'ENTREGADA' WHERE id = ?", entregaDe(c));
        assertThat(mirar(c, c.e().participanteId()).entrega()).isPresent();
        var turno = UUID.randomUUID();
        var periodo = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO entregas.turno_del_grupo (turno_id, grupo_id, periodo_id, cupo_id, titular_participante_id)
                VALUES (?, ?, ?, ?, ?)""",
                turno,
                c.e().grupoId(),
                periodo,
                c.e().cupoId(),
                c.e().participanteId());
        dslFixtura.execute("DELETE FROM entregas.estado_saga");
        dslFixtura.execute(
                """
                INSERT INTO entregas.estado_saga (tipo_saga, clave_negocio, paso, estado, datos)
                VALUES ('entrega-automatica', ?, 0, 'INICIADA', jsonb_build_object('grupoId', ?::text))""",
                periodo.toString(),
                c.e().grupoId().toString());

        var visto = mirar(c, c.e().participanteId());

        assertThat(visto.turnoEnProceso()).contains(turno);
        assertThat(visto.entrega()).as("el pago anterior no es de este turno").isEmpty();
    }

    private Caso ordenada() {
        var c = conTurno();
        cuentaDelBeneficiario(c, true);
        aportesConfirma(c, "6000.00");
        automatica.recibir(aviso(c, "COMPLETO"));
        assertThat(ordenes(c)).isEqualTo(1);
        return c;
    }

    private void seProgramoAyer(Caso c) {
        dslFixtura.execute(
                "UPDATE entregas.entrega_fondo SET fecha_programada = CAST(? AS date) - 1 WHERE id = ?",
                Reloj.delSistema().hoy(),
                entregaDe(c));
    }

    private void saga(Caso c, String estado, String espera) {
        dslFixtura.execute("DELETE FROM entregas.estado_saga");
        dslFixtura.execute(
                """
                INSERT INTO entregas.estado_saga (tipo_saga, clave_negocio, paso, estado, datos)
                VALUES ('entrega-automatica', ?, 0, ?,
                        jsonb_strip_nulls(jsonb_build_object('grupoId', ?::text, 'espera', ?::text)))""",
                c.e().periodoId().toString(),
                estado,
                c.e().grupoId().toString(),
                espera);
    }

    private Optional<UUID> enProceso(Caso c) {
        return leer(c, c.e().participanteId());
    }

    private Optional<UUID> leer(Caso c, UUID participanteId) {
        return mirar(c, participanteId).turnoEnProceso();
    }

    private ConsultarMiCobro.MiCobro mirar(Caso c, UUID participanteId) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return lectura.leer(c.e().grupoId(), participanteId, "127.0.0.1", c.ctx());
        });
    }
}
