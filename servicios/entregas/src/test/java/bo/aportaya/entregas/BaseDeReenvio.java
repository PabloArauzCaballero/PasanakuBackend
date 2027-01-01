package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.junit.jupiter.api.BeforeEach;

/**
 * Lo comun del reenvio (R-DES-11): una orden que el banco rechazo, quien lo pide y quien lo aprueba. La firma de segundo
 * factor es el DOBLE de las pruebas heredadas (regla 65); la validacion real la prueba {@code CU28ReenvioStepUpTest}.
 */
abstract class BaseDeReenvio extends EscenarioDePagoTardio {

    protected static final String FIRMA = "firma-ya-confirmada";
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

    protected SalidaOrden rechazada(Caso c) {
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "original"), tesoreria));
        contesta(o.ordenId(), "CUENTA_CERRADA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RECHAZADA");
        return o;
    }

    protected static LocalDate hoy() {
        return LocalDate.now(ZoneId.of("America/La_Paz"));
    }

    protected static List<ConstanciaPedida> constancia(UUID ordenId) {
        return List.of(new ConstanciaPedida(ordenId, REFERENCIA, hoy()));
    }

    protected UUID pedido(UUID ordenId) {
        return encendido().pedir(ordenId, constancia(ordenId), pide).pedido().id();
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
