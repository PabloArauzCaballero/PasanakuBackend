package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.entregas.aplicacion.CU28AnularOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaIntento;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/**
 * Lo comun de las pruebas de H19 (REV-10 9.ª pasada): una orden RETENIDA por desenlace desconocido, su anulacion con el
 * proveedor DOBLE declarado (regla 65, P-14) y las respuestas de pago que se anotan por el caso de uso.
 */
abstract class EscenarioDePagoTardio extends EscenarioDeDesembolso {

    protected static final String MOTIVO = "Conciliacion con el proveedor tras cuatro timeouts";
    protected FabricaDeAnulacion.ProveedorDoble proveedor;
    protected CU28AnularOrden anulacionCU;
    protected ContextoSesion operador;

    @BeforeEach
    protected void armarAnulacion() {
        proveedor = new FabricaDeAnulacion.ProveedorDoble();
        anulacionCU = FabricaDeAnulacion.con(new Datos(dsl), stepUpEnConvivencia, proveedor);
        operador = deOperador();
    }

    protected String valor(String sql, Object... p) {
        return String.valueOf(dslFixtura.fetchValue(sql, p));
    }

    protected String estadoDe(UUID ordenId) {
        return valor("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenId);
    }

    protected String estadoEntrega(Caso c) {
        return valor("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", c.entregaId());
    }

    protected int acreditados(UUID ordenId) {
        return contar(
                """
                SELECT count(*)::int FROM entregas.evento_dominio WHERE tipo = 'entregas.desembolso_acreditado'
                AND agregado_id = ?""",
                ordenId);
    }

    protected int incidencias(Caso c, String tipo, String estado) {
        return contar(
                "SELECT count(*)::int FROM entregas.incidencia_entrega WHERE entrega_id = ? AND tipo = ? AND estado = ?",
                c.entregaId(),
                tipo,
                estado);
    }

    protected void contesta(UUID ordenId, String codigo) {
        transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(ordenId, arranco(), false, null, codigo, "respuesta del banco"), tesoreria));
    }

    protected SalidaIntento pago(UUID ordenId, String referencia, Dinero monto) {
        return transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(ordenId, arranco(), true, referencia, null, "pagado", monto), tesoreria));
    }

    protected SalidaIntento pago(UUID ordenId, String referencia) {
        return pago(ordenId, referencia, null);
    }

    protected SalidaOrden retenidaPorDesenlace(Caso c, String clave) {
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, clave), tesoreria));
        contesta(o.ordenId(), null);
        contesta(o.ordenId(), "SIN_RESPUESTA");
        contesta(o.ordenId(), null);
        contesta(o.ordenId(), "SIN_RESPUESTA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        return o;
    }

    /** RETENIDA por desenlace + anulacion pedida + el proveedor no sabe → ANULACION_PENDIENTE (caso J). */
    protected SalidaOrden enAnulacionPendiente(Caso c, String clave) {
        SalidaOrden o = retenidaPorDesenlace(c, clave);
        proveedor.noSabe();
        assertThat(anulacionCU.anular(o.ordenId(), MOTIVO, null, operador).estado())
                .isEqualTo("ANULACION_PENDIENTE");
        return o;
    }

    protected String codigoDe(Runnable accion) {
        var error = catchThrowableOfType(ErrorDeNegocio.class, accion::run);
        return error == null ? "sin error" : error.codigo().valor();
    }

    protected void cuentaDejaDeEstarApta(Caso c) {
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'PENDIENTE', verificada_en = NULL
                WHERE id = ?""",
                c.cuentaId());
    }
}
