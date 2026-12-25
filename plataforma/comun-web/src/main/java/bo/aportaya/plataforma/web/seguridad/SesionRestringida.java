package bo.aportaya.plataforma.web.seguridad;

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
}
