package bo.aportaya.cumplimiento.cribados;

import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143LiberarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143PedirDatos;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.FrenoDeSalidas;
import bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.cribados.infraestructura.ControlDePersonasRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FrenosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.CasoLftRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DiligenciaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Base de las pruebas de CU-143 (lado cumplimiento) contra PostgreSQL REAL: arma los casos de uso con el doble
 * declarado de listas (regla 65, A2-11, registros SINTETICOS) y los ayudantes de lectura de la base.
 */
abstract class BaseDeCribados {
    static final String SIN_FUENTE = "Empresa Sintetica Sin Fuente SRL";
    static final String REGISTROS =
            "Empresa Sintetica Restringida SRL|9990001;Comercial Ficticia de Prueba SA|;Persona Inventada en Lista|XZ9871";
    static final AtomicInteger TELEFONO = new AtomicInteger(31_000_000);

    static DSLContext dslFixtura;
    static DSLContext dslServicio;
    static TransactionTemplate transaccion;
    static CU143CribarContraparte cribar;
    static CU143CribarContraparte cribarSinListas;
    static CU143ConsultarCribado consultar;
    static CU143ResolverCribado resolver;
    static CU143PedirDatos pedirDatos;
    static CU143LiberarCribado liberar;
    static LiberarSalidas liberarSalidas;
    static FrenoDeSalidas freno;
    static BitacoraDeCribados bitacora;
    static ControlDePersonasRepositorio control;
    static FrenosRepositorio frenos;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_cumplimiento");
        DSLContext dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslServicio = dsl;
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        Datos datos = new Datos(dsl);
        CribadosRepositorio repositorio = new CribadosRepositorio();
        cribar = new CU143CribarContraparte(
                datos,
                repositorio,
                new FuenteDeListasDoble(true, "DOBLE-PRUEBA", REGISTROS, SIN_FUENTE),
                Reloj.delSistema(),
                CriteriosSinteticos.CRIBADO);
        cribarSinListas = new CU143CribarContraparte(
                datos,
                repositorio,
                new FuenteDeListasDoble(false, "DOBLE-PRUEBA", REGISTROS, SIN_FUENTE),
                Reloj.delSistema(),
                CriteriosSinteticos.CRIBADO);
        bitacora = new BitacoraDeCribados();
        control = new ControlDePersonasRepositorio();
        controlEncendido(true);
        consultar = new CU143ConsultarCribado(datos, repositorio, bitacora, Reloj.delSistema());
        pedirDatos = new CU143PedirDatos(datos, repositorio, bitacora, new Outbox("cumplimiento"), Reloj.delSistema());
        liberar = new CU143LiberarCribado(datos, repositorio, bitacora, new Outbox("cumplimiento"), Reloj.delSistema());
        var casos = new CasoLftRepositorio();
        frenos = new FrenosRepositorio();
        freno = new FrenoDeSalidas(frenos, new Outbox("cumplimiento"), Reloj.delSistema());
        resolver = new CU143ResolverCribado(
                datos,
                repositorio,
                bitacora,
                new Outbox("cumplimiento"),
                freno,
                new CU03DeclararPep(
                        datos,
                        new DeclaracionPepRepositorio(),
                        new CalificacionRiesgoRepositorio(),
                        new DiligenciaRepositorio(),
                        casos,
                        Reloj.delSistema(),
                        6,
                        30),
                Reloj.delSistema());
        liberarSalidas = new LiberarSalidas(datos, repositorio, frenos, freno, bitacora, Reloj.delSistema());
    }

    // ---- armado

    /** El control, encendido desde hace un dia; {@code aplica}: ya con el visto de dos personas. */
    static void controlEncendido(boolean aplica) {
        dslFixtura.execute("ALTER TABLE cumplimiento.control_de_personas DISABLE TRIGGER tg_control_de_personas_modo");
        dslFixtura.execute("DELETE FROM cumplimiento.control_de_personas");
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.control_de_personas
                    (encendido, exigido, modo, encendido_desde, propuesto_por, propuesto_en, aprobado_por, aprobado_en, actualizado_en)
                VALUES (true, false, ?, now() - interval '1 day', ?::uuid, ?::timestamptz, ?::uuid, ?::timestamptz, now())
                """,
                aplica ? "APLICA" : "SOLO_CUENTA",
                aplica ? usuario() : null,
                aplica ? OffsetDateTime.now() : null,
                aplica ? usuario() : null,
                aplica ? OffsetDateTime.now() : null);
        dslFixtura.execute("ALTER TABLE cumplimiento.control_de_personas ENABLE TRIGGER tg_control_de_personas_modo");
    }

    /** La cuenta de servicio de publicidad: identidad le abre la misma sesion que a un operador. */
    static ContextoSesion publicidad() {
        return ContextoSesion.de(
                usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    static ContextoSesion oficial(UUID usuario) {
        return ContextoSesion.de(
                usuario, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    /** Un usuario real (sintetico): {@code resuelto_por} tiene FK a {@code identidad.usuario}. */
    static UUID usuario() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                     estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Oficial', 'Sintetico', ?, DATE '1985-01-01', 'ACTIVO', 'BASICO',
                        'es', 'America/La_Paz', now())
                """,
                id,
                "CRB-" + SufijoUnico.nuevo(),
                "+591" + TELEFONO.incrementAndGet());
        return id;
    }

    static FichaDeCribado cribarCon(UUID clave, UUID referencia, String razonSocial, String nit) {
        return transaccion.execute(t -> cribar.ejecutar(
                clave,
                new CU143CribarContraparte.Entrada(referencia, razonSocial, nit, null, null, null),
                publicidad()));
    }

    static FichaDeCribado coincidencia() {
        return cribarCon(UUID.randomUUID(), UUID.randomUUID(), "EMPRESA SINTÉTICA RESTRINGIDA S.R.L.", null);
    }

    static Optional<FichaDeCribado> resolverCon(UUID cribadoId, String decision, UUID oficial) {
        return resolverCon(cribadoId, decision, "homonimo sin relacion", oficial);
    }

    static Optional<FichaDeCribado> resolverCon(UUID cribadoId, String decision, String fundamento, UUID oficial) {
        return transaccion.execute(t -> resolver.ejecutar(
                cribadoId, decision, fundamento, "Consulta sintetica del registro", oficial(oficial)));
    }

    /** Filas de {@code comun.bitacora_evento} del cribado con esa accion. */
    static int bitacora(UUID cribadoId, String accion) {
        return dslFixtura.fetchCount(DSL.selectFrom("comun.bitacora_evento")
                .where("entidad = 'cribado_contraparte' AND entidad_id = ? AND accion = ?", cribadoId, accion));
    }

    static Optional<FichaDeCribado> leer(UUID cribadoId) {
        Optional<FichaDeCribado> leida = transaccion.execute(t -> consultar.ejecutar(cribadoId, true, publicidad()));
        return leida;
    }

    static int filasPorClave(UUID clave) {
        return dslFixtura.fetchCount(
                DSL.table("cumplimiento.cribado_contraparte"),
                DSL.field("clave_idempotencia").eq("CRIBADO:" + clave));
    }

    static int eventosResueltos(UUID cribadoId) {
        return dslFixtura.fetchCount(
                DSL.table("cumplimiento.evento_dominio"),
                DSL.field("tipo")
                        .eq("cumplimiento.cribado_resuelto")
                        .and(DSL.field("agregado_id").eq(cribadoId)));
    }

    // ---- cribar
}
