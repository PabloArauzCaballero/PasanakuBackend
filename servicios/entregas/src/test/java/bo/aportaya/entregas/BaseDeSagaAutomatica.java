package bo.aportaya.entregas;

import bo.aportaya.entregas.aplicacion.AplicarTurnosAsignados;
import bo.aportaya.entregas.aplicacion.AplicarTurnosAsignados.TurnosAsignados;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica.PeriodoRecaudado;
import bo.aportaya.entregas.aplicacion.PasosDeEntregaAutomatica;
import bo.aportaya.entregas.infraestructura.SagaDeEntregaAutomaticaRepositorio;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio.Turno;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/**
 * Lo comun de las pruebas de la saga de entrega automatica (F3.L2.M01, H3.S2.M1): la saga armada sobre el doble de aportes
 * ({@link BaseDeEntregas}, regla 65), los turnos, el aviso de recaudo y la lectura del estado de la saga.
 */
abstract class BaseDeSagaAutomatica extends BaseDePozoCompleto {
    protected AplicarTurnosAsignados turnosCU;
    protected EntregaAutomatica automatica;
    protected PasosDeEntregaAutomatica pasosDeLaSaga;

    @BeforeEach
    void armarLaSaga() {
        Datos datos = new Datos(dsl);
        // Spring abre la transaccion en @Transactional; aca se abre a mano alrededor de cada paso LOCAL.
        var pasos =
                new PasosDeEntregaAutomatica(
                        datos, new SagaDeEntregaAutomaticaRepositorio(), new TurnoDelGrupoRepositorio()) {
                    @Override
                    public boolean avisar(UUID evento, UUID correlacion, UUID periodo, UUID grupo, String motivo) {
                        return transaccion.execute(t -> super.avisar(evento, correlacion, periodo, grupo, motivo));
                    }

                    @Override
                    public Optional<Pendiente> pendiente(UUID periodo) {
                        return transaccion.execute(t -> super.pendiente(periodo));
                    }

                    @Override
                    public boolean cerrar(UUID periodo, String estado, int paso, String correlacion) {
                        return transaccion.execute(t -> super.cerrar(periodo, estado, paso, correlacion));
                    }

                    @Override
                    public void postergar(UUID periodo, String correlacion) {
                        transaccion.executeWithoutResult(t -> super.postergar(periodo, correlacion));
                    }

                    @Override
                    public List<UUID> iniciadas(OffsetDateTime antesDe, int limite) {
                        return transaccion.execute(t -> super.iniciadas(antesDe, limite));
                    }
                };
        turnosCU = new AplicarTurnosAsignados(datos, new TurnoDelGrupoRepositorio(), Reloj.delSistema()) {
            @Override
            public Salida procesar(TurnosAsignados evento) {
                return transaccion.execute(t -> super.procesar(evento));
            }
        };
        pasosDeLaSaga = pasos;
        // DOBLE del metodo de desembolso (DECISION_REQUIRED): la propuesta, con una cuenta verificada de billetera.
        automatica = new EntregaAutomatica(
                pasos, pozoCU, Reloj.delSistema(), participante -> Optional.of("BILLETERA_MOVIL"));
    }

    /** Aca la replica la escribe el EVENTO (es lo que se prueba): el caso arranca sin ella. */
    protected Caso casoSinReplica() {
        var c = caso();
        fixtura.sinReplica(c.e().turnoId());
        return c;
    }

    protected TurnosAsignados turnos(Caso c, int version) {
        return new TurnosAsignados(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.e().grupoId(),
                List.of(new Turno(
                        c.e().turnoId(),
                        c.e().grupoId(),
                        c.e().periodoId(),
                        c.e().cupoId(),
                        c.e().participanteId(),
                        version,
                        c.usuario())));
    }

    protected static PeriodoRecaudado aviso(Caso c, String motivo) {
        return new PeriodoRecaudado(UUID.randomUUID(), UUID.randomUUID(), c.e().periodoId(), c.e().grupoId(), motivo);
    }

    protected String estadoDeLaSaga(Caso c) {
        return dsl.fetchValue(
                        "SELECT estado FROM entregas.estado_saga WHERE tipo_saga = 'entrega-automatica' AND clave_negocio = ?",
                        c.e().periodoId().toString())
                .toString();
    }
}
