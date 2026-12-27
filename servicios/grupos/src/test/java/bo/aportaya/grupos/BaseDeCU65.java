package bo.aportaya.grupos;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;

import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU65Retirarse.EntradaRetiro;
import bo.aportaya.grupos.aplicacion.CU65Retirarse.SalidaRetiro;
import bo.aportaya.grupos.infraestructura.RetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** El armado de CU-65, con las piezas construidas a mano. */
abstract class BaseDeCU65 {

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static TransactionTemplate transaccionDelDueno;
    protected static CU65Retirarse retirarse;
    protected static FixturaDeGrupos fixtura;
    protected static Consumidos consumidos;
    protected static UUID actor;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_grupos");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        DataSource dueno = ComoElServicio.dueno();
        dslFixtura = DSL.using(new TransactionAwareDataSourceProxy(dueno), SQLDialect.POSTGRES);
        transaccionDelDueno = new TransactionTemplate(new DataSourceTransactionManager(dueno));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        retirarse =
                new CU65Retirarse(new Datos(dsl), new RetiroRepositorio(), new Outbox("grupos"), Reloj.delSistema());
        fixtura = new FixturaDeGrupos(dslFixtura);
        consumidos = new Consumidos("grupos");
        actor = fixtura.usuario();
    }

    /** El retiro lo pide su titular, con su propia sesion (el controlador resuelve el participante desde ella). */
    protected ContextoSesion sesionDe(UUID participante) {
        UUID titular = dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE id = ?", participante)
                .get(0, UUID.class);
        return ContextoSesion.de(
                titular, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** Un participante activo con su cupo, en un grupo con el estado que se pida. */
    protected UUID participanteActivo(String estadoDelGrupo) {
        // Tres como minimo: ck_grupo_num_periodos exige >= 3, y tiene razon — un
        // pasanaku de dos personas es un prestamo con otro nombre.
        UUID grupo = fixtura.grupoConformado(3);
        dslFixtura.execute("UPDATE grupos.grupo SET estado = ? WHERE id = ?", estadoDelGrupo, grupo);
        List<UUID> participantes = fixtura.participantesConCupo(grupo, 3);
        return participantes.get(0);
    }

    protected SalidaRetiro solicitar(
            UUID participante, boolean yaCobro, String aportado, String deuda, String restantes) {
        if (yaCobro) {
            cobroSuTurno(participante);
        }
        return transaccion.execute(e -> retirarse.solicitar(
                new EntradaRetiro(
                        participante,
                        "me mudo de ciudad",
                        OffsetDateTime.now(),
                        Dinero.de(aportado, BOB),
                        Dinero.de(deuda, BOB),
                        Dinero.de(deuda, BOB),
                        Dinero.de(restantes, BOB),
                        false,
                        java.util.Optional.empty()),
                sesionDe(participante)));
    }

    /** Su turno COBRADO en un periodo LIQUIDADO: el retiro lo lee de la base, no se lo cree a quien llama. */
    private void cobroSuTurno(UUID participante) {
        UUID periodo = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.periodo (id, grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia,
                   fecha_entrega_prevista, estado, monto_objetivo, cupos_morosos)
                SELECT ?, grupo_id, 1, CURRENT_DATE - 20, CURRENT_DATE - 15, CURRENT_DATE - 12, CURRENT_DATE - 10,
                       'LIQUIDADO', 1500.00, 0
                  FROM grupos.participante WHERE id = ?
                """,
                periodo,
                participante);
        dslFixtura.execute(
                """
                INSERT INTO grupos.turno (grupo_id, periodo_id, cupo_id, orden_asignado, estado, criterio_asignacion,
                                          monto_estimado_cobro)
                SELECT c.grupo_id, ?, c.id, 1, 'COBRADO', 'REPUTACION', 1500.00
                  FROM grupos.cupo c WHERE c.participante_id = ?
                """,
                periodo,
                participante);
    }

    protected int liquidarAlCierre() {
        return transaccion.execute(e -> retirarse.liquidarAlCierre(
                100, ContextoSesion.deSistema(actor, new Traza(UUID.randomUUID().toString()))));
    }

    protected int solicitudesDe(UUID participante) {
        return dslFixtura
                .fetchOne("SELECT count(*) FROM grupos.solicitud_retiro WHERE participante_id = ?", participante)
                .get(0, Integer.class);
    }

    /** El ciclo cierra cuando todos los periodos del grupo estan liquidados (o el grupo termino). */
    protected void cerrarElCicloDelGrupoDe(UUID participante) {
        dslFixtura.execute(
                "UPDATE grupos.grupo SET estado = 'FINALIZADO' WHERE id = (SELECT grupo_id FROM grupos.participante WHERE id = ?)",
                participante);
    }

    protected String estadoDeLaSolicitud(UUID solicitud) {
        return String.valueOf(dslFixtura
                .fetchOne("SELECT estado FROM grupos.solicitud_retiro WHERE id = ?", solicitud)
                .get(0));
    }

    protected int eventosDeLiquidacion(UUID solicitud) {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*) FROM grupos.evento_dominio WHERE tipo = 'grupos.retiro_liquidado' AND agregado_id = ?",
                        solicitud)
                .get(0, Integer.class);
    }

    protected String estadoDelParticipante(UUID participante) {
        return String.valueOf(dslFixtura
                .fetchOne("SELECT estado FROM grupos.participante WHERE id = ?", participante)
                .get(0));
    }

    protected String motivoDeSalida(UUID participante) {
        return String.valueOf(dslFixtura
                .fetchOne("SELECT motivo_salida FROM grupos.participante WHERE id = ?", participante)
                .get(0));
    }

    protected String estadoDelCupoDe(UUID participante) {
        // La consulta entera en un bloque de texto: partirla con `+` la vuelve
        // indistinguible de un SQL concatenado, y esa es justo la prohibicion 2.
        Object estado = dslFixtura
                .fetchOne(
                        """
                        SELECT estado FROM grupos.cupo
                         WHERE liberado_en IS NOT NULL
                           AND grupo_id = (SELECT grupo_id FROM grupos.participante WHERE id = ?)
                         LIMIT 1
                        """,
                        participante)
                .get(0);
        return String.valueOf(estado);
    }

    protected String rechazaLaBase(String sql) {
        try {
            transaccionDelDueno.execute(estado -> {
                dslFixtura.execute(sql);
                estado.setRollbackOnly();
                return null;
            });
            return "";
        } catch (RuntimeException e) {
            Throwable raiz = e;
            while (raiz.getCause() != null && raiz.getCause() != raiz) {
                raiz = raiz.getCause();
            }
            return String.valueOf(raiz.getMessage());
        }
    }
}
