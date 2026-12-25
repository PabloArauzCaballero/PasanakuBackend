package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU197InvitacionDeOperador;
import bo.aportaya.identidad.web.generado.modelo.EstadoDeInvitacionDeOperador;

/** CU-197 · Del estado del caso de uso al contrato. */
final class InvitacionDeOperadorMapeo {

    private InvitacionDeOperadorMapeo() {}

    static EstadoDeInvitacionDeOperador aSalida(CU197InvitacionDeOperador.Estado estado) {
        var salida = new EstadoDeInvitacionDeOperador();
        salida.setEstado(EstadoDeInvitacionDeOperador.EstadoEnum.fromValue(
                estado.situacion().name()));
        salida.setPuedeReenviar(estado.puedeReenviar());
        salida.setReenviarDesde(estado.desde());
        estado.ultima().ifPresent(ultima -> {
            salida.setDestinoEnmascarado(ultima.destinoEnmascarado());
            salida.setEmitidaEn(ultima.emitidaEn());
            salida.setEnviadaEn(ultima.enviadaEn());
            salida.setVenceEn(ultima.venceEn());
        });
        return salida;
    }
}
