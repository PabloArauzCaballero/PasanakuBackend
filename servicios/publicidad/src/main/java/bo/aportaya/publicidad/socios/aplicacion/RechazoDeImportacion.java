package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;

/** CU-144 · por que no se lee o no se confirma una importacion. Parte de {@link CU144CargarCatalogo}, separada por tamano. */
final class RechazoDeImportacion {

    private RechazoDeImportacion() {}

    static ErrorDeNegocio ilegible(String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(144, 1), mensaje);
    }

    static ErrorDeSocio noConfirmable(String estado) {
        return "CON_ERRORES".equals(estado)
                ? ErrorDeSocio.conflicto(
                        "AP-CU144-02", "La importacion tiene errores: corregi la planilla y volve a subirla.")
                : cerrada();
    }

    static ErrorDeSocio cerrada() {
        return ErrorDeSocio.conflicto("AP-CU144-03", "La importacion ya esta cerrada.");
    }
}
