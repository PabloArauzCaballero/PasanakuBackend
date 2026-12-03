package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.EmisorDeEvidenciaDeOperador.Firma;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-03 (REV-10) · la evidencia step-up sirve para UN acto, de UN servicio, sobre UNA entrega y UN monto (contrato
 * v2), con el ROL REAL y la validacion de produccion. Antes, una evidencia ADMIN con la audiencia de nucleo autorizaba
 * cualquier entrega por cualquier monto aca, aprobaba un retiro en nucleo y un acto en identidad. Doble declarado: solo
 * quien firma ({@link EmisorDeEvidenciaDeOperador} en lugar de identidad, que todavia emite v1).
 */
class CU22StepUpAtaduraTest extends BaseDeStepUp {

    @Test
    @DisplayName(
            "rls · INVALIDO · la evidencia pedida para la entrega A no autoriza la entrega B: AP-CU22-14, nada se gasta")
    void otraEntrega() {
        Fondeada a = fondeada();
        Fondeada b = fondeada();
        ContextoSesion riesgos = operador();

        autorizarFalla(
                b,
                riesgos,
                emisor.correcta(riesgos.usuarioId(), EmisorDeEvidenciaDeOperador.autorizar(a.entregaId())),
                "AP-CU22-14");
    }

    @Test
    @DisplayName("rls · INVALIDO · confirmada por otro monto o en otra moneda: AP-CU22-14")
    void otroMonto() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        autorizarFalla(
                f,
                riesgos,
                emisor.correcta(riesgos.usuarioId(), new Firma("AUTORIZAR_ENTREGA", f.entregaId(), "60.00", "BOB")),
                "AP-CU22-14");
        autorizarFalla(
                f,
                riesgos,
                emisor.correcta(riesgos.usuarioId(), new Firma("AUTORIZAR_ENTREGA", f.entregaId(), "6000.00", "USD")),
                "AP-CU22-14");
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · una evidencia v1 (sin acto, entrega ni monto) o con la audiencia de nucleo: AP-CU22-14")
    void sinAtaduraUOtroServicio() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        autorizarFalla(f, riesgos, emisor.sinAtadura(riesgos.usuarioId()), "AP-CU22-14");
        autorizarFalla(
                f,
                riesgos,
                emisor.otraAudiencia(riesgos.usuarioId(), EmisorDeEvidenciaDeOperador.autorizar(f.entregaId())),
                "AP-CU22-14");
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · la evidencia de AUTORIZAR no emite la orden de la misma entrega: AP-CU28-11 y ninguna orden")
    void otroActo() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        comoServicio(() -> autorizarCU.autorizar(
                f.entregaId(),
                emisor.correcta(riesgos.usuarioId(), EmisorDeEvidenciaDeOperador.autorizar(f.entregaId())),
                riesgos));
        ContextoSesion tesoreria = operador();
        String deAutorizar =
                emisor.correcta(tesoreria.usuarioId(), EmisorDeEvidenciaDeOperador.autorizar(f.entregaId()));

        assertThatThrownBy(() -> comoServicio(() -> emitirCU.emitir(
                        new EntradaOrden(
                                f.entregaId(), f.proveedorId(), f.cuentaId(), "Turno 1", "at-1", false, deAutorizar),
                        tesoreria)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU28-11"));
        assertThat(contar("SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id = ?", f.entregaId()))
                .isZero();
    }
}
