package bo.aportaya.grupos.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;

/**
 * Un servicio que decide si la persona entra (garantia, identidad) no contesto. No entra, y no se le atribuye lo que nadie
 * confirmo: ni una restriccion, ni una verificacion que falta, ni un enlace vencido. Es un 503 que se puede reintentar.
 */
public final class AdmisionSinConfirmar {

    private static final int REINTENTAR_EN = 60;

    private AdmisionSinConfirmar() {}

    public static ServicioNoDisponible alEntrar() {
        return new ServicioNoDisponible(
                CodigoError.de(68, 21),
                "Ahora no podemos comprobar si podés entrar. No se hizo ningún cambio: probá de nuevo en unos minutos.",
                REINTENTAR_EN);
    }

    public static ServicioNoDisponible alCrear() {
        return new ServicioNoDisponible(
                CodigoError.de(20, 10),
                "Ahora no podemos comprobar tu verificación. No se creó ningún grupo: probá de nuevo en unos minutos.",
                REINTENTAR_EN);
    }
}
