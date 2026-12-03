package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28AnularOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.aplicacion.OrdenVivaExistente;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-23 (REV-10, 4.ª pasada) · una orden RETENIDA que LLEGO al proveedor (intento abierto) no se anula sin que el
 * proveedor confirme la cancelacion: si no, se emite otra, el proveedor paga la primera tarde y son dos pagos. Base real;
 * el proveedor es un DOBLE declarado en los tres niveles del contrato (regla 65): confirma, no se sabe / se cae, rechaza.
 */
class CU28AnulacionProveedorTest extends EscenarioDeDesembolso {

    static final String MOTIVO = "La cuenta destino dejo de estar verificada con la orden en vuelo";
    FabricaDeAnulacion.ProveedorDoble proveedor;
    CU28AnularOrden anulacionCU;

    @BeforeEach
    void armarAnulacion() {
        proveedor = new FabricaDeAnulacion.ProveedorDoble();
        anulacionCU = FabricaDeAnulacion.con(new Datos(dsl), stepUpEnConvivencia, proveedor);
    }

    String estadoDe(UUID ordenId) {
        return dslFixtura
                .fetchValue("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenId)
                .toString();
    }

    /** La orden salio hacia el proveedor (intento PENDIENTE) y la correccion R10-14/R10-18 la retuvo al degradar la cuenta. */
    SalidaOrden enVueloRetenida(Caso c, String clave) throws IOException {
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, clave), tesoreria));
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'PENDIENTE', verificada_en = NULL
                 WHERE id = ?""",
                c.cuentaId());
        dslFixtura.execute(CU28OrdenEnVueloTest.correccion());
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.intento_desembolso
                         WHERE orden_desembolso_id = ? AND resultado = 'PENDIENTE'""",
                        o.ordenId()))
                .as("llego al proveedor: intento abierto")
                .isEqualTo(1);
        return o;
    }

    /** Con la cuenta otra vez apta, emitir una orden nueva para la misma entrega. */
    void cuentaOtraVezApta(Caso c) {
        fixtura.verificadaPorElVerificador(c.cuentaId());
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour'
                 WHERE id = ?""",
                c.cuentaId());
    }

    CU28AnularOrden.Salida anular(UUID ordenId, ContextoSesion quien) {
        return anulacionCU.anular(ordenId, MOTIVO, null, quien);
    }

    int ordenes(Caso c) {
        return contar("SELECT count(*)::int FROM entregas.orden_desembolso WHERE entrega_id = ?", c.entregaId());
    }

    @Test
    @DisplayName(
            "rechaza · R10-23: el proveedor CONFIRMA la cancelacion: la orden queda CANCELADA con su referencia, una"
                    + " sola pregunta con clave por orden, y la entrega vuelve a admitir una orden")
    void proveedorConfirma() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = enVueloRetenida(c, "prov-ok");
        proveedor.confirma("CANC-PROV-0001");

        var salida = anular(o.ordenId(), deOperador());

        assertThat(salida.estado()).isEqualTo("CANCELADA");
        assertThat(dslFixtura.fetchValue(
                        "SELECT cancelacion_proveedor_ref FROM entregas.orden_desembolso WHERE id = ?", o.ordenId()))
                .isEqualTo("CANC-PROV-0001");
        assertThat(proveedor.claves).containsExactly("anulacion-" + o.ordenId());
        cuentaOtraVezApta(c);
        var nueva = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "prov-ok-2"), tesoreria));
        assertThat(nueva.esNueva()).isTrue();
    }

    @Test
    @DisplayName(
            "rechaza · R10-23: sin respuesta del proveedor (no se sabe, o se cae) la orden queda ANULACION_PENDIENTE"
                    + " y la entrega NO admite otra orden; repetir la anulacion vuelve a preguntar con la misma clave")
    void proveedorNoSabe() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = enVueloRetenida(c, "prov-nosabe");
        ContextoSesion otro = deOperador();
        proveedor.noSabe();

        assertThat(anular(o.ordenId(), otro).estado()).isEqualTo("ANULACION_PENDIENTE");
        assertThat(estadoDe(o.ordenId())).isEqualTo("ANULACION_PENDIENTE");
        cuentaOtraVezApta(c);
        assertThatThrownBy(() -> transaccion.execute(t -> desembolsoCU.emitir(orden(c, "prov-nosabe-2"), tesoreria)))
                .isInstanceOf(OrdenVivaExistente.class);

        proveedor.seCae();
        assertThat(anular(o.ordenId(), otro).estado()).isEqualTo("ANULACION_PENDIENTE");
        assertThat(proveedor.claves).containsExactly("anulacion-" + o.ordenId(), "anulacion-" + o.ordenId());
        assertThat(ordenes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · R10-23: el proveedor RECHAZA la cancelacion: vuelve a RETENIDA con incidencia CRITICA y"
            + " AP-CU28-21")
    void proveedorRechaza() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = enVueloRetenida(c, "prov-rechaza");
        proveedor.rechaza();

        assertThatThrownBy(() -> anular(o.ordenId(), deOperador()))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU28-21"));
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.incidencia_entrega
                         WHERE entrega_id = ? AND tipo = 'CUENTA_DESTINO_NO_VERIFICADA' AND severidad = 'CRITICA'
                           AND estado = 'ABIERTA'""",
                        c.entregaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · R10-23: el proveedor paga TARDE mientras la anulacion esta pendiente: nunca hay dos pagos ni"
                    + " una segunda orden, aunque despues confirme la cancelacion (AP-CU28-16)")
    void pagoTardioNuncaDosPagos() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = enVueloRetenida(c, "prov-tarde");
        ContextoSesion otro = deOperador();
        proveedor.noSabe();
        assertThat(anular(o.ordenId(), otro).estado()).isEqualTo("ANULACION_PENDIENTE");

        // El proveedor informa que la pago (aviso tardio).
        transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(o.ordenId(), arranco(), true, "REF-TARDE-1", null, "OK"), tesoreria));
        // R10-40 (H19): la cuenta no esta apta, asi que no se concilia; la anulacion pierde objeto en el mismo paso y
        // la
        // orden vuelve a RETENIDA con el pago anotado (antes quedaba colgada en ANULACION_PENDIENTE).
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");

        // ... y despues "confirma" la cancelacion: no se anula, vuelve a RETENIDA.
        proveedor.confirma("CANC-CONTRADICTORIA");
        assertThatThrownBy(() -> anular(o.ordenId(), otro))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU28-16"));
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");

        cuentaOtraVezApta(c);
        assertThatThrownBy(() -> transaccion.execute(t -> desembolsoCU.emitir(orden(c, "prov-tarde-2"), tesoreria)))
                .isInstanceOf(OrdenVivaExistente.class);
        assertThat(ordenes(c)).as("una sola orden para la entrega").isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.evento_dominio
                         WHERE tipo = 'entregas.desembolso_acreditado' AND payload->>'entregaId' = ?""",
                        c.entregaId().toString()))
                .isZero();
    }

    @Test
    @DisplayName("rls · INVALIDO · R10-23: la base no deja anular una orden que llego al proveedor sin su cancelacion"
            + " confirmada, con ningun rol")
    void laBaseExigeLaConfirmacion() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = enVueloRetenida(c, "prov-base");

        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        UPDATE entregas.orden_desembolso
                           SET estado = 'CANCELADA', anulada_por = ?, anulada_en = now(), motivo_anulacion = 'x'
                         WHERE id = ?""",
                        UUID.randomUUID(),
                        o.ordenId()))
                .hasMessageContaining("R-DES-07")
                .hasMessageContaining("cancelacion confirmada");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName("rechaza · R10-25: una ANULACION_PENDIENTE la retoma otro operador que no la emitio (vuelve a"
            + " preguntar con la misma clave); quien la emitio sigue sin poder anularla (AP-CU28-17)")
    void otroOperadorRetomaLaPendiente() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = enVueloRetenida(c, "prov-retoma");
        proveedor.noSabe();
        assertThat(anular(o.ordenId(), deOperador()).estado()).isEqualTo("ANULACION_PENDIENTE");

        assertThatThrownBy(() -> anular(o.ordenId(), tesoreria))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU28-17"));

        proveedor.confirma("CANC-PROV-RETOMA");
        assertThat(anular(o.ordenId(), deOperador()).estado()).isEqualTo("CANCELADA");
        assertThat(proveedor.claves).containsExactly("anulacion-" + o.ordenId(), "anulacion-" + o.ordenId());
    }
}
