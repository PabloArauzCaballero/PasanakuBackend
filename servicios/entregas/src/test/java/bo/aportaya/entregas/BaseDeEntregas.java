package bo.aportaya.entregas;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.aplicacion.ExigenciaDeStepUp;
import bo.aportaya.entregas.aplicacion.RegistroDelFondeo;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.FondeoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** El armado del carril de entregas, con las piezas construidas a mano. */
abstract class BaseDeEntregas {

    /**
     * La pimienta del hash de busqueda.
     *
     * <p>En produccion sale del almacen de secretos; aca es un valor de prueba fijo
     * para que el hash sea reproducible entre corridas. Lo que importa del invariante
     * —que exista y que no se guarde junto al hash— se verifica igual.
     */
    protected static final String PIMIENTA = "pimienta-de-prueba-no-es-la-de-produccion";

    /** La llave del cifrado del numero de cuenta: de prueba y distinta de la pimienta (F1.L2.M07). */
    protected static final String LLAVE_DE_CIFRADO = "llave-de-cifrado-de-prueba-no-es-la-de-produccion";

    protected static final int VERSION_LLAVE = 1;
    protected static final int MAXIMO_DE_CUENTAS = 3;
    protected static final Duration ENFRIAMIENTO = Duration.ofHours(24);
    protected static final int INTENTOS_MAXIMOS = 3;

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static TransactionTemplate transaccionDelDueno;
    protected static FixturaDeEntregas fixtura;
    protected static Consumidos consumidos;

    protected static CU18RegistrarCuentaDestino cuentaCU;
    protected static CU22LiquidarEntrega entregaCU;
    protected static RegistroDelFondeo registroDelFondeo;
    protected static DoblesDelPozo.Aportes aportesDoble;
    protected static DoblesDelPozo.Titulares titularesDoble;
    protected static CU22EntregarPozoCompleto pozoCU;
    protected static CU28EmitirDesembolso desembolsoCU;
    protected static bo.aportaya.entregas.aplicacion.DevolucionDelBanco devolucionCU;
    protected static ExigenciaDeStepUp stepUpEnConvivencia;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_entregas");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        DataSource dueno = ComoElServicio.dueno();
        dslFixtura = DSL.using(new TransactionAwareDataSourceProxy(dueno), SQLDialect.POSTGRES);
        transaccionDelDueno = new TransactionTemplate(new DataSourceTransactionManager(dueno));
        var gestor = new DataSourceTransactionManager(fuente);
        transaccion = new TransactionTemplate(gestor);
        fixtura = new FixturaDeEntregas(dslFixtura);
        consumidos = new Consumidos("entregas");

        Datos datos = new Datos(dsl);
        Outbox outbox = new Outbox("entregas");
        var cuentas = new CuentaDestinoRepositorio();
        var entregas = new EntregaRepositorio();

        cuentaCU = new CU18RegistrarCuentaDestino(
                datos,
                cuentas,
                outbox,
                Reloj.delSistema(),
                PIMIENTA,
                LLAVE_DE_CIFRADO,
                VERSION_LLAVE,
                MAXIMO_DE_CUENTAS,
                ENFRIAMIENTO);
        // DOBLE DECLARADO (regla 65): las pruebas heredadas no prueban el step-up y tratan cada firma como ya
        // confirmada
        // con su segundo factor. Antes corrian en una convivencia sin fin (9999-12-31): una prueba que dependiera de la
        // fecha de hoy se romperia sola el dia del corte. El step-up se prueba con la
        // validacion real en CU22StepUpTest, CU28StepUpTest y CU22StepUpAtaduraTest.
        stepUpEnConvivencia = new FirmaYaConfirmadaDePrueba();
        entregaCU = new CU22LiquidarEntrega(datos, entregas, outbox, Reloj.delSistema(), stepUpEnConvivencia);
        // En produccion Spring abre la transaccion en @Transactional; aca se arma a mano, asi que el
        // doble la abre alrededor de la escritura LOCAL y nada mas: las preguntas a otros servicios
        // siguen quedando FUERA de ella, como en el servicio real.
        registroDelFondeo =
                new RegistroDelFondeo(
                        datos, new FondeoRepositorio(), entregas, outbox, Reloj.delSistema(), Duration.ofHours(24)) {
                    @Override
                    public Salida registrar(
                            Entrada e,
                            bo.aportaya.entregas.dominio.FondeoDelPozo.Resultado cifras,
                            java.time.OffsetDateTime corte,
                            ContextoSesion ctx) {
                        return transaccion.execute(t -> super.registrar(e, cifras, corte, ctx));
                    }

                    @Override
                    public Salida refondear(
                            Entrada e,
                            bo.aportaya.entregas.dominio.FondeoDelPozo.Resultado cifras,
                            java.time.OffsetDateTime corte,
                            ContextoSesion ctx,
                            boolean explicito) {
                        return transaccion.execute(t -> super.refondear(e, cifras, corte, ctx, explicito));
                    }

                    @Override
                    public Salida refondear(
                            Entrada e,
                            bo.aportaya.entregas.dominio.FondeoDelPozo.Resultado cifras,
                            java.time.OffsetDateTime corte,
                            ContextoSesion ctx,
                            String clave) {
                        return transaccion.execute(t -> super.refondear(e, cifras, corte, ctx, clave));
                    }

                    @Override
                    public java.util.Optional<CU22EntregarPozoCompleto.Entrada> entradaDe(
                            java.util.UUID entregaId, ContextoSesion ctx) {
                        return transaccion.execute(t -> super.entradaDe(entregaId, ctx));
                    }
                };
        aportesDoble = new DoblesDelPozo.Aportes();
        titularesDoble = new DoblesDelPozo.Titulares(turno -> dslFixtura
                .fetchOptional(
                        """
                        SELECT coalesce(r.titular_participante_id, c.participante_id)
                          FROM grupos.turno t JOIN grupos.cupo c ON c.id = t.cupo_id
                          LEFT JOIN entregas.turno_del_grupo r ON r.turno_id = t.id
                         WHERE t.id = ?
                        """,
                        turno)
                .map(f -> f.get(0, java.util.UUID.class)));
        pozoCU = new CU22EntregarPozoCompleto(aportesDoble, registroDelFondeo, titularesDoble);
        devolucionCU = new bo.aportaya.entregas.aplicacion.DevolucionDelBanco(
                datos,
                new DesembolsoRepositorio(),
                new bo.aportaya.entregas.infraestructura.DevolucionRepositorio(),
                entregas,
                new bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio(),
                outbox,
                Reloj.delSistema(),
                Duration.ofHours(24));
        desembolsoCU = new CU28EmitirDesembolso(
                datos,
                new DesembolsoRepositorio(),
                entregas,
                cuentas,
                new FondeoRepositorio(),
                stepUpEnConvivencia,
                new bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio(),
                outbox,
                Reloj.delSistema(),
                INTENTOS_MAXIMOS,
                Duration.ofMinutes(15),
                Duration.ofHours(24),
                // EJEC-20b (R20-01): CU-28 relee el recaudo del dueño antes de emitir; el doble de aportes (regla 65).
                aportesDoble,
                titularesDoble,
                transaccion);
    }

    /**
     * Una entrega como nace hoy: del fondeo del pozo completo, con aportes confirmando Bs 6.000 en caja (el doble de
     * aportes, regla 65). La liquidacion con importes del pedido se retiro (F1.L2.M09).
     */
    protected UUID entregaFondeada(FixturaDeEntregas.Escenario e, String metodo, ContextoSesion ctx) {
        aportesDoble.responde(new bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo.Recaudo(
                e.periodoId(),
                e.grupoId(),
                java.time.OffsetDateTime.now(),
                bo.aportaya.plataforma.dominio.Dinero.de("6000.00", bo.aportaya.plataforma.dominio.Moneda.BOB),
                bo.aportaya.plataforma.dominio.Dinero.de("6000.00", bo.aportaya.plataforma.dominio.Moneda.BOB),
                bo.aportaya.plataforma.dominio.Dinero.de("0.00", bo.aportaya.plataforma.dominio.Moneda.BOB)));
        return pozoCU.fondear(
                        new CU22EntregarPozoCompleto.Entrada(
                                e.grupoId(),
                                e.periodoId(),
                                e.turnoId(),
                                e.cupoId(),
                                e.participanteId(),
                                metodo,
                                java.time.LocalDate.now(),
                                "fondeo-" + e.turnoId()),
                        ctx)
                .entregaId();
    }

    /** Una sesion de OPERADOR (rol BACKOFFICE): la unica que firma autorizar y emitir (H9, REV-13). */
    protected static ContextoSesion deOperador() {
        return ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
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

    protected String rechazaLaBase(String sql, Object... parametros) {
        try {
            transaccionDelDueno.execute(estado -> {
                dslFixtura.execute(sql, parametros);
                estado.setRollbackOnly();
                return null;
            });
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }
}
