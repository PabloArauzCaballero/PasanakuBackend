package bo.aportaya.grupos;

import bo.aportaya.grupos.aplicacion.CU69Enlace;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CU69Invitar.EntradaInvitacion;
import bo.aportaya.grupos.aplicacion.CU69Invitar.Resultado;
import bo.aportaya.grupos.infraestructura.InvitacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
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

/** El armado de CU-69, con las piezas construidas a mano. */
abstract class BaseDeCU69 {

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static TransactionTemplate transaccionDelDueno;
    protected static CU69Invitar invitar;
    protected static CU69Enlace enlace;
    protected static FixturaDeGrupos fixtura;
    protected static Consumidos consumidos;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_grupos");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        DataSource dueno = ComoElServicio.dueno();
        dslFixtura = DSL.using(new TransactionAwareDataSourceProxy(dueno), SQLDialect.POSTGRES);
        transaccionDelDueno = new TransactionTemplate(new DataSourceTransactionManager(dueno));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        invitar = new CU69Invitar(
                new Datos(dsl), new InvitacionRepositorio(), new Outbox("grupos"), Reloj.delSistema(), Ids.seguros());
        enlace = new CU69Enlace(new Datos(dsl), new Outbox("grupos"));
        fixtura = new FixturaDeGrupos(dslFixtura);
        consumidos = new Consumidos("grupos");
    }

    protected ContextoSesion contexto(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /**
     * Un grupo con tres cupos, uno de ellos libre, que todavia recibe integrantes. Desde el 2026-10-30 un grupo
     * CONFORMADO (iniciado) no recibe a nadie por ningun camino: eso lo prueba {@code CU69IngresoCerradoTest}.
     */
    protected UUID grupoConCupoLibre() {
        UUID grupo = fixtura.grupoAbierto(3);
        fixtura.participantesConCupo(grupo, 3);
        dslFixtura.execute(
                """
                UPDATE grupos.participante SET estado = 'RETIRADO', fecha_salida = now()
                 WHERE id = (SELECT participante_id FROM grupos.cupo
                              WHERE grupo_id = ? ORDER BY numero DESC LIMIT 1)
                """,
                grupo);
        dslFixtura.execute(
                """
                UPDATE grupos.cupo SET estado = 'LIBRE', participante_id = NULL
                 WHERE id = (SELECT id FROM grupos.cupo WHERE grupo_id = ? ORDER BY numero DESC LIMIT 1)
                """,
                grupo);
        dslFixtura.execute("UPDATE grupos.grupo SET cupos_ocupados = cupos_ocupados - 1 WHERE id = ?", grupo);
        dslFixtura.execute(
                """
                UPDATE grupos.participante SET es_organizador = true
                 WHERE id = (SELECT id FROM grupos.participante WHERE grupo_id = ? AND estado = 'ACTIVO'
                              ORDER BY id LIMIT 1)
                """,
                grupo);
        UUID redactor = participanteActivo(grupo);
        dslFixtura.execute(
                """
                INSERT INTO grupos.reglamento_grupo
                  (grupo_id, version, contenido, hash_contenido, clausulas_mora,
                   clausulas_abandono, vigente_desde, redactado_por)
                VALUES (?, 1, 'Reglamento de prueba',
                  encode(digest('Reglamento de prueba', 'sha256'), 'hex'),
                  'Mora', 'Abandono', now(), ?)
                """,
                grupo,
                redactor);
        return grupo;
    }

    protected UUID tokenDe(UUID invitacionId) {
        return dslFixtura
                .fetchOne("SELECT token_id FROM grupos.invitacion WHERE id = ?", invitacionId)
                .get("token_id", UUID.class);
    }

    /** Quien administra el grupo (o, si nadie lo administra, un participante activo): quien puede invitar. */
    protected UUID participanteActivo(UUID grupo) {
        return (UUID) dslFixtura
                .fetchOne(
                        "SELECT usuario_id FROM grupos.participante WHERE grupo_id = ? AND estado = 'ACTIVO' ORDER BY es_organizador DESC, id LIMIT 1",
                        grupo)
                .get(0);
    }

    protected Resultado invitar(UUID grupo, UUID emisor, String telefono, boolean suprimido, boolean yaEsParticipante) {
        return transaccion.execute(e -> invitar.invitar(
                new EntradaInvitacion(
                        grupo,
                        telefono,
                        "Contacto",
                        "ENLACE",
                        suprimido,
                        yaEsParticipante,
                        3,
                        fixtura.tokenDeInvitacion(),
                        java.time.OffsetDateTime.now().plusDays(7)),
                contexto(emisor)));
    }

    protected bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios.ConsumoInvitacion recibo(
            UUID invitacion, UUID usuario) {
        var fila = dslFixtura.fetchOne("SELECT token_id,grupo_id FROM grupos.invitacion WHERE id=?", invitacion);
        return new bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios.ConsumoInvitacion(
                fila.get("token_id", UUID.class),
                fila.get("grupo_id", UUID.class),
                usuario,
                UUID.randomUUID(),
                Reloj.delSistema().ahora().atOffset(java.time.ZoneOffset.UTC));
    }

    protected String estadoDe(UUID invitacionId) {
        return String.valueOf(dslFixtura
                .fetchOne("SELECT estado FROM grupos.invitacion WHERE id = ?", invitacionId)
                .get(0));
    }

    protected int invitacionesDe(UUID grupo) {
        return dslFixtura.fetchCount(
                DSL.table("grupos.invitacion"), DSL.field("grupo_id").eq(grupo));
    }

    protected int cuposLibresDe(UUID grupo) {
        return dslFixtura.fetchCount(
                DSL.table("grupos.cupo"),
                DSL.field("grupo_id").eq(grupo).and(DSL.field("estado").eq("LIBRE")));
    }

    protected int contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).intValue();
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
