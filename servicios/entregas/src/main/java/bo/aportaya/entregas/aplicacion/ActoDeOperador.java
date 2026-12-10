package bo.aportaya.entregas.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * H9 (REV-13 M1) · las firmas que liberan el pozo —autorizar y emitir— son actos de OPERADOR: la sesion tiene que ser
 * del personal ({@code BACKOFFICE}, el rol que identidad pone en el token de un operador). Se comprueba en el servicio
 * ANTES de tocar la base: un participante que consiguiera una evidencia ADMIN valida recibia un 500 de la politica de
 * fila; ahora recibe 403 con su codigo. El permiso fino (ENTREGA_AUTORIZAR / ENTREGA_EJECUTAR) lo exige la pagina.
 */
public final class ActoDeOperador {

    /** El rol del token de una sesion de operador ({@code SesionesController.ROL_DE_OPERADOR} de identidad). */
    static final String ROL_DE_OPERADOR = "BACKOFFICE";

    private ActoDeOperador() {}

    static void exigir(ContextoSesion ctx, CodigoError codigo) {
        // H3.S2.M1: la entrega automatica autoriza y emite como PROCESO del sistema, sin una persona que firme.
        if (ctx != null && ctx.esSistema()) {
            return;
        }
        if (ctx == null || !ROL_DE_OPERADOR.equals(ctx.rol())) {
            throw new SoloOperador(codigo);
        }
    }

    /** 403: la sesion no es de operador. AP-CU22-22 (autorizar) · AP-CU28-14 (emitir). */
    public static class SoloOperador extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public SoloOperador(CodigoError codigo) {
            super(codigo, "Esta firma es de un operador: tu sesion no puede autorizar ni emitir pagos.");
        }
    }
}
