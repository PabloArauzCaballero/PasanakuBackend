package bo.aportaya.identidad.infraestructura;

import java.time.Duration;

/**
 * HTML autocontenido del OTP. La animacion tiene una presentacion estatica segura.
 *
 * <p>El mismo correo sirve para cosas distintas, y el texto tiene que decir cual:
 * confirmar el correo en el alta, entrar a la cuenta, o confirmar un acto con la sesion abierta. Un aviso de "confirma que este
 * correo te pertenece" que llega cuando nadie se esta registrando hace que la persona
 * lo ignore justo cuando alguien esta usando su contrasena.
 */
public final class PlantillaCorreoDeVerificacion {

    /** Para que se pide el codigo. Cambia el texto, nunca el formato. */
    public enum Motivo {
        VERIFICACION(
                "Tu codigo de verificacion de AportaYa",
                "Verificacion segura",
                "Una combinacion, tu cuenta",
                "Escribe estos seis digitos en AportaYa para confirmar que este correo te pertenece.",
                "Recibiste este correo porque se inicio un registro con esta direccion.<br>"
                        + "Si no fuiste tu, puedes ignorarlo con seguridad."),
        ACCESO(
                "Tu codigo para entrar a AportaYa",
                "Inicio de sesion",
                "Tu codigo para entrar",
                "Escribe estos seis digitos en AportaYa para terminar de iniciar sesion.",
                "Recibiste este correo porque alguien escribio la contrasena de tu cuenta.<br>"
                        + "Si no fuiste tu, cambia tu contrasena: sin este codigo nadie puede entrar."),
        CLAVE_OLVIDADA(
                "Tu codigo para elegir una clave nueva",
                "Recuperar tu cuenta",
                "Elegi una clave nueva",
                "Escribe estos ocho digitos en AportaYa para cambiar la clave de tu cuenta.",
                "Recibiste este correo porque alguien pidio cambiar la clave de tu cuenta.<br>"
                        + "Si no fuiste tu, no hagas nada: sin este codigo la clave no cambia."),
        CORREO_NUEVO(
                "Confirma tu correo para recuperar tu cuenta",
                "Recuperar tu cuenta",
                "Confirma este correo",
                "Escribe estos ocho digitos en AportaYa para seguir con el pedido de recuperar tu cuenta.",
                "Recibiste este correo porque alguien pidio recuperar una cuenta y puso esta direccion.<br>"
                        + "Si no fuiste tu, puedes ignorarlo con seguridad."),
        RETIRO("retirar plata", "Retiro de plata"),
        PAGO_QR("pagar con QR", "Pago con QR"),
        TRANSFERENCIA("transferir plata", "Transferencia de plata"),
        COMPRA("pagar una compra", "Pago de una compra"),
        CUENTA_DESTINO("cambiar la cuenta donde cobras", "Cuenta donde cobras"),
        CAMBIO_CUENTA("cambiar datos de tu cuenta", "Cambio en tu cuenta"),
        ADMIN("firmar una operacion del backoffice", "Firma de operador"),
        /** Un proposito nuevo sin texto propio: no miente diciendo que es para entrar. */
        CONFIRMACION("confirmar una operacion", "Confirmar una operacion");

        private final String asunto;
        private final String etiqueta;
        private final String titulo;
        private final String instruccion;
        private final String pie;

        /** Los de confirmar un acto con la sesion abierta: dicen cual, nunca a quien ni cuanto. */
        Motivo(String acto, String etiqueta) {
            this(
                    "Tu codigo para " + acto,
                    etiqueta,
                    "Tu codigo para " + acto,
                    "Escribe estos seis digitos en AportaYa solo si estas por " + acto + ".",
                    "Recibiste este correo porque desde tu cuenta se pidio " + acto + ".<br>"
                            + "Si no fuiste tu, no compartas el codigo y cambia tu contrasena: sin el no se hace nada.");
        }

        /** El del acto que pide {@code proposito}, tal como viaja en el contrato. */
        public static Motivo paraConfirmar(String proposito) {
            return switch (proposito) {
                case "RETIRO" -> RETIRO;
                case "PAGO_QR" -> PAGO_QR;
                case "TRANSFERENCIA" -> TRANSFERENCIA;
                case "COMPRA" -> COMPRA;
                case "CUENTA_DESTINO" -> CUENTA_DESTINO;
                case "CAMBIO_CUENTA" -> CAMBIO_CUENTA;
                case "ADMIN" -> ADMIN;
                default -> CONFIRMACION;
            };
        }

        Motivo(String asunto, String etiqueta, String titulo, String instruccion, String pie) {
            this.asunto = asunto;
            this.etiqueta = etiqueta;
            this.titulo = titulo;
            this.instruccion = instruccion;
            this.pie = pie;
        }
    }

    private static final int DIGITOS = 6;
    private static final int DIGITOS_DE_CLAVE_OLVIDADA = 8;

    private static final String CELDA =
            "<td class=\"digit\" style=\"width:48px;height:62px;background:#ffffff;border:1px solid #dce7e4;border-radius:14px;text-align:center;font:700 30px/62px Arial,sans-serif;color:#123c35;box-shadow:0 8px 24px rgba(18,60,53,.08);animation:flip .65s ease both;animation-delay:";

    /** Ocho digitos entran en un telefono de 360 puntos sin cortarse. */
    private static final String CELDA_ANGOSTA = CELDA.replace("class=\"digit\"", "class=\"digit-angosto\"")
            .replace("width:48px;height:62px", "width:32px;height:48px")
            .replace("font:700 30px/62px", "font:700 22px/48px")
            .replace("border-radius:14px", "border-radius:10px");

    private PlantillaCorreoDeVerificacion() {}

    public static String asunto() {
        return asunto(Motivo.VERIFICACION);
    }

    public static String asunto(Motivo motivo) {
        return motivo.asunto;
    }

    public static String html(String codigo, Duration vigencia) {
        return html(codigo, vigencia, Motivo.VERIFICACION);
    }

    public static String html(String codigo, Duration vigencia, Motivo motivo) {
        int largo =
                motivo == Motivo.CLAVE_OLVIDADA || motivo == Motivo.CORREO_NUEVO ? DIGITOS_DE_CLAVE_OLVIDADA : DIGITOS;
        if (codigo == null || !codigo.matches("\\d{" + largo + "}")) {
            throw new IllegalArgumentException("El codigo de correo debe tener " + largo + " digitos");
        }
        boolean angosto = largo > DIGITOS;
        StringBuilder digitos = new StringBuilder();
        for (int i = 0; i < codigo.length(); i++) {
            digitos.append(angosto ? CELDA_ANGOSTA : CELDA)
                    .append(i * 90)
                    .append("ms\">")
                    .append(codigo.charAt(i))
                    .append("</td>");
            if (i + 1 < codigo.length()) {
                digitos.append(angosto ? "<td style=\"width:4px\"></td>" : "<td style=\"width:8px\"></td>");
            }
        }
        long minutos = Math.max(1, vigencia.toMinutes());
        return """
                <!doctype html>
                <html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width">
                <style>
                @keyframes flip{0%{opacity:0;transform:translateY(-14px) rotateX(75deg)}60%{opacity:1;transform:translateY(3px) rotateX(0)}100%{transform:translateY(0)}}
                @keyframes orbit{to{transform:rotate(360deg)}}
                @media(max-width:520px){.card{width:92%!important}.digit{width:40px!important;height:56px!important;line-height:56px!important;font-size:25px!important}}
                </style></head>
                <body style="margin:0;background:#eef6f3;font-family:Arial,sans-serif;color:#173b35">
                  <div style="display:none;max-height:0;overflow:hidden">Tu codigo de AportaYa ya esta listo. Caduca pronto.</div>
                  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="background:linear-gradient(145deg,#e8f7f2,#f7fbfa);padding:34px 12px">
                    <tr><td align="center">
                      <table role="presentation" class="card" width="520" cellspacing="0" cellpadding="0" style="width:520px;max-width:100%;background:#ffffff;border-radius:28px;overflow:hidden;box-shadow:0 20px 55px rgba(18,60,53,.14)">
                        <tr><td style="height:9px;background:linear-gradient(90deg,#11a683,#65d4b8,#f6b94a)"></td></tr>
                        <tr><td style="padding:38px 34px 12px;text-align:center">
                          <div style="display:inline-block;padding:9px 14px;border-radius:999px;background:#e7f7f2;color:#08745e;font-size:12px;font-weight:700;letter-spacing:1.4px;text-transform:uppercase">{{ETIQUETA}}</div>
                          <h1 style="margin:22px 0 10px;font-size:30px;line-height:1.15;color:#123c35">{{TITULO}}</h1>
                          <p style="margin:0 auto;max-width:400px;color:#5d746f;font-size:16px;line-height:1.6">{{INSTRUCCION}}</p>
                        </td></tr>
                        <tr><td align="center" style="padding:24px 12px">
                          <table role="presentation" cellspacing="0" cellpadding="0"><tr>{{DIGITOS}}</tr></table>
                          <p style="margin:18px 0 0;color:#08745e;font-size:13px;font-weight:700">La combinacion cambia en cada solicitud</p>
                        </td></tr>
                        <tr><td style="padding:8px 34px 34px">
                          <div style="padding:18px 20px;border-radius:18px;background:#f5f9f8;border:1px solid #e4eeeb;color:#5d746f;font-size:14px;line-height:1.55">
                            <strong style="color:#173b35">Disponible durante {{MINUTOS}} minutos.</strong><br>
                            Nunca compartas este codigo. El equipo de AportaYa no te lo pedira por llamada, chat ni mensaje.
                          </div>
                        </td></tr>
                        <tr><td style="padding:22px 34px;background:#123c35;color:#cce5df;text-align:center;font-size:12px;line-height:1.6">
                          {{PIE}}
                        </td></tr>
                      </table>
                      <p style="margin:20px 0 0;color:#79908b;font-size:11px">AportaYa · confianza que se mueve contigo</p>
                    </td></tr>
                  </table>
                </body></html>
                """
                .replace("{{ETIQUETA}}", motivo.etiqueta)
                .replace("{{TITULO}}", motivo.titulo)
                .replace("{{INSTRUCCION}}", motivo.instruccion)
                .replace("{{PIE}}", motivo.pie)
                .replace("{{DIGITOS}}", digitos)
                .replace("{{MINUTOS}}", Long.toString(minutos));
    }
}
