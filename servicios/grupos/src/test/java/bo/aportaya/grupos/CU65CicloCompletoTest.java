package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU65Retirarse.SalidaRetiro;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.Resultado;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse.Momento;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Un grupo de tres desde el inicio real (CU-69) hasta que termina, sobre PostgreSQL y con el rol {@code svc_grupos}. */
class CU65CicloCompletoTest extends BaseDeCicloCompleto {

    @Test
    @DisplayName(
            "Dado un grupo de tres con sus tres entregas confirmadas · Cuando corre el cierre · Entonces los turnos quedan COBRADO, los períodos LIQUIDADO y el grupo termina una sola vez")
    void elCicloTermina() {
        UUID grupo = iniciado();
        assertThat(uno("SELECT estado FROM grupos.grupo WHERE id = ?", grupo)).isEqualTo("CONFORMADO");

        for (Turno t : turnos(grupo)) {
            assertThat(cerrar()).doesNotContain(grupo);
            abrir(t);
            assertThat(entregar(grupo, t, UUID.randomUUID())).isEqualTo(Resultado.APLICADO);
        }

        assertThat(cerrar()).contains(grupo);
        assertThat(cerrar()).doesNotContain(grupo);
        assertThat(uno("SELECT estado FROM grupos.grupo WHERE id = ?", grupo)).isEqualTo("FINALIZADO");
        assertThat(uno("SELECT string_agg(DISTINCT estado, ',') FROM grupos.turno WHERE grupo_id = ?", grupo))
                .isEqualTo("COBRADO");
        assertThat(uno("SELECT string_agg(DISTINCT estado, ',') FROM grupos.periodo WHERE grupo_id = ?", grupo))
                .isEqualTo("LIQUIDADO");
        assertThat(uno(
                        "SELECT estado_anterior FROM grupos.historial_estado_grupo WHERE grupo_id = ? AND estado_nuevo = 'FINALIZADO'",
                        grupo))
                .isEqualTo("CONFORMADO");
    }

    @Test
    @DisplayName(
            "reintento: el mismo aviso, u otro del mismo turno, no cambia nada; uno que no es de ese grupo o de un período sin abrir se rechaza sin marcarse")
    void avisosRepetidosYAjenos() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno primero = turnos.get(0);
        UUID evento = UUID.randomUUID();

        assertThat(entregar(grupo, primero, evento)).isEqualTo(Resultado.APLICADO);
        assertThat(entregar(grupo, primero, evento)).isEqualTo(Resultado.DUPLICADO);
        assertThat(entregar(grupo, primero, UUID.randomUUID())).isEqualTo(Resultado.YA_COBRADO);

        UUID ajeno = UUID.randomUUID();
        assertThatThrownBy(() -> entregar(iniciado(), turnos.get(1), ajeno)).isInstanceOf(IllegalStateException.class);
        UUID sinAbrir = UUID.randomUUID();
        assertThatThrownBy(() -> entregar(grupo, turnos.get(1), sinAbrir)).isInstanceOf(IllegalStateException.class);
        assertThat(uno(
                        "SELECT estado FROM grupos.turno WHERE id = ?",
                        turnos.get(1).id()))
                .isEqualTo("PROGRAMADO");
        // Sin marcar: cuando el periodo abre, el MISMO aviso se aplica.
        abrir(turnos.get(1));
        assertThat(entregar(grupo, turnos.get(1), sinAbrir)).isEqualTo(Resultado.APLICADO);
    }

    @Test
    @DisplayName(
            "Dado quien ya cobró en un grupo a mitad de ciclo · Cuando pide su retiro · Entonces se rechaza con lo que le falta aportar, contando los períodos que todavía no abrieron")
    void quienYaCobroNoSeVaDebiendo() {
        UUID grupo = iniciado();
        Turno primero = turnos(grupo).get(0);
        entregar(grupo, primero, UUID.randomUUID());
        var dosCuotas = (java.math.BigDecimal)
                dslFixtura.fetchValue("SELECT monto_aporte * 2 FROM grupos.grupo WHERE id = ?", grupo);

        // aportes dice que no le falta nada: solo conoce las cuotas de los periodos que ya abrieron.
        assertThatThrownBy(() -> pedirRetiro(primero, "100.00")).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
            assertThat(e.codigo().toString()).contains("CU65-02");
            assertThat(new java.math.BigDecimal(e.detalle().get("monto").toString()))
                    .isEqualByComparingTo(dosCuotas);
        });
        assertThat(uno("SELECT estado FROM grupos.participante WHERE id = ?", primero.participanteId()))
                .isEqualTo("ACTIVO");
    }

    @Test
    @DisplayName("rechaza el retiro mientras el turno de esa persona se está entregando, con AP-CU65-04")
    void conSuTurnoEnCurso() {
        Turno primero = turnos(iniciado()).get(0);

        assertThatThrownBy(() -> pedirRetiro(primero, "100.00"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).contains("CU65-04"));
    }

    @Test
    @DisplayName(
            "Dado quien se retira a mitad de ciclo sin haber cobrado · Cuando pasa la fecha de su turno · Entonces el período cierra sin entrega, el grupo termina y recién ahí se anuncia lo suyo")
    void elTurnoSinDueno() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);

        SalidaRetiro salida = pedirRetiro(ultimo, "100.00");
        assertThat(salida.posicion().momentoDeLiquidacion()).isEqualTo(Momento.AL_CIERRE_DEL_CICLO);
        entregar(grupo, turnos.get(0), UUID.randomUUID());
        abrir(turnos.get(1));
        entregar(grupo, turnos.get(1), UUID.randomUUID());
        abrir(ultimo);
        assertThat(cerrar()).as("la fecha de entrega no paso").doesNotContain(grupo);
        assertThat(liquidados(salida)).isZero();

        dslFixtura.execute(
                """
                UPDATE grupos.periodo SET fecha_inicio = ?, fecha_limite_pago = ?, fecha_fin_gracia = ?, fecha_entrega_prevista = ?
                 WHERE id = ?
                """,
                LocalDate.now().minusDays(9),
                LocalDate.now().minusDays(7),
                LocalDate.now().minusDays(5),
                LocalDate.now().minusDays(3),
                ultimo.periodoId());

        assertThat(cerrar()).contains(grupo);
        assertThat(uno("SELECT estado FROM grupos.periodo WHERE id = ?", ultimo.periodoId()))
                .isEqualTo("CERRADO");
        assertThat(uno("SELECT estado FROM grupos.turno WHERE id = ?", ultimo.id()))
                .isEqualTo("ANULADO");
        comoServicio(() -> retirarse.liquidarAlCierre(100, sistema()));
        assertThat(liquidados(salida)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un período ya entregado al que le falta una cuota atrasada · Cuando se pregunta si admite el pago · Entonces lo admite, y uno cancelado no")
    void laCuotaAtrasadaSePuedePagar() {
        UUID grupo = iniciado();
        Turno primero = turnos(grupo).get(0);
        entregar(grupo, primero, UUID.randomUUID());
        var consultas = new ConsultasRepositorio();

        assertThat(consultas.periodoAdmitePago(dslFixtura, primero.periodoId())).isTrue();
        dslFixtura.execute("UPDATE grupos.periodo SET estado = 'CANCELADO' WHERE id = ?", primero.periodoId());
        assertThat(consultas.periodoAdmitePago(dslFixtura, primero.periodoId())).isFalse();
    }
}
