package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28AnularOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.aplicacion.ExigenciaDeStepUp;
import bo.aportaya.entregas.infraestructura.EvidenciaStepUpRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-18 · anular una orden RETENIDA libera la entrega. Base real; el step-up es el doble de convivencia de
 * {@link BaseDeEntregas} salvo en {@link #stepUpExigido()}, que usa la exigencia real con el corte ya pasado.
 */
class CU28AnulacionTest extends EscenarioDeDesembolso {

    static final String MOTIVO = "La cuenta destino dejo de estar verificada con la orden en vuelo";
    CU28AnularOrden anulacionCU;

    @BeforeEach
    void armarAnulacion() {
        anulacionCU = conStepUp(stepUpEnConvivencia);
    }

    CU28AnularOrden conStepUp(ExigenciaDeStepUp stepUp) {
        // Estas ordenes ya recibieron un fallo del proveedor (sin intento abierto): se anulan sin preguntarle.
        return FabricaDeAnulacion.con(new Datos(dsl), stepUp, FabricaDeAnulacion.PROVEEDOR_QUE_NO_SE_LLAMA);
    }

    String estadoDe(UUID ordenId) {
        return dslFixtura
                .fetchValue("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenId)
                .toString();
    }

    /**
     * Una orden RETENIDA sin pago informado: la cuenta dejo de estar apta y el proveedor contesto un fallo CONOCIDO
     * ({@code CUENTA_INACTIVA}, de las semillas). R10-23: un TIMEOUT es desenlace desconocido (la orden llego al
     * proveedor) y lleva a ANULACION_PENDIENTE; eso lo prueban {@code CU28AnulacionProveedorTest} y
     * {@code CU28AnulacionTimeoutTest}.
     */
    SalidaOrden retenida(Caso c, String clave, boolean conPagoInformado) {
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, clave), tesoreria));
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario
                   SET estado_verificacion = 'PENDIENTE', verificada_en = NULL
                 WHERE id = ?""",
                c.cuentaId());
        var respuesta = conPagoInformado
                ? new EntradaRespuesta(o.ordenId(), arranco(), true, "REF-" + clave, null, "OK")
                : new EntradaRespuesta(o.ordenId(), arranco(), false, null, "CUENTA_INACTIVA", "Cuenta inactiva");
        transaccion.execute(t -> desembolsoCU.anotarRespuesta(respuesta, tesoreria));
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        return o;
    }

    CU28AnularOrden.Salida anular(UUID ordenId, String motivo, ContextoSesion quien) {
        return transaccion.execute(t -> anulacionCU.anular(ordenId, motivo, null, quien));
    }

    void rechaza(Runnable acto, String codigo) {
        assertThatThrownBy(acto::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    @Test
    @DisplayName("Dada una orden RETENIDA sin pago informado · Cuando la anula quien cobra la entrega · Entonces se"
            + " rechaza con AP-CU28-26 y la orden sigue RETENIDA")
    void quienCobraNoAnula() {
        Caso c = caso(true, true);
        SalidaOrden o = retenida(c, "anula-suya", false);
        UUID cobra = (UUID) dslFixtura.fetchValue("SELECT entregas.fn_ent_usuario_beneficiario(?)", c.entregaId());
        ContextoSesion suya = new ContextoSesion(cobra, tesoreria.rol(), tesoreria.traza(), tesoreria.dispositivo());

        rechaza(() -> anular(o.ordenId(), MOTIVO, suya), "AP-CU28-26");

        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        // La base tambien, sea quien sea el que escribe.
        assertThat(rechazaLaBase(
                        """
                        UPDATE entregas.orden_desembolso
                           SET estado = 'CANCELADA', anulada_por = '%s', anulada_en = now(), motivo_anulacion = '%s'
                         WHERE id = '%s'"""
                                .formatted(cobra, MOTIVO, o.ordenId())))
                .contains("R-DES-07");
    }

    @Test
    @DisplayName("Dada una orden RETENIDA sin pago informado · Cuando otro operador, distinto de quien la emitió, la"
            + " anula con su segundo factor · Entonces la orden queda CANCELADA y su incidencia resuelta · Y la entrega"
            + " vuelve a admitir una orden hacia una cuenta apta")
    void anulaYLibera() {
        Caso c = caso(true, true);
        SalidaOrden o = retenida(c, "anula-ok", false);
        ContextoSesion otro = deOperador();

        var salida = anular(o.ordenId(), MOTIVO, otro);

        assertThat(salida.estado()).isEqualTo("CANCELADA");
        assertThat(salida.esNueva()).isTrue();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.orden_desembolso
                         WHERE id = ? AND anulada_por = ? AND motivo_anulacion = ? AND anulada_en IS NOT NULL""",
                        o.ordenId(),
                        otro.usuarioId(),
                        MOTIVO))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.incidencia_entrega
                         WHERE entrega_id = ? AND tipo = 'CUENTA_DESTINO_NO_VERIFICADA' AND estado = 'RESUELTA'""",
                        c.entregaId()))
                .isEqualTo(1);

        // La misma anulacion otra vez: idempotente por estado, no cambia nada.
        var otraVez = anular(o.ordenId(), MOTIVO, otro);
        assertThat(otraVez.esNueva()).isFalse();
        assertThat(otraVez.estado()).isEqualTo("CANCELADA");

        // La entrega quedo libre: con la cuenta de nuevo apta, se emite otra orden.
        fixtura.verificadaPorElVerificador(c.cuentaId());
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour'
                 WHERE id = ?""",
                c.cuentaId());
        SalidaOrden nueva = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "anula-ok-2"), tesoreria));
        assertThat(nueva.esNueva()).isTrue();
        assertThat(estadoDe(nueva.ordenId())).isEqualTo("ENVIADA_A_PROVEEDOR");
    }

    @Test
    @DisplayName("rechaza · R10-18: quien emitio la orden no la anula (AP-CU28-17), y la base tampoco lo deja")
    void cuatroOjos() {
        Caso c = caso(true, true);
        SalidaOrden o = retenida(c, "anula-mismo", false);

        rechaza(() -> anular(o.ordenId(), MOTIVO, tesoreria), "AP-CU28-17");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        UPDATE entregas.orden_desembolso
                           SET estado = 'CANCELADA', anulada_por = ?, anulada_en = now(), motivo_anulacion = 'x'
                         WHERE id = ?""",
                        tesoreria.usuarioId(),
                        o.ordenId()))
                .hasMessageContaining("R-SEG-04");
    }

    @Test
    @DisplayName("rechaza · R10-18: una RETENIDA con pago informado por el proveedor no se anula (AP-CU28-16)")
    void conPagoInformado() {
        Caso c = caso(true, true);
        SalidaOrden o = retenida(c, "anula-pagada", true);

        rechaza(() -> anular(o.ordenId(), MOTIVO, deOperador()), "AP-CU28-16");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName("rechaza · R10-18: solo se anula una RETENIDA (AP-CU28-15), tambien en la base (R-DES-07)")
    void soloRetenida() {
        Caso c = caso(true, true);
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "anula-viva"), tesoreria));

        rechaza(() -> anular(o.ordenId(), MOTIVO, deOperador()), "AP-CU28-15");
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        UPDATE entregas.orden_desembolso
                           SET estado = 'CANCELADA', anulada_por = ?, anulada_en = now(), motivo_anulacion = 'x'
                         WHERE id = ?""",
                        UUID.randomUUID(),
                        o.ordenId()))
                .hasMessageContaining("R-DES-07");
        assertThat(estadoDe(o.ordenId())).isEqualTo("ENVIADA_A_PROVEEDOR");
    }

    @Test
    @DisplayName("rechaza · R10-18: participante (AP-CU28-14), motivo corto (AP-CU28-18) y orden inexistente"
            + " (AP-CU28-05) no anulan nada")
    void negativos() {
        Caso c = caso(true, true);
        SalidaOrden o = retenida(c, "anula-neg", false);

        rechaza(() -> anular(o.ordenId(), MOTIVO, c.ctx()), "AP-CU28-14");
        rechaza(() -> anular(o.ordenId(), "corto", deOperador()), "AP-CU28-18");
        assertThatThrownBy(() -> anular(UUID.randomUUID(), MOTIVO, deOperador()))
                .isInstanceOf(CU28AnularOrden.OrdenNoEncontrada.class);
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName("rechaza · R10-18: pasado el corte, anular sin segundo factor es AP-CU28-19 y con uno invalido"
            + " AP-CU28-20")
    void stepUpExigido() {
        Caso c = caso(true, true);
        SalidaOrden o = retenida(c, "anula-mfa", false);
        anulacionCU = conStepUp(new ExigenciaDeStepUp(
                (actor, evidencia, atadura) -> java.util.Optional.empty(),
                new EvidenciaStepUpRepositorio(),
                "2000-01-01T00:00:00Z"));

        rechaza(() -> anular(o.ordenId(), MOTIVO, deOperador()), "AP-CU28-19");
        ContextoSesion otro = deOperador();
        rechaza(
                () -> transaccion.execute(t -> anulacionCU.anular(o.ordenId(), MOTIVO, "no-es-un-jwt", otro)),
                "AP-CU28-20");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName("rechaza · R10-18: un pago que el proveedor informa tarde sobre una orden CANCELADA no se acredita y"
            + " abre una incidencia CRITICA")
    void pagoTardioSobreCancelada() {
        Caso c = caso(true, true);
        SalidaOrden o = retenida(c, "anula-tarde", false);
        anular(o.ordenId(), MOTIVO, deOperador());

        var r = transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(o.ordenId(), arranco(), true, "REF-TARDE", null, "OK"), tesoreria));

        assertThat(r.estado()).isEqualTo("CANCELADA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("CANCELADA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.evento_dominio
                         WHERE tipo = 'entregas.desembolso_acreditado' AND payload->>'entregaId' = ?""",
                        c.entregaId().toString()))
                .isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.incidencia_entrega
                         WHERE entrega_id = ? AND tipo = 'CUENTA_DESTINO_NO_VERIFICADA' AND severidad = 'CRITICA'
                           AND estado = 'ABIERTA'""",
                        c.entregaId()))
                .isEqualTo(1);
    }
}
