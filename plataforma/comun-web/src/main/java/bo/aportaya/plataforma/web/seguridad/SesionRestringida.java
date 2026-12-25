package bo.aportaya.plataforma.web.seguridad;

import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.security.access.AccessDeniedException;

/**
 * La cuenta esta suspendida (CU-134, D-6) y la operacion no es de las que se le dejan: {@code 403 AP-SEG-02}, distinto de una falta
 * de permiso para que la app pueda llevar a la persona a su medida.
 *
 * <p>Sale SOLO de una sesion restringida. Un congelamiento de la billetera por autoridad o por Cumplimiento no restringe la sesion:
 * nunca llega aca, y el mensaje tampoco dice el motivo de la suspension.
 */
public class SesionRestringida extends AccessDeniedException {

    public static final String CODIGO = "AP-SEG-02";

    public static final String MENSAJE =
            "Tu cuenta está suspendida. Por ahora podés ver tu suspensión, pagar tu cuota y hacer un reclamo.";

    private static final long serialVersionUID = 1L;

    public SesionRestringida(String detalle) {
        super(detalle);
    }

    /** Lo que se le contesta a quien no puede pasar: con la cuenta suspendida se le dice, y si no, el 403 de siempre. */
    public static ErrorApi errorDe(AccessDeniedException e) {
        boolean suspendida = e instanceof SesionRestringida;
        String codigo = suspendida ? CODIGO : "AP-SEG-01";
        String mensaje = suspendida ? MENSAJE : "No tenes acceso a este recurso.";
        return ErrorApi.de(codigo, mensaje, Traza.actual());
    }
}
