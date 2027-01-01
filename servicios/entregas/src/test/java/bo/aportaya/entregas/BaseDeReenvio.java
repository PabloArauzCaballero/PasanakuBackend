package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.ConstanciaPedida;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.ReenvioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;

/**
 * Lo comun del reenvio (R-DES-11): una orden que el banco rechazo, quien lo pide y quien lo aprueba. La firma de segundo
 * factor es el DOBLE de las pruebas heredadas (regla 65); la validacion real la prueba {@code CU28ReenvioStepUpTest}.
 */
abstract class BaseDeReenvio extends EscenarioDePagoTardio {

    protected static final String FIRMA = "firma-ya-confirmada";
    protected static final String IP = "127.0.0.1";
    protected static final String REFERENCIA = "CONSTANCIA-PRUEBA-0001";

    protected ContextoSesion pide;
    protected ContextoSesion aprueba;

    @BeforeEach
    protected void armarPersonas() {
        pide = deOperador();
        aprueba = deOperador();
    }

    protected ReenviarEntregaRechazada reenvio(CU28EmitirDesembolso emision, boolean habilitado) {
        return new ReenviarEntregaRechazada(
                new Datos(dsl),
                transaccion,
                new ReenvioRepositorio(),
                new EntregaRepositorio(),
                new CuentaDestinoRepositorio(),
                usuario -> false,
                emision,
                Reloj.delSistema(),
                habilitado);
    }

    protected ReenviarEntregaRechazada encendido() {
        return reenvio(desembolsoCU, true);
    }

    /** Rechazada por la cuenta, y quien cobra ya registro otra: es como se puede volver a enviar. */
    protected SalidaOrden rechazada(Caso c) {
        SalidaOrden o = rechazadaSinOtraCuenta(c);
        otraCuenta(c);
        return o;
    }

    protected SalidaOrden rechazadaSinOtraCuenta(Caso c) {
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "original"), tesoreria));
        contesta(o.ordenId(), "CUENTA_CERRADA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RECHAZADA");
        return o;
    }

    /** Otra cuenta del beneficiario, verificada, fuera de enfriamiento y dejada como principal. */
    protected UUID otraCuenta(Caso c) {
        return otraCuenta(c, "5099887766");
    }

    protected UUID otraCuenta(Caso c, String numero) {
        UUID nueva = transaccion
                .execute(t -> cuentaCU.registrar(
                        new EntradaRegistro(
                                "AHORRO", "Otro Banco de Prueba", numero, NOMBRE, DOCUMENTO, NOMBRE, DOCUMENTO, "BOB"),
                        c.ctx()))
                .cuentaId();
        fixtura.verificadaPorElVerificador(nueva);
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET es_principal = false WHERE usuario_id = ?",
                c.usuario());
        dslFixtura.execute("UPDATE entregas.cuenta_bancaria_beneficiario SET es_principal = true WHERE id = ?", nueva);
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour'
                 WHERE id = ?""",
                nueva);
        return nueva;
    }

    /** La cuenta que hoy ve quien aprueba. */
    protected UUID destino(UUID ordenId) {
        var destino = encendido().consultar(ordenId, IP, aprueba).destino();
        return destino == null ? UUID.randomUUID() : destino.cuentaId();
    }

    protected Object aprobar(UUID ordenId, UUID pedidoId, ContextoSesion quien) {
        return encendido().aprobar(ordenId, pedidoId, destino(ordenId), FIRMA, quien);
    }

    protected static void esperar(CountDownLatch senal) {
        try {
            assertThat(senal.await(30, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** Se espera por condicion: la base dice que hay una conexion esperando un candado. */
    protected void esperarAQueHayaUnaBloqueada() {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        String bloqueadas =
                """
                SELECT count(*)::int FROM pg_stat_activity
                 WHERE wait_event_type = 'Lock' AND datname = current_database()""";
        while (contar(bloqueadas) == 0) {
            assertThat(System.nanoTime()).isLessThan(limite);
            Thread.onSpinWait();
        }
    }

    protected static LocalDate hoy() {
        return LocalDate.now(ZoneId.of("America/La_Paz"));
    }

    protected static List<ConstanciaPedida> constancia(UUID ordenId) {
        return List.of(new ConstanciaPedida(ordenId, REFERENCIA, hoy()));
    }

    protected UUID pedido(UUID ordenId) {
        return encendido()
                .pedir(ordenId, constancia(ordenId), IP, pide)
                .pedido()
                .id();
    }

    protected int ordenes(UUID entregaId) {
        return contar("SELECT count(*)::int FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaId);
    }

    /** Las partidas propuestas al mayor por todos los pagos acreditados de la entrega. */
    protected List<String> asientos(UUID entregaId) {
        return dslFixtura
                .fetch(
                        """
                        SELECT (p->>'cuenta') || ' debe=' || (p->>'debe') || ' haber=' || (p->>'haber')
                          FROM entregas.evento_dominio e, jsonb_array_elements(e.payload->'asiento'->'partidas') p
                         WHERE e.tipo = 'entregas.desembolso_acreditado' AND e.payload->>'entregaId' = ?
                         ORDER BY 1""",
                        entregaId.toString())
                .map(r -> String.valueOf(r.get(0)));
    }
}
