package bo.aportaya.grupos;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU20CrearGrupo.EntradaCreacion;
import bo.aportaya.grupos.aplicacion.CU20CrearGrupo.SalidaCreacion;
import bo.aportaya.grupos.dominio.GrupoNuevo;
import bo.aportaya.grupos.infraestructura.CreacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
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

/** El armado de CU-20, con las piezas construidas a mano. */
abstract class BaseDeCU20 {

    /** D31: sin tope en las pruebas de CU-20; el tope se prueba en CU20LimiteDelPilotoTest con su propio armado. */
    protected static final int MAXIMO_DE_GRUPOS_DEL_PILOTO = Integer.MAX_VALUE;

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static TransactionTemplate transaccionDelDueno;
    protected static CU20CrearGrupo crearGrupo;
    protected static DoblesDeTarifasYNucleo dobles;
    protected static FixturaDeGrupos fixtura;
    protected static Consumidos consumidos;
    protected static UUID creador;
    protected static UUID organizador;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_grupos");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        DataSource dueno = ComoElServicio.dueno();
        dslFixtura = DSL.using(new TransactionAwareDataSourceProxy(dueno), SQLDialect.POSTGRES);
        transaccionDelDueno = new TransactionTemplate(new DataSourceTransactionManager(dueno));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        crearGrupo = new CU20CrearGrupo(
                new Datos(dsl),
                new CreacionRepositorio(),
                new Outbox("grupos"),
                Reloj.delSistema(),
                Ids.seguros(),
                new java.math.BigDecimal("0.600"),
                MAXIMO_DE_GRUPOS_DEL_PILOTO,
                new java.math.BigDecimal("100.00"));
        dobles = new DoblesDeTarifasYNucleo(dslFixtura);
        fixtura = new FixturaDeGrupos(dslFixtura);
        consumidos = new Consumidos("grupos");
        creador = fixtura.usuario();
        // D25: el creador es un participante cualquiera; NO hay fila en organizador.organizador a proposito.
    }

    /** CU-20 armado con otro tope del piloto, sobre la misma base. */
    protected static CU20CrearGrupo crearGrupoConTope(int tope) {
        return new CU20CrearGrupo(
                new Datos(dsl),
                new CreacionRepositorio(),
                new Outbox("grupos"),
                Reloj.delSistema(),
                Ids.seguros(),
                new java.math.BigDecimal("0.600"),
                tope,
                new java.math.BigDecimal("100.00"));
    }

    protected ContextoSesion contexto() {
        return ContextoSesion.de(
                creador, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    protected GrupoNuevo datos() {
        return new GrupoNuevo(
                "Pasanaku de la cuadra",
                Dinero.de("500.00", BOB),
                "MENSUAL",
                5,
                4,
                LocalDate.now().plusDays(7));
    }

    protected EntradaCreacion entrada(UUID tarifario, boolean conLicencia, boolean conTarifario) {
        return new EntradaCreacion(
                datos(),
                conTarifario ? Optional.of(tarifario) : Optional.empty(),
                conLicencia,
                UUID.randomUUID(),
                "Rosa Quispe");
    }

    protected SalidaCreacion crear(UUID tarifario) {
        dobles.publicarTarifario(tarifario);
        return transaccion.execute(e -> crearGrupo.ejecutar(entrada(tarifario, true, true), contexto()));
    }

    protected SalidaCreacion crearSinTarifario() {
        return transaccion.execute(e -> crearGrupo.ejecutar(entrada(UUID.randomUUID(), true, false), contexto()));
    }

    protected SalidaCreacion crearSinLicencia() {
        return transaccion.execute(e -> crearGrupo.ejecutar(entrada(UUID.randomUUID(), false, true), contexto()));
    }

    protected String eventoLleva(UUID grupoId, String clave) {
        return String.valueOf(dslFixtura
                .fetchOne(
                        "SELECT payload ->> ? FROM grupos.evento_dominio WHERE agregado_id = ? LIMIT 1", clave, grupoId)
                .get(0));
    }

    protected String hashDelSnapshot(UUID congeladaId) {
        return String.valueOf(dslFixtura
                .fetchOne("SELECT hash_snapshot FROM tarifas.tarifa_congelada_grupo WHERE id = ?", congeladaId)
                .get(0));
    }

    protected UUID tarifarioDe(UUID congeladaId) {
        return (UUID) dslFixtura
                .fetchOne("SELECT tarifario_id FROM tarifas.tarifa_congelada_grupo WHERE id = ?", congeladaId)
                .get(0);
    }

    protected UUID grupoDeLaCuenta(UUID cuentaId) {
        return (UUID) dslFixtura
                .fetchOne("SELECT grupo_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuentaId)
                .get(0);
    }

    protected UUID usuarioDeLaCuenta(UUID cuentaId) {
        return (UUID) dslFixtura
                .fetchOne("SELECT usuario_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuentaId)
                .get(0);
    }

    protected String estadoDelGrupo(UUID grupoId) {
        return String.valueOf(dslFixtura
                .fetchOne("SELECT estado FROM grupos.grupo WHERE id = ?", grupoId)
                .get(0));
    }

    protected String codigoDe(UUID grupoId) {
        return String.valueOf(dslFixtura
                .fetchOne("SELECT codigo_publico FROM grupos.grupo WHERE id = ?", grupoId)
                .get(0));
    }

    protected int cuposLibres(UUID grupoId) {
        return dslFixtura.fetchCount(
                DSL.table("grupos.cupo"),
                DSL.field("grupo_id").eq(grupoId).and(DSL.field("estado").eq("LIBRE")));
    }

    protected long gruposTotales() {
        return dslFixtura.fetchCount(DSL.table("grupos.grupo"));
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
