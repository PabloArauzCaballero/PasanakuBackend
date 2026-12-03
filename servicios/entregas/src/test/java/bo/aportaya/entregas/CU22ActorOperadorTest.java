package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H9 (REV-13 M1) · un PARTICIPANTE que consiguio una evidencia ADMIN v2 valida no firma actos de operador: la sesion
 * tiene que ser de operador ({@code BACKOFFICE}, el rol que identidad emite para el personal) y se comprueba en el
 * servicio ANTES de la base. Antes lo frenaba solo la politica de fila y respondia 500. Rol real {@code svc_entregas}.
 */
class CU22ActorOperadorTest extends BaseDeStepUp {

    private static ContextoSesion participante() {
        return ContextoSesion.de(
                fixtura.usuario(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static void rechaza(Runnable acto, String codigo) {
        assertThatThrownBy(acto::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · un PARTICIPANTE con evidencia ADMIN v2 valida no autoriza: AP-CU22-22 y nada se gasta")
    void participanteNoAutoriza() {
        Fondeada f = fondeada();
        ContextoSesion p = participante();
        String evidencia = emisor.correcta(p.usuarioId(), EmisorDeEvidenciaDeOperador.autorizar(f.entregaId()));

        rechaza(() -> comoServicio(() -> autorizarCU.autorizar(f.entregaId(), evidencia, p)), "AP-CU22-22");
        assertThat(estadoDe(f.entregaId())).isEqualTo("PROGRAMADA");
        assertThat(consumos(f.entregaId())).isZero();
    }

    @Test
    @DisplayName("rls · INVALIDO · un PARTICIPANTE con evidencia ADMIN v2 valida no emite: AP-CU28-14 y ninguna orden")
    void participanteNoEmite() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        comoServicio(() -> autorizarCU.autorizar(
                f.entregaId(),
                emisor.correcta(riesgos.usuarioId(), EmisorDeEvidenciaDeOperador.autorizar(f.entregaId())),
                riesgos));
        ContextoSesion p = participante();
        String evidencia = emisor.correcta(p.usuarioId(), EmisorDeEvidenciaDeOperador.emitir(f.entregaId()));

        rechaza(
                () -> comoServicio(() -> emitirCU.emitir(
                        new EntradaOrden(
                                f.entregaId(), f.proveedorId(), f.cuentaId(), "Turno 1", "op-1", false, evidencia),
                        p)),
                "AP-CU28-14");
        assertThat(contar("SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id = ?", f.entregaId()))
                .isZero();
    }
}
