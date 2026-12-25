package bo.aportaya.grupos;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU65Retirarse.EntradaRetiro;
import bo.aportaya.grupos.aplicacion.CU65Retirarse.SalidaRetiro;
import bo.aportaya.grupos.aplicacion.CierreDelCicloDelGrupo;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.Resultado;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.TurnoEntregado;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse.Momento;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.grupos.infraestructura.RetiroRepositorio;
import bo.aportaya.grupos.infraestructura.TurnoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Un grupo de tres desde el inicio real (CU-69) hasta que termina, sobre PostgreSQL y con el rol {@code svc_grupos}. */
class CU65CicloCompletoTest extends BaseDeInicio {

    private record Turno(UUID id, UUID periodoId, UUID participanteId) {}

    private MarcarTurnoCobrado marcar;
    private CierreDelCicloDelGrupo cierre;
    private CU65Retirarse retirarse;

    @BeforeEach
    void preparar() {
        var datos = new Datos(dsl);
        marcar = new MarcarTurnoCobrado(datos, new TurnoRepositorio());
        cierre = new CierreDelCicloDelGrupo(
                datos,
                new CalendarioDelGrupoRepositorio(),
                new TurnoRepositorio(),
                Reloj.delSistema(),
                new Outbox("grupos"));
        retirarse = new CU65Retirarse(datos, new RetiroRepositorio(), new Outbox("grupos"), Reloj.delSistema());
    }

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
        assertThat(yaCobro(primero)).isTrue();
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

    // --- armado -------------------------------------------------------------------------------------------------

    private UUID iniciado() {
        UUID grupo = grupoAbierto(4, Set.of(1, 2, 3), Set.of());
        dslFixtura.execute(
                "UPDATE grupos.grupo SET fecha_inicio = ? WHERE id = ?",
                LocalDate.now().plusDays(7),
                grupo);
        // El alta que deja CU-20: el historial del cierre se atribuye a quien creo el grupo.
        dslFixtura.execute(
                """
                INSERT INTO grupos.alta_grupo (grupo_id, creador_id, clave_idempotencia, huella_solicitud, fondo_por_periodo)
                VALUES (?, ?, gen_random_uuid(), repeat('a', 64), '0.00')
                """,
                grupo,
                organizador);
        comoServicio(() -> inicio.iniciar(grupo, UUID.randomUUID(), de(organizador)));
        return grupo;
    }

    private List<Turno> turnos(UUID grupo) {
        return dslFixtura
                .fetch(
                        """
                        SELECT t.id, t.periodo_id, c.participante_id FROM grupos.turno t JOIN grupos.cupo c ON c.id = t.cupo_id
                         WHERE t.grupo_id = ? ORDER BY t.orden_asignado
                        """,
                        grupo)
                .map(f -> new Turno(f.get(0, UUID.class), f.get(1, UUID.class), f.get(2, UUID.class)));
    }

    private void abrir(Turno t) {
        dslFixtura.execute("UPDATE grupos.periodo SET estado = 'ABIERTO' WHERE id = ?", t.periodoId());
    }

    private Resultado entregar(UUID grupo, Turno t, UUID evento) {
        return comoServicio(
                () -> marcar.procesar(new TurnoEntregado(evento, UUID.randomUUID(), grupo, t.periodoId(), t.id())));
    }

    private List<UUID> cerrar() {
        return comoServicio(
                () -> cierre.cerrarLosTerminados(new Traza(UUID.randomUUID().toString())));
    }

    private boolean yaCobro(Turno t) {
        return new ConsultasRepositorio().yaCobroSuTurno(dslFixtura, t.participanteId());
    }

    private SalidaRetiro pedirRetiro(Turno t, String aportado) {
        UUID titular = (UUID)
                dslFixtura.fetchValue("SELECT usuario_id FROM grupos.participante WHERE id = ?", t.participanteId());
        return comoServicio(() -> retirarse.solicitar(
                new EntradaRetiro(
                        t.participanteId(),
                        "me mudo de ciudad",
                        yaCobro(t),
                        Dinero.de(aportado, BOB),
                        Dinero.cero(BOB),
                        Dinero.cero(BOB)),
                ContextoSesion.de(
                        titular, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()))));
    }

    private int liquidados(SalidaRetiro s) {
        return contar(
                "SELECT count(*)::int FROM grupos.evento_dominio WHERE tipo = 'grupos.retiro_liquidado' AND agregado_id = ?",
                s.solicitudId());
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private static String uno(String consulta, UUID id) {
        return String.valueOf(dslFixtura.fetchValue(consulta, id));
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return acto.get();
        });
    }
}
