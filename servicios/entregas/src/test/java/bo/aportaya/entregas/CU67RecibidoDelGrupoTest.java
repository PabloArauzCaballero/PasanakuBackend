package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.ConsultarRecibidoDelGrupo;
import bo.aportaya.entregas.infraestructura.LecturaDeEntregasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-67 (dec8, decision de Pablo 2026-12-10, D23) · lo RECIBIDO por participante, contra PostgreSQL real y con la
 * identidad {@code SERVICIO_GARANTIA}. «Recibido» = la entrega NETA (sin deducciones) de las entregas ENTREGADAS o
 * CONFIRMADAS; nunca la bolsa bruta ni una entrega anulada, reversada o aun no entregada. Datos sinteticos. Correcto (suma
 * del neto por participante); limite (bruto no es neto, estados que no suman, grupo sin entregas, otro grupo); invalido
 * (otra identidad de servicio).
 */
class CU67RecibidoDelGrupoTest extends BaseDeEntregas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static ConsultarRecibidoDelGrupo consulta() {
        return new ConsultarRecibidoDelGrupo(new Datos(dsl), new LecturaDeEntregasRepositorio());
    }

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    /** Una entrega por turno (uq_entrega_turno): cada una nace con su propio turno del mismo cupo. */
    private void entrega(FixturaDeEntregas.Escenario e, String bruto, String deducciones, String neto, String estado) {
        UUID turno = UUID.randomUUID();
        UUID periodo = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.periodo
                    (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia,
                     fecha_entrega_prevista, estado, monto_objetivo, monto_recaudado, cupos_morosos)
                SELECT ?, grupo_id, (SELECT max(numero) + 1 FROM grupos.periodo WHERE grupo_id = ?),
                       fecha_inicio, fecha_limite_pago, fecha_fin_gracia, fecha_entrega_prevista, estado,
                       monto_objetivo, monto_recaudado, cupos_morosos
                  FROM grupos.periodo WHERE id = ?
                """,
                periodo,
                e.grupoId(),
                e.periodoId());
        dslFixtura.execute(
                """
                INSERT INTO grupos.turno
                    (id, grupo_id, periodo_id, cupo_id, orden_asignado, estado, criterio_asignacion,
                     monto_estimado_cobro)
                VALUES (?, ?, ?, ?, (SELECT max(orden_asignado) + 1 FROM grupos.turno WHERE grupo_id = ?),
                        'PROGRAMADO', 'SORTEO', 6000.00)
                """,
                turno,
                e.grupoId(),
                periodo,
                e.cupoId(),
                e.grupoId());
        dslFixtura.execute(
                """
                INSERT INTO entregas.entrega_fondo
                    (id, grupo_id, periodo_id, turno_id, cupo_id, beneficiario_participante_id,
                     monto_bolsa_bruto, total_deducciones, monto_neto_a_entregar, monto_efectivamente_entregado,
                     moneda, estado, metodo_desembolso, fecha_programada, version)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, ?, ?, ?, 0, 'BOB', ?, 'TRANSFERENCIA_BANCARIA',
                        current_date, 0)
                """,
                e.grupoId(),
                periodo,
                turno,
                e.cupoId(),
                e.participanteId(),
                new BigDecimal(bruto),
                new BigDecimal(deducciones),
                new BigDecimal(neto),
                estado);
    }

    private java.util.List<ConsultarRecibidoDelGrupo.EnUnaMoneda> recibido(UUID grupo) {
        return transaccion.execute(t -> consulta().de(grupo, como("SERVICIO_GARANTIA")));
    }

    @Test
    @DisplayName(
            "correcto: el recibido es la entrega NETA (6000 de bolsa menos 100 de deducciones = 5900), no la bruta")
    void esElNeto() {
        var e = fixtura.escenario(fixtura.usuario());
        entrega(e, "6000.00", "100.00", "5900.00", "ENTREGADA");

        var salida = recibido(e.grupoId());

        assertThat(salida).hasSize(1);
        assertThat(salida.get(0).moneda()).isEqualTo("BOB");
        assertThat(salida.get(0).total()).isEqualByComparingTo("5900.00");
        assertThat(salida.get(0).porParticipante()).hasSize(1);
        assertThat(salida.get(0).porParticipante().get(0).participanteId()).isEqualTo(e.participanteId());
        assertThat(salida.get(0).porParticipante().get(0).recibido()).isEqualByComparingTo("5900.00");
    }

    @Test
    @DisplayName("limite: ENTREGADA y CONFIRMADA suman; anulada, reversada, programada y bloqueada NO")
    void soloLoEntregado() {
        var e = fixtura.escenario(fixtura.usuario());
        entrega(e, "1000.00", "0.00", "1000.00", "ENTREGADA");
        entrega(e, "500.00", "0.00", "500.00", "CONFIRMADA");
        entrega(e, "9000.00", "0.00", "9000.00", "ANULADA");
        entrega(e, "9000.00", "0.00", "9000.00", "REVERSADA");
        entrega(e, "9000.00", "0.00", "9000.00", "PROGRAMADA");
        entrega(e, "9000.00", "0.00", "9000.00", "BLOQUEADA_POR_VALIDACION");
        entrega(e, "9000.00", "0.00", "9000.00", "RECHAZADA_POR_BENEFICIARIO");

        assertThat(recibido(e.grupoId()).get(0).total()).isEqualByComparingTo("1500.00");
    }

    @Test
    @DisplayName("limite: un grupo sin entregas es lista vacia (no error) y el de otro grupo no se mezcla")
    void vacioYOtroGrupo() {
        var propio = fixtura.escenario(fixtura.usuario());
        var ajeno = fixtura.escenario(fixtura.usuario());
        entrega(ajeno, "300.00", "0.00", "300.00", "ENTREGADA");

        assertThat(recibido(propio.grupoId())).isEmpty();
        assertThat(recibido(ajeno.grupoId()).get(0).total()).isEqualByComparingTo("300.00");
        assertThat(recibido(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("invalido: cualquier identidad que no sea SERVICIO_GARANTIA se rechaza sin leer")
    void otraIdentidad() {
        var e = fixtura.escenario(fixtura.usuario());
        for (String rol : new String[] {"SERVICIO_APORTES", "SERVICIO_TRANSPARENCIA", "PARTICIPANTE", "BACKOFFICE"}) {
            assertThatThrownBy(() -> transaccion.execute(t -> consulta().de(e.grupoId(), como(rol))))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("SERVICIO_GARANTIA");
        }
    }
}
