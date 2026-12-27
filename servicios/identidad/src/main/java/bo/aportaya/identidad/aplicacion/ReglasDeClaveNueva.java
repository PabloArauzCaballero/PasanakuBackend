package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.PoliticaDeClave;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.jooq.DSLContext;

/** Las reglas de la clave nueva al completar una invitacion (CU-09) y el motivo del corte de sesiones (R-SEG-11). */
final class ReglasDeClaveNueva {

    private final PoliticaDeClave politica;
    private final CredencialRepositorio credenciales;
    private final HasheadorDeCredencial hasheador;

    ReglasDeClaveNueva(PoliticaDeClave politica, CredencialRepositorio credenciales, HasheadorDeCredencial hasheador) {
        this.politica = politica;
        this.credenciales = credenciales;
        this.hasheador = hasheador;
    }

    ErrorDeNegocio evaluar(DSLContext dsl, UUID usuario, String claveNueva) {
        if (claveNueva == null || claveNueva.isBlank()) {
            return new ErrorDeNegocio(CodigoError.de(9, 2), "Elegi una clave.");
        }
        return politica.evaluar(
                        claveNueva.toCharArray(),
                        credenciales.historialDe(dsl, usuario),
                        hasheador::coincide,
                        credenciales.telefonoDe(dsl, usuario).orElse(null),
                        null)
                .map(motivo -> switch (motivo) {
                    case DEMASIADO_CORTA -> new ErrorDeNegocio(CodigoError.de(9, 2), "Esa clave es demasiado corta.");
                    case DERIVADA_DE_DATOS_PERSONALES ->
                        new ErrorDeNegocio(
                                CodigoError.de(9, 2), "No uses tu telefono ni tu documento dentro de la clave.");
                    case REUTILIZADA ->
                        new ErrorDeNegocio(CodigoError.de(9, 3), "Ya usaste esa clave antes. Elegi una nueva.");
                })
                .orElseGet(() -> credenciales
                        .vigenteDe(dsl, usuario)
                        .filter(hash -> hasheador.coincide(claveNueva.toCharArray(), hash))
                        .map(hash ->
                                new ErrorDeNegocio(CodigoError.de(9, 3), "Ya usaste esa clave antes. Elegi una nueva."))
                        .orElse(null));
    }

    static String motivoDelCorte(AlcanceDeCuenta alcance) {
        return switch (alcance) {
            case ALTA -> "R-SEG-11: primer acceso del operador";
            case CLAVE -> "R-SEG-11: credencial de operador restablecida";
            case FACTOR -> "R-SEG-11: factor de operador reinscrito";
            case ENROLAR -> "R-SEG-11: primer autenticador del operador";
        };
    }
}
