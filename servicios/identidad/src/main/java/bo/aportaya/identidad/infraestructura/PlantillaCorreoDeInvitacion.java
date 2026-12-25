package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import java.time.Duration;

/**
 * El correo del enlace de un solo uso del operador (P-1, P-4).
 *
 * <p>El enlace lo arma el servidor con caracteres seguros (base64 de URL); aun asi se escapa antes de
 * ponerlo en el HTML. El texto dice que hacer y que NO hacer: nadie del equipo pide este enlace.
 */
public final class PlantillaCorreoDeInvitacion {

    private PlantillaCorreoDeInvitacion() {}

    public static String asunto(AlcanceDeCuenta alcance) {
        return switch (alcance) {
            case ALTA -> "Tu invitacion al backoffice de AportaYa";
            case CLAVE -> "Restablece tu clave del backoffice de AportaYa";
            case FACTOR -> "Reinscribe tu autenticador del backoffice de AportaYa";
            case ENROLAR -> throw noViajaPorCorreo();
        };
    }

    /** MKT Ola 2 (CU-145, R0-H4): el asunto del usuario de un socio; no menciona el backoffice interno. */
    public static String asuntoDeSocio() {
        return "Tu acceso al portal de socios de AportaYa";
    }

    /** MKT Ola 2 (CU-145, R0-H4): el correo del usuario de un socio, con el mismo cuerpo seguro que el del operador. */
    public static String htmlDeSocio(String enlace, Duration vigencia) {
        return cuerpo(
                enlace,
                asuntoDeSocio(),
                "Tu empresa te dio acceso al portal de socios. Elige tu clave y enrola tu aplicacion autenticadora"
                        + " para entrar por primera vez.",
                vigencia);
    }

    /** E7 (CU-145): para quien ya tenia acceso. No lleva credencial ni vence nada. */
    public static String asuntoDeAviso() {
        return "Te sumaron a otro negocio en AportaYa";
    }

    public static String htmlDeAviso(String urlDelPortal) {
        return cuerpo(
                urlDelPortal,
                asuntoDeAviso(),
                "Un negocio te dio acceso en el portal de socios. Entra con tu clave y tu segundo factor de siempre y"
                        + " elige el negocio al ingresar.",
                "Tu clave y tu segundo factor no cambiaron.");
    }

    public static String html(String enlace, AlcanceDeCuenta alcance, Duration vigencia) {
        String instruccion =
                switch (alcance) {
                    case ALTA -> "Elige tu clave y enrola tu aplicacion autenticadora para entrar por primera vez.";
                    case CLAVE -> "Una persona de seguridad aprobo tu pedido. Elige tu clave nueva.";
                    case FACTOR ->
                        "Una persona de seguridad aprobo tu pedido. Vas a necesitar tu clave actual para"
                                + " enrolar tu aplicacion autenticadora nueva.";
                    case ENROLAR -> throw noViajaPorCorreo();
                };
        return cuerpo(enlace, asunto(alcance), instruccion, vigencia);
    }

    /** CU-194: ese permiso se entrega en la respuesta del ingreso; mandarlo por correo seria otro camino de entrada. */
    private static IllegalArgumentException noViajaPorCorreo() {
        return new IllegalArgumentException("El permiso de enrolamiento no se manda por correo");
    }

    private static String cuerpo(String enlace, String asunto, String instruccion, Duration vigencia) {
        long horas = Math.max(1, vigencia.toHours());
        return cuerpo(enlace, asunto, instruccion, "El enlace sirve una sola vez y vence en " + horas + " horas.");
    }

    private static String cuerpo(String enlace, String asunto, String instruccion, String nota) {
        String destino = escapar(enlace);
        return """
                <!doctype html>
                <html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width"></head>
                <body style="margin:0;background:#eef6f3;font-family:Arial,sans-serif;color:#173b35">
                  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="padding:34px 12px">
                    <tr><td align="center">
                      <table role="presentation" width="520" cellspacing="0" cellpadding="0" style="width:520px;max-width:100%;background:#ffffff;border-radius:24px">
                        <tr><td style="padding:34px 30px 8px;text-align:center">
                          <h1 style="margin:0 0 12px;font-size:26px;line-height:1.2;color:#123c35">{{ASUNTO}}</h1>
                          <p style="margin:0;color:#5d746f;font-size:16px;line-height:1.6">{{INSTRUCCION}}</p>
                        </td></tr>
                        <tr><td align="center" style="padding:22px 30px">
                          <a href="{{ENLACE}}" style="display:inline-block;padding:14px 26px;border-radius:12px;background:#08745e;color:#ffffff;font-size:16px;font-weight:700;text-decoration:none">Continuar</a>
                        </td></tr>
                        <tr><td style="padding:6px 30px 30px">
                          <div style="padding:16px 18px;border-radius:14px;background:#f5f9f8;border:1px solid #e4eeeb;color:#5d746f;font-size:14px;line-height:1.55">
                            <strong style="color:#173b35">{{NOTA}}</strong><br>
                            Nadie de AportaYa te va a pedir este enlace ni tu clave por llamada, chat ni mensaje. Si no esperabas este correo, ignoralo y avisa a seguridad.
                          </div>
                        </td></tr>
                      </table>
                    </td></tr>
                  </table>
                </body></html>
                """
                .replace("{{ASUNTO}}", escapar(asunto))
                .replace("{{INSTRUCCION}}", escapar(instruccion))
                .replace("{{ENLACE}}", destino)
                .replace("{{NOTA}}", escapar(nota));
    }

    static String escapar(String texto) {
        return texto.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
