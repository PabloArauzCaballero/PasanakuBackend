package bo.aportaya.grupos;

import bo.aportaya.grupos.infraestructura.SorteoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El armado comun de las pruebas del inicio (CU-69/CU-137), con las piezas construidas a mano. Nacio para CU-60; desde
 * EJEC11 H9 (2026-12-02) {@code CU60Sortear} ya no existe y quedan la fixtura y el repositorio del sorteo de desempate
 * (P-19).
 */
abstract class BaseDeCU60 {

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static TransactionTemplate transaccionDelDueno;
    protected static FixturaDeGrupos fixtura;
    protected static SorteoRepositorio sorteos;
    protected static Consumidos consumidos;
    protected static UUID organizador;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_grupos");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        // La fixtura escribe por SU PROPIA conexion, fuera de la transaccion que se
        // esta probando: sembrada dentro, una prueba que revierte se lleva puesta la
        // fila que las siguientes daban por hecha.
        DataSource dueno = ComoElServicio.dueno();
        dslFixtura = DSL.using(new TransactionAwareDataSourceProxy(dueno), SQLDialect.POSTGRES);
        transaccionDelDueno = new TransactionTemplate(new DataSourceTransactionManager(dueno));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        sorteos = new SorteoRepositorio();
        fixtura = new FixturaDeGrupos(dslFixtura);
        consumidos = new Consumidos("grupos");
        // Fuera de toda transaccion: creado dentro de una que despues revierte, la
        // clave foranea de `ejecutado_por` apunta a un usuario que ya no existe y
        // fallan las pruebas siguientes, no la que reviritio.
        organizador = fixtura.usuario();
    }

    protected ContextoSesion contexto() {
        return ContextoSesion.de(
                organizador, "ORGANIZADOR", new Traza(UUID.randomUUID().toString()));
    }

    protected int turnosDe(UUID grupoId) {
        return dslFixtura.fetchCount(
                DSL.table("grupos.turno"), DSL.field("grupo_id").eq(grupoId));
    }

    protected String estadoDelSorteo(UUID sorteoId) {
        return String.valueOf(dslFixtura
                .fetchOne("SELECT estado FROM grupos.sorteo_turnos WHERE id = ?", sorteoId)
                .get(0));
    }

    protected void dejarUnaFilaEnLaBitacora() {
        transaccionDelDueno.execute(estado -> {
            dslFixtura.execute(
                    """
                    INSERT INTO comun.bitacora_evento
                        (id, secuencia, entidad, entidad_id, accion, origen, correlation_id,
                         hash_registro, hash_anterior, fecha_hora)
                    VALUES (gen_random_uuid(),
                            nextval(pg_get_serial_sequence('comun.bitacora_evento','secuencia')),
                            'prueba_sorteo', gen_random_uuid(), 'CREACION', 'TAREA_PROGRAMADA',
                            gen_random_uuid(), repeat('a', 64), repeat('0', 64), now())
                    """);
            return null;
        });
    }

    /** Un repositorio suelto con el contexto de sistema: sin sesion la politica de fila no deja ver nada. */
    protected static <T> T comoSistema(java.util.function.Function<DSLContext, T> consulta) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> new Datos(dsl).conContexto(sistema, consulta));
    }

    protected String rechazaLaBase(String sql, Object... parametros) {
        try {
            transaccionDelDueno.execute(estado -> {
                dslFixtura.execute(sql, parametros);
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
