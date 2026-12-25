package bo.aportaya.grupos;

import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo.EntradaPlazo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo.SalidaPlazo;
import bo.aportaya.grupos.infraestructura.CalendarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** El armado de CU-59, con las piezas construidas a mano. */
abstract class BaseDeCU59 {

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static TransactionTemplate transaccionDelDueno;
    protected static CU59CalcularPlazo calcularPlazo;
    protected static Consumidos consumidos;
    protected static FixturaDeGrupos fixtura;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_grupos");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        DataSource dueno = ComoElServicio.dueno();
        dslFixtura = DSL.using(new TransactionAwareDataSourceProxy(dueno), SQLDialect.POSTGRES);
        transaccionDelDueno = new TransactionTemplate(new DataSourceTransactionManager(dueno));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        calcularPlazo = new CU59CalcularPlazo(new Datos(dsl), new CalendarioRepositorio());
        consumidos = new Consumidos("grupos");
        // Por su propia conexion, fuera de la transaccion que se prueba (igual que BaseDeCU60).
        fixtura = new FixturaDeGrupos(dslFixtura);
    }

    protected ContextoSesion contexto() {
        return ContextoSesion.de(
                UUID.randomUUID(), "OPERACIONES", new Traza(UUID.randomUUID().toString()));
    }

    protected SalidaPlazo calcular(LocalDate desde, int dias) {
        return transaccion.execute(
                e -> calcularPlazo.ejecutar(new EntradaPlazo(desde, dias, "NACIONAL", Optional.empty()), contexto()));
    }

    /** Un dia no habil sembrado, con su descripcion — que es donde va la fuente. */
    protected void feriado(LocalDate fecha, String alcance, String descripcion) {
        transaccionDelDueno.execute(estado -> {
            dslFixtura.execute(
                    """
                    INSERT INTO catalogo.dia_no_habil (id, fecha, descripcion, alcance)
                    VALUES (gen_random_uuid(), ?, ?, ?)
                    ON CONFLICT DO NOTHING
                    """,
                    fecha,
                    descripcion,
                    alcance);
            return null;
        });
    }

    /** Un dia no habil que vale SOLO para ese grupo (alcance GRUPO). */
    protected void feriadoDeGrupo(UUID grupoId, LocalDate fecha, String descripcion) {
        transaccionDelDueno.execute(estado -> {
            dslFixtura.execute(
                    """
                    INSERT INTO catalogo.dia_no_habil (id, fecha, descripcion, alcance, grupo_id)
                    VALUES (gen_random_uuid(), ?, ?, 'GRUPO', ?)
                    ON CONFLICT DO NOTHING
                    """,
                    fecha,
                    descripcion,
                    grupoId);
            return null;
        });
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
                            'prueba_calendario', gen_random_uuid(), 'CREACION', 'TAREA_PROGRAMADA',
                            gen_random_uuid(), repeat('a', 64), repeat('0', 64), now())
                    """);
            return null;
        });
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
