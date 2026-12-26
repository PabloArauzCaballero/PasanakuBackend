package bo.aportaya.entregas;

import bo.aportaya.entregas.aplicacion.AplicarTurnosAsignados;
import bo.aportaya.entregas.aplicacion.AplicarTurnosAsignados.TurnosAsignados;
import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.DesembolsoAutomatico;
import bo.aportaya.entregas.aplicacion.DesembolsoAutomatico.Resultado;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica.PeriodoRecaudado;
import bo.aportaya.entregas.aplicacion.PasosDeEntregaAutomatica;
import bo.aportaya.entregas.dominio.EsperaCreciente;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.SagaDeEntregaAutomaticaRepositorio;
import bo.aportaya.entregas.infraestructura.SagaDeEntregaAutomaticaRepositorio.Saga;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio.Turno;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;

/**
 * El armado de la saga de la entrega automatica contra la base REAL (F3.L2.M01 + H3.S2.M1). Los productores
 * ({@code aportes.periodo_recaudado}, {@code grupos.turnos_asignados}) no existen todavia: sus eventos se construyen
 * segun los pactos. Son DOBLES declarados (regla 65): {@code aportes} (el de {@link BaseDeEntregas}), la medida sobre la
 * cuenta ({@code identidad}), el metodo de desembolso y el proveedor de las ordenes (ambos DECISION_REQUIRED).
 */
abstract class BaseDeSagaAutomatica extends BaseDePozoCompleto {

    protected static final String NOMBRE = "Maria Fernanda Quispe";
    protected static final String DOCUMENTO = "8123456";

    /** La de application.yml. */
    protected static final EsperaCreciente ESPERA = new EsperaCreciente(Duration.ofMinutes(5), Duration.ofHours(1), 6);

    protected AplicarTurnosAsignados turnosCU;
    protected EntregaAutomatica automatica;
    protected DesembolsoAutomatico desembolso;

    /** DOBLE de identidad: {@code true} = el beneficiario tiene una medida vigente que retiene la entrega. */
    protected final AtomicBoolean medidaVigente = new AtomicBoolean(false);

    /** DOBLE del proveedor de las ordenes: vacio = todavia no hay uno elegido. */
    protected Optional<UUID> proveedorElegido = Optional.empty();

    @BeforeEach
    void armarLaSaga() {
        titularesDoble.vuelve();
        Datos datos = new Datos(dsl);
        // Spring abre la transaccion en @Transactional; aca se abre a mano alrededor de cada paso LOCAL.
        var pasos =
                new PasosDeEntregaAutomatica(
                        datos, new SagaDeEntregaAutomaticaRepositorio(), new TurnoDelGrupoRepositorio(), ESPERA) {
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
                    public boolean fallar(UUID periodo, String motivo, String correlacion) {
                        return transaccion.execute(t -> super.fallar(periodo, motivo, correlacion));
                    }

                    @Override
                    public void postergar(UUID periodo, String correlacion) {
                        transaccion.executeWithoutResult(t -> super.postergar(periodo, correlacion));
                    }

                    @Override
                    public void retener(UUID periodo, String correlacion) {
                        transaccion.executeWithoutResult(t -> super.retener(periodo, correlacion));
                    }

                    @Override
                    public int retenidas() {
                        return transaccion.execute(t -> super.retenidas());
                    }

                    @Override
                    public boolean reintentar(Saga saga, String motivo, OffsetDateTime ahora) {
                        return transaccion.execute(t -> super.reintentar(saga, motivo, ahora));
                    }

                    @Override
                    public int atascadas() {
                        return transaccion.execute(t -> super.atascadas());
                    }

                    @Override
                    public int fallidas() {
                        return transaccion.execute(t -> super.fallidas());
                    }

                    @Override
                    public List<UUID> iniciadas(OffsetDateTime antesDe, OffsetDateTime ahora, int limite) {
                        return transaccion.execute(t -> super.iniciadas(antesDe, ahora, limite));
                    }
                };
        turnosCU = new AplicarTurnosAsignados(datos, new TurnoDelGrupoRepositorio(), Reloj.delSistema()) {
            @Override
            public Salida procesar(TurnosAsignados evento) {
                return transaccion.execute(t -> super.procesar(evento));
            }
        };
        var autorizacion =
                new CU22LiquidarEntrega(
                        datos,
                        new EntregaRepositorio(),
                        new Outbox("entregas"),
                        Reloj.delSistema(),
                        stepUpEnConvivencia) {
                    @Override
                    public SalidaAutorizacion autorizarPorSistema(UUID entregaId, ContextoSesion ctx) {
                        return transaccion.execute(t -> super.autorizarPorSistema(entregaId, ctx));
                    }
                };
        desembolso = new DesembolsoAutomatico(
                datos,
                transaccion,
                new EntregaRepositorio(),
                new CuentaDestinoRepositorio(),
                participante -> medidaVigente.get(),
                metodo -> proveedorElegido,
                autorizacion,
                desembolsoCU,
                Reloj.delSistema());
        // DOBLE del metodo de desembolso (DECISION_REQUIRED): la propuesta, con una cuenta verificada de billetera.
        automatica = new EntregaAutomatica(
                pasos, pozoCU, Reloj.delSistema(), participante -> Optional.of("BILLETERA_MOVIL"), desembolso);
        proveedorElegido = Optional.of(fixtura.proveedor());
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
        return dslFixtura
                .fetchValue(
                        "SELECT estado FROM entregas.estado_saga WHERE tipo_saga = 'entrega-automatica' AND clave_negocio = ?",
                        c.e().periodoId().toString())
                .toString();
    }

    /** Como si ya hubiera pasado el tiempo hasta el proximo intento. */
    protected void pasaLaEspera(Caso c) {
        dslFixtura.execute(
                "UPDATE entregas.estado_saga SET datos = datos || jsonb_build_object('proximoEn', now() - interval '1 second') WHERE clave_negocio = ?",
                c.e().periodoId().toString());
    }

    protected String datoDeLaSaga(Caso c, String clave) {
        return texto(
                "SELECT datos ->> ? FROM entregas.estado_saga WHERE clave_negocio = ?",
                clave,
                c.e().periodoId().toString());
    }

    /** La cuenta de cobro del beneficiario: registrada por el, VERIFICADA por el verificador (doble), con o sin enfriamiento. */
    protected UUID cuentaDelBeneficiario(Caso c, boolean fueraDeEnfriamiento) {
        var cuenta = transaccion.execute(t -> cuentaCU.registrar(
                new EntradaRegistro(
                        "AHORRO", "Banco de Prueba", "4012345678", NOMBRE, DOCUMENTO, NOMBRE, DOCUMENTO, "BOB"),
                c.ctx()));
        fixtura.verificadaPorElVerificador(cuenta.cuentaId());
        if (fueraDeEnfriamiento) {
            fixtura.fueraDeEnfriamiento(cuenta.cuentaId());
        }
        return cuenta.cuentaId();
    }

    protected UUID uuid(String consulta, Object... parametros) {
        return (UUID) dslFixtura.fetchValue(consulta, parametros);
    }

    protected String texto(String consulta, Object... parametros) {
        return (String) dslFixtura.fetchValue(consulta, parametros);
    }

    protected Caso conTurno() {
        var c = casoSinReplica();
        turnosCU.procesar(turnos(c, 1));
        return c;
    }

    protected UUID entregaDe(Caso c) {
        return uuid("SELECT id FROM entregas.entrega_fondo WHERE turno_id = ?", c.e().turnoId());
    }

    protected int ordenes(Caso c) {
        return contar("SELECT count(*)::int FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaDe(c));
    }

    protected String estadoDeLaEntrega(Caso c) {
        return texto("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", entregaDe(c));
    }

    protected int eventos(String tipo, UUID agregado) {
        return contar(
                "SELECT count(*)::int FROM entregas.evento_dominio WHERE tipo = ? AND agregado_id = ?", tipo, agregado);
    }

    protected UUID ordenDe(Caso c) {
        return uuid("SELECT id FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaDe(c));
    }

    protected Resultado paso(Caso c) {
        return desembolso.avanzar(
                entregaDe(c),
                c.e().periodoId(),
                "BILLETERA_MOVIL",
                UUID.randomUUID().toString());
    }
}
