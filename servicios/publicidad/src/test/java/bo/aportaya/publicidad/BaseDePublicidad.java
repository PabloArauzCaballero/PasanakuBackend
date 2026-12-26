package bo.aportaya.publicidad;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.EleccionDeAnuncio;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
import bo.aportaya.publicidad.infraestructura.CampanaRepositorio;
import bo.aportaya.publicidad.infraestructura.CandidatosRepositorio;
import bo.aportaya.publicidad.infraestructura.CreativaRepositorio;
import bo.aportaya.publicidad.infraestructura.EntregaRepositorio;
import bo.aportaya.publicidad.infraestructura.FacturacionRepositorio;
import java.time.YearMonth;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** El armado del carril de publicidad, con las piezas construidas a mano. */
abstract class BaseDePublicidad {

    /** Se liquida un mes terminado, y la base lo comprueba con su propio reloj (R-PUB-50): se consume en un mes pasado. */
    static final YearMonth MES_TERMINADO = YearMonth.now(Reloj.ZONA).minusMonths(2);

    static DSLContext dsl;
    static DSLContext dslFixtura;
    static TransactionTemplate transaccion;
    static FixturaDePublicidad fixtura;
    protected static Consumidos consumidos;

    static CU110AltaDeAnunciante anuncianteCU;
    static CreadoresDeEnsayo creadores;
    static CU111CrearCampana campanaCU;
    static CU112ModerarPieza moderacionCU;
    static CU113EntregarAnuncio entregaCU;
    /** La entrega con el reloj en {@link #MES_TERMINADO}. */
    static CU113EntregarAnuncio entregaDelMesCU;

    static CU114LiquidarPublicidad liquidacionCU;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_publicidad");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        fixtura = new FixturaDePublicidad(dslFixtura);
        consumidos = new Consumidos("publicidad");

        Datos datos = new Datos(dsl);
        Outbox outbox = new Outbox("publicidad");
        var anunciantes = new AnuncianteRepositorio();
        var campanas = new CampanaRepositorio();
        var creativas = new CreativaRepositorio();
        var facturacion = new FacturacionRepositorio();

        // D25 (2026-12-10): publicidad ya no consulta a `organizador`; el duenio del anunciante es su `usuario_id`.
        // S2 (dec9 lote5): `identidad` (KYC) y `grupos` (creo un grupo) son DOBLES declarados (regla 65); por omision
        // todo usuario tiene KYC BASICO y creo un grupo. Los adaptadores reales los ejerce CreadoresDeGrupoPorHttpTest.
        creadores = new CreadoresDeEnsayo();
        anuncianteCU = new CU110AltaDeAnunciante(
                datos,
                anunciantes,
                outbox,
                Reloj.delSistema(),
                transaccion.getTransactionManager(),
                creadores,
                creadores);
        campanaCU = new CU111CrearCampana(datos, campanas, anunciantes, outbox, Reloj.delSistema());
        moderacionCU = new CU112ModerarPieza(
                datos, creativas, outbox, Reloj.delSistema(), transaccion.getTransactionManager());
        entregaCU = entregaCon(Reloj.delSistema());
        entregaDelMesCU = entregaCon(
                Reloj.fijo(MES_TERMINADO.atDay(15).atStartOfDay(Reloj.ZONA).toInstant()));
        liquidacionCU = new CU114LiquidarPublicidad(datos, facturacion, anunciantes, outbox, Reloj.delSistema());
    }

    /** La entrega con otro reloj, para los bordes del dia. */
    static CU113EntregarAnuncio entregaCon(Reloj reloj) {
        var datos = new Datos(dsl);
        var entregas = new EntregaRepositorio();
        var campanas = new CampanaRepositorio();
        var anunciantes = new AnuncianteRepositorio();
        var outbox = new Outbox("publicidad");
        return new CU113EntregarAnuncio(
                datos,
                entregas,
                new EleccionDeAnuncio(new CandidatosRepositorio(), reloj),
                campanas,
                anunciantes,
                outbox,
                reloj);
    }

    protected ContextoSesion contextoDe(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    protected int contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).intValue();
    }

    protected String raizDe(Throwable e) {
        Throwable raiz = e;
        while (raiz.getCause() != null && raiz.getCause() != raiz) {
            raiz = raiz.getCause();
        }
        return String.valueOf(raiz.getMessage());
    }

    /** Devuelve el mensaje con que la BASE rechaza, o vacio si no rechazo. Como dueno: rechaza la regla, no la RLS. */
    protected String rechazaLaBase(String sql, Object... parametros) {
        try {
            dslFixtura.transaction(t -> {
                t.dsl().execute(sql, parametros);
                throw new Deshacer();
            });
            return "";
        } catch (Deshacer sinRechazo) {
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }

    /** Deja una campana como las de antes de R-PUB-43. Con la regla puesta no se puede: por eso va como dueno y sin ella. */
    static void borrarElAutor(UUID campanaId) {
        dslFixtura.transaction(t -> {
            t.dsl()
                    .execute(
                            "ALTER TABLE publicidad.campana_publicitaria DISABLE TRIGGER tg_campana_publicitaria_con_autor");
            t.dsl().execute("UPDATE publicidad.campana_publicitaria SET creada_por = NULL WHERE id = ?", campanaId);
            t.dsl()
                    .execute(
                            "ALTER TABLE publicidad.campana_publicitaria ENABLE TRIGGER tg_campana_publicitaria_con_autor");
        });
    }

    /** Para deshacer lo que la base si admitio. */
    private static final class Deshacer extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
