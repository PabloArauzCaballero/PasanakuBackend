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
        comoServicio(() -> autorizarCU.autorizar(f.entregaId(), emisor.correcta(riesgos.usuarioId()), riesgos));
        return f;
    }

    private EntradaOrden orden(Fondeada f, String clave, String evidencia) {
        return new EntradaOrden(f.entregaId(), f.proveedorId(), f.cuentaId(), "Turno 1", clave, false, evidencia);
    }

    private int ordenes(UUID entregaId) {
        return contar("SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaId);
    }

    @Test
    @DisplayName("rls · CORRECTO · emitir con evidencia de Tesoreria: orden y jti consumido como EMITIR_DESEMBOLSO")
    void emiteConEvidencia() {
        Fondeada f = autorizada(operador());
        ContextoSesion tesoreria = operador();

        var salida = comoServicio(
                () -> emitirCU.emitir(orden(f, "su-1", emisor.correcta(tesoreria.usuarioId())), tesoreria));

        assertThat(salida.esNueva()).isTrue();
        assertThat(contar(
                        "SELECT count(*) FROM entregas.evidencia_step_up_entrega WHERE entrega_id = ? AND acto = 'EMITIR_DESEMBOLSO'",
                        f.entregaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rls · INVALIDO · emitir sin evidencia: AP-CU28-10 y ninguna orden; con una de otro: AP-CU28-11")
    void emitirSinOInvalida() {
        Fondeada f = autorizada(operador());
        ContextoSesion tesoreria = operador();

        assertThatThrownBy(() -> comoServicio(() -> emitirCU.emitir(orden(f, "su-2", null), tesoreria)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU28-10"));
        assertThatThrownBy(() -> comoServicio(() -> emitirCU.emitir(orden(f, "su-3", emisor.deOtro()), tesoreria)))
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
        var primera = comoServicio(
                () -> emitirCU.emitir(orden(f, "su-4", emisor.correcta(tesoreria.usuarioId())), tesoreria));

        var segunda = comoServicio(() -> emitirCU.emitir(orden(f, "su-4", null), tesoreria));

        assertThat(segunda.ordenId()).isEqualTo(primera.ordenId());
        assertThat(segunda.esNueva()).isFalse();
        assertThat(ordenes(f.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · quien autorizo no emite aunque traiga evidencia valida: AP-CU22-04 y la evidencia no se gasta")
    void segregacionAntesQueStepUp() {
        ContextoSesion riesgos = operador();
        Fondeada f = autorizada(riesgos);

        assertThatThrownBy(() -> comoServicio(
                        () -> emitirCU.emitir(orden(f, "su-5", emisor.correcta(riesgos.usuarioId())), riesgos)))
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
