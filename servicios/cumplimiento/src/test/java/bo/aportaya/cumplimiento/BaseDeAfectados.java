package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.AnotarAvisoAlAfectado;
import bo.aportaya.cumplimiento.aplicacion.AnotarAvisoAlAfectado.Constancia;
import bo.aportaya.cumplimiento.aplicacion.AnotarAvisoAlAfectado.Resultado;
import bo.aportaya.cumplimiento.aplicacion.CU55AvisarALosAfectados;
import bo.aportaya.cumplimiento.aplicacion.CU55CerrarElAviso;
import bo.aportaya.cumplimiento.aplicacion.CU55EstimarAfectados;
import bo.aportaya.cumplimiento.aplicacion.CU55GestionarIncidente;
import bo.aportaya.cumplimiento.dominio.AlcanceDelIncidente;
import bo.aportaya.cumplimiento.dominio.AvisoPorOtroMedio;
import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos.Situacion;
import bo.aportaya.cumplimiento.infraestructura.AfectadosRepositorio;
import bo.aportaya.cumplimiento.infraestructura.CierreDelAvisoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.EstimacionesRepositorio;
import bo.aportaya.cumplimiento.infraestructura.IncidenteSeguridadRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;

/** Un incidente con sus afectados, con el rol real del servicio: quien carga y quien confirma son dos personas. */
abstract class BaseDeAfectados extends BaseDeCumplimiento {

    protected static final AlcanceDelIncidente ALCANCE = new AlcanceDelIncidente(
            List.of("DOCUMENTO", "CONTACTO"), Optional.of(LocalDate.now().minusDays(3)));

    protected Instant hora = Instant.now();
    protected CU55AvisarALosAfectados cu;
    protected CU55CerrarElAviso cierre;
    protected CU55EstimarAfectados estimar;
    protected ContextoSesion otraPersona;
    protected AnotarAvisoAlAfectado anotar;
    protected ContextoSesion quienCarga;
    protected ContextoSesion quienConfirma;

    @BeforeEach
    void armarElCaso() {
        incidentes.designarResponsableDeSeguridad(fixtura.usuario());
        var repositorio = new IncidenteSeguridadRepositorio();
        var afectados = new AfectadosRepositorio();
        var cierres = new CierreDelAvisoRepositorio();
        cierre = new CU55CerrarElAviso(
                new Datos(dsl),
                repositorio,
                afectados,
                cierres,
                new Outbox("cumplimiento"),
                () -> hora,
                Duration.ofHours(24));
        cu = new CU55AvisarALosAfectados(
                new Datos(dsl),
                repositorio,
                afectados,
                cierres,
                cierre,
                new EstimacionesRepositorio(),
                new Outbox("cumplimiento"),
                () -> hora,
                Duration.ofHours(24));
        estimar = new CU55EstimarAfectados(new Datos(dsl), cierre, new EstimacionesRepositorio(), cierres, () -> hora);
        anotar = new AnotarAvisoAlAfectado(new Datos(dsl), repositorio, afectados, cierre, "cumplimiento");
        quienCarga = ComoElServicio.operador(contexto());
        quienConfirma = ComoElServicio.operador(contexto());
        otraPersona = ComoElServicio.operador(contexto());
    }

    /** Declarado con dos afectados, que es lo que lleva casi toda lista de estas pruebas. */
    protected UUID incidente(boolean datosPersonales) {
        return incidente(datosPersonales, 2);
    }

    protected UUID incidente(boolean datosPersonales, int declarados) {
        return transaccion
                .execute(e -> incidenteCU.registrar(
                        new CU55GestionarIncidente.EntradaIncidente(
                                "FUGA_DE_DATOS",
                                "ALTA",
                                Optional.empty(),
                                datosPersonales,
                                declarados,
                                OffsetDateTime.now(),
                                Optional.empty()),
                        quienCarga))
                .incidenteId();
    }

    protected List<UUID> personas(int cuantas) {
        return IntStream.range(0, cuantas).mapToObj(i -> fixtura.usuario()).toList();
    }

    protected UUID cargar(UUID incidente, List<UUID> personas) {
        return comoOperador(() -> cu.cargar(incidente, personas, ALCANCE, quienCarga))
                .listaId();
    }

    protected void resolver(UUID incidente, UUID lista, boolean confirma, ContextoSesion quien) {
        transaccion.executeWithoutResult(e -> cu.resolver(incidente, lista, confirma, quien));
    }

    protected void porOtroMedio(UUID incidente, UUID persona, Instant cuando) {
        var aviso = new AvisoPorOtroMedio("LLAMADA", cuando.atOffset(ZoneOffset.UTC));
        transaccion.executeWithoutResult(e -> cu.avisadoPorOtroMedio(incidente, persona, aviso, quienConfirma));
    }

    protected void cerrar(UUID incidente) {
        transaccion.executeWithoutResult(e -> cierre.cerrar(incidente, quienConfirma));
    }

    protected void estimar(UUID incidente, int cantidad, ContextoSesion quien) {
        transaccion.executeWithoutResult(
                e -> estimar.estimar(incidente, cantidad, "Aparecio en la investigacion", quien));
    }

    protected void resolverEstimacion(UUID incidente, boolean confirma, ContextoSesion quien) {
        var pedida = estado(incidente, quien).estimaciones().get(0).id();
        transaccion.executeWithoutResult(e -> estimar.resolver(incidente, pedida, confirma, quien));
    }

    protected UUID pedirCierre(UUID incidente, String motivo, ContextoSesion quien) {
        return comoOperador(() -> cierre.pedir(incidente, motivo, quien));
    }

    protected void resolverCierre(UUID incidente, UUID pedido, boolean confirma, ContextoSesion quien) {
        transaccion.executeWithoutResult(e -> cierre.resolver(incidente, pedido, confirma, quien));
    }

    protected Resultado constancia(UUID evento, UUID incidente, UUID persona) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(
                e -> anotar.anotar(new Constancia(evento, incidente, persona, hora.atOffset(ZoneOffset.UTC)), sistema));
    }

    protected CU55AvisarALosAfectados.EstadoDelAviso estado(UUID incidente, ContextoSesion quien) {
        return comoOperador(() -> cu.consultar(incidente, quien));
    }

    protected Situacion situacion(UUID incidente) {
        return estado(incidente, quienConfirma).situacion();
    }

    protected static <T> T comoOperador(java.util.function.Supplier<T> accion) {
        return transaccion.execute(e -> accion.get());
    }

    protected int eventos(UUID incidente, String tipo) {
        return contar(
                "SELECT count(*) FROM cumplimiento.evento_dominio WHERE agregado_id = ? AND tipo = ?", incidente, tipo);
    }

    protected int rastros(ContextoSesion quien) {
        return contar(
                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", quien.usuarioId());
    }

    protected String texto(String sql, Object... parametros) {
        return dslFixtura.fetchOne(sql, parametros).get(0, String.class);
    }

    protected static void rechaza(String codigo, ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().toString())
                .isEqualTo(codigo));
    }
}
