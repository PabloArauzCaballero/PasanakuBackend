package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** B-20 (EJEC10) · step-up de EMITIR la orden de desembolso (AP-CU28-10/11), tres niveles, rol real. Ver {@link BaseDeStepUp}. */
class CU28StepUpTest extends BaseDeStepUp {
    // ---- emitir ---------------------------------------------------------------------------

    private Fondeada autorizada(ContextoSesion riesgos) {
        Fondeada f = fondeada();
        comoServicio(() -> autorizarCU.autorizar(
                f.entregaId(),
                emisor.correcta(riesgos.usuarioId(), EmisorDeEvidenciaDeOperador.autorizar(f.entregaId())),
                riesgos));
        return f;
    }

    private EntradaOrden orden(Fondeada f, String clave, String evidencia) {
        return new EntradaOrden(f.entregaId(), f.proveedorId(), f.cuentaId(), "Turno 1", clave, false, evidencia);
    }

    private int ordenes(UUID entregaId) {
        return contar("SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaId);
    }

    @Test
    @DisplayName(
            "Dada una entrega autorizada · Cuando Tesorería emite la orden con su segundo factor · Entonces nace la orden y ese segundo factor queda usado")
    void emiteConEvidencia() {
        Fondeada f = autorizada(operador());
        ContextoSesion tesoreria = operador();

        var salida = comoServicio(() -> emitirCU.emitir(
                orden(
                        f,
                        "su-1",
                        emisor.correcta(tesoreria.usuarioId(), EmisorDeEvidenciaDeOperador.emitir(f.entregaId()))),
                tesoreria));

        assertThat(salida.esNueva()).isTrue();
        assertThat(contar(
                        "SELECT count(*) FROM entregas.evidencia_step_up_entrega WHERE entrega_id = ? AND acto = 'EMITIR_DESEMBOLSO'",
                        f.entregaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una entrega autorizada y vencida la convivencia del segundo factor · Cuando Tesorería emite la orden sin segundo factor o con el de otra persona · Entonces se rechaza con AP-CU28-10 o AP-CU28-11 y no nace ninguna orden")
    void emitirSinOInvalida() {
        Fondeada f = autorizada(operador());
        ContextoSesion tesoreria = operador();

        assertThatThrownBy(() -> comoServicio(() -> emitirCU.emitir(orden(f, "su-2", null), tesoreria)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU28-10"));
        assertThatThrownBy(() -> comoServicio(() -> emitirCU.emitir(
                        orden(f, "su-3", emisor.deOtro(EmisorDeEvidenciaDeOperador.emitir(f.entregaId()))), tesoreria)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU28-11"));
        assertThat(ordenes(f.entregaId())).isZero();
    }

    @Test
    @DisplayName(
            "rls · LIMITE · reintento con la MISMA clave sin evidencia nueva: devuelve la orden, no pide otra firma")
    void reintentoIdempotenteNoPideOtraFirma() {
        Fondeada f = autorizada(operador());
        ContextoSesion tesoreria = operador();
        var primera = comoServicio(() -> emitirCU.emitir(
                orden(
                        f,
                        "su-4",
                        emisor.correcta(tesoreria.usuarioId(), EmisorDeEvidenciaDeOperador.emitir(f.entregaId()))),
                tesoreria));

        var segunda = comoServicio(() -> emitirCU.emitir(orden(f, "su-4", null), tesoreria));

        assertThat(segunda.ordenId()).isEqualTo(primera.ordenId());
        assertThat(segunda.esNueva()).isFalse();
        assertThat(ordenes(f.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una entrega autorizada por una persona · Cuando esa misma persona intenta emitir la orden con su segundo factor · Entonces se rechaza con AP-CU22-04 y su segundo factor no se gasta")
    void segregacionAntesQueStepUp() {
        ContextoSesion riesgos = operador();
        Fondeada f = autorizada(riesgos);

        assertThatThrownBy(() -> comoServicio(() -> emitirCU.emitir(
                        orden(
                                f,
                                "su-5",
                                emisor.correcta(
                                        riesgos.usuarioId(), EmisorDeEvidenciaDeOperador.emitir(f.entregaId()))),
                        riesgos)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU22-04"));
        assertThat(ordenes(f.entregaId())).isZero();
        assertThat(contar(
                        "SELECT count(*) FROM entregas.evidencia_step_up_entrega WHERE entrega_id = ? AND acto = 'EMITIR_DESEMBOLSO'",
                        f.entregaId()))
                .isZero();
    }
}
