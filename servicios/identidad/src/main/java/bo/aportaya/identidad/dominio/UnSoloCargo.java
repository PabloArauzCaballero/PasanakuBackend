package bo.aportaya.identidad.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * Decision del duenio (2026-12-30): en produccion una cuenta del personal tiene un solo cargo. Cargo es todo rol que se le
 * puede dar al personal ({@link RolesParaPersonalInterno#admite}); el de participante, organizador o anunciante no cuenta.
 * A quien ya tiene dos no se le quita nada: solo no se le suma otro.
 */
public final class UnSoloCargo {

    /** AP-CU08-25. */
    public static final CodigoError YA_TIENE_CARGO = CodigoError.de(8, 25);

    private UnSoloCargo() {}

    public static ErrorDeNegocio rechazo() {
        return new ErrorDeNegocio(
                YA_TIENE_CARGO, "Esa cuenta ya tiene un cargo. Primero hay que quitarle el que tiene.");
    }
}
