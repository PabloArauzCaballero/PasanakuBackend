package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * H10 (EJEC10, mismo defecto que REV-13 M1 en entregas) · la segunda firma de un retiro —aprobar o rechazar— es un
 * acto de OPERADOR: la sesion tiene que ser del personal ({@code BACKOFFICE}, el rol que identidad pone en el token de un
 * operador). Se comprueba en el servicio ANTES de la base: un participante con el permiso o con una evidencia ADMIN
 * valida recibia «esa orden no existe» de la politica de fila; ahora recibe 403 AP-CU11-17. El permiso fino
 * (RETIRO_APROBAR) lo exige la pagina.
 */
public final class ActoDeOperador {

    static final String ROL_DE_OPERADOR = "BACKOFFICE";

    private ActoDeOperador() {}

    static void exigir(ContextoSesion ctx) {
        if (ctx == null || !ROL_DE_OPERADOR.equals(ctx.rol())) {
            throw new SoloOperador();
        }
    }

    /** AP-CU11-17 · 403: la sesion no es de operador. */
    public static class SoloOperador extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public SoloOperador() {
            super(
                    CodigoError.de(11, 17),
                    "Esta firma es de un operador: tu sesion no puede aprobar ni rechazar retiros.");
        }
    }
}
