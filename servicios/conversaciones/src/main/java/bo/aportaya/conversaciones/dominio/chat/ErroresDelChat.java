package bo.aportaya.conversaciones.dominio.chat;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;

/**
 * Los desenlaces del chat que no son un 422 generico, con el codigo de la boveda (CU-151 a CU-158). La web los traduce
 * a su estado HTTP ({@code web/chat/ErroresDelChatHttp}); el dominio no sabe de HTTP. Los mensajes al usuario son
 * fijos: nunca llevan texto del mensaje, nombres ni identificadores de otra persona (regla 90.2.1).
 */
public final class ErroresDelChat {

    private ErroresDelChat() {}

    /** 404 sin contar por que: no existe o la persona no participa (BOLA, regla 90.1.3). */
    public static final class NoEncontrado extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public NoEncontrado() {
            super("no encontrado en el chat");
        }
    }

    /** 409: el estado actual no admite el cambio (bloqueo, ventana, denuncia, carpeta). */
    public static final class Conflicto extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public Conflicto(CodigoError codigo, String mensaje) {
            super(codigo, mensaje);
        }
    }

    /** 503: una dependencia no respondio; no se escribio nada (falla cerrado). */
    public static final class NoDisponible extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public NoDisponible(CodigoError codigo, String mensaje) {
            super(codigo, mensaje);
        }
    }

    /** 429 con Retry-After: el limite de envio por persona (AP-CU152-05). */
    public static final class LimiteDeEnvio extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;
        private final transient Duration reintentarEn;

        public LimiteDeEnvio(Duration reintentarEn) {
            this(CodigoError.de(152, 5), reintentarEn);
        }

        /** El mismo desenlace con el codigo de otro caso de uso (soporte, AP-CU160-04). */
        public LimiteDeEnvio(CodigoError codigo, Duration reintentarEn) {
            super(codigo, "Enviaste demasiados mensajes seguidos. Espera un momento.");
            this.reintentarEn = reintentarEn;
        }

        public LimiteDeEnvio(CodigoError codigo, String mensaje, Duration reintentarEn) {
            super(codigo, mensaje);
            this.reintentarEn = reintentarEn;
        }

        public Duration reintentarEn() {
            return reintentarEn;
        }
    }

    /** 400 AP-VAL-02: parametros de consulta que el contrato no admite juntos. */
    public static final class ConsultaInvalida extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public ConsultaInvalida(String mensaje) {
            super(mensaje);
        }
    }

    /**
     * 400 AP-VAL-01: un campo que cumple el esquema pero no tiene sentido (un nombre de puros espacios, R0 H-6). Lleva
     * el campo para senalarlo en la respuesta; nunca el valor que la persona escribio.
     */
    public static final class EntradaInvalida extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final String campo;

        public EntradaInvalida(String campo, String mensaje) {
            super(mensaje);
            this.campo = campo;
        }

        public String campo() {
            return campo;
        }
    }

    public static NoEncontrado noEncontrado() {
        return new NoEncontrado();
    }

    public static ErrorDeNegocio aSiMismo() {
        return new ErrorDeNegocio(CodigoError.de(151, 1), "No podes escribirle a un socio del que sos parte.");
    }

    public static ErrorDeNegocio publicacionDeOtroSocio() {
        return new ErrorDeNegocio(CodigoError.de(151, 2), "Ese producto no es de este socio o ya no esta publicado.");
    }

    public static NoDisponible socioNoVerificable() {
        return new NoDisponible(
                CodigoError.de(151, 3), "No pudimos verificar al socio en este momento. Intenta de nuevo.");
    }

    public static Conflicto bloqueada() {
        return new Conflicto(CodigoError.de(152, 1), "Esta conversacion esta bloqueada.");
    }

    public static ErrorDeNegocio contenidoIncoherente(String que) {
        return new ErrorDeNegocio(CodigoError.de(152, 2), "El mensaje no es valido: " + que + ".");
    }

    public static ErrorDeNegocio adjuntoNoAdmitido(String que) {
        return new ErrorDeNegocio(CodigoError.de(152, 3), "Ese archivo no se puede enviar: " + que + ".");
    }

    /** El motivo que dio el almacen, ya escrito como frase. */
    public static ErrorDeNegocio adjuntoRechazado(String motivo) {
        return new ErrorDeNegocio(CodigoError.de(152, 3), "Ese archivo no se puede enviar. " + motivo);
    }

    public static ErrorDeNegocio idClienteDeOtroMensaje() {
        return new ErrorDeNegocio(CodigoError.de(152, 4), "Ese identificador ya se uso en otra conversacion.");
    }

    public static Conflicto adjuntoNoDisponible() {
        return new Conflicto(CodigoError.de(152, 6), "Ese adjunto ya no se puede usar. Subilo de nuevo.");
    }

    public static NoDisponible almacenNoDisponible() {
        return new NoDisponible(
                CodigoError.de(152, 7), "No pudimos guardar o leer el archivo en este momento. Intenta de nuevo.");
    }

    public static Conflicto noReaccionable() {
        return new Conflicto(CodigoError.de(154, 1), "No se puede reaccionar a este mensaje.");
    }

    public static Conflicto bloqueadaParaReaccionar() {
        return new Conflicto(CodigoError.de(154, 2), "Esta conversacion esta bloqueada.");
    }

    public static Conflicto carpetaDuplicada() {
        return new Conflicto(CodigoError.de(155, 1), "Ya hay una carpeta con ese nombre.");
    }

    public static ErrorDeNegocio limiteDeCarpetas() {
        return new ErrorDeNegocio(CodigoError.de(155, 2), "Llegaste al maximo de carpetas activas.");
    }

    public static Conflicto carpetaNoDisponible() {
        return new Conflicto(CodigoError.de(155, 3), "Esa carpeta ya no esta disponible.");
    }

    public static Conflicto bloqueoDelOtroLado() {
        return new Conflicto(
                CodigoError.de(156, 1), "Este bloqueo lo puso la otra parte; solo ella lo puede levantar.");
    }

    public static ErrorDeNegocio silencioInvalido() {
        return new ErrorDeNegocio(CodigoError.de(156, 2), "Esa duracion de silencio no esta disponible.");
    }

    public static Conflicto fueraDeLaVentana() {
        return new Conflicto(CodigoError.de(157, 1), "Ya paso el plazo para borrar este mensaje para todos.");
    }

    public static ErrorDeNegocio soloElAutor() {
        return new ErrorDeNegocio(CodigoError.de(157, 2), "Solo quien escribio el mensaje lo puede borrar para todos.");
    }

    public static Conflicto enRevision() {
        return new Conflicto(CodigoError.de(157, 3), "Este mensaje esta en revision y no se puede borrar ahora.");
    }

    public static ErrorDeNegocio noSeDenunciaElPropio() {
        return new ErrorDeNegocio(CodigoError.de(158, 1), "No podes denunciar un mensaje tuyo.");
    }

    /** Mismo codigo que el propio: el contrato no distingue, y la regla es una sola (denuncia quien recibio). */
    public static ErrorDeNegocio noSeDenunciaElDeTuLado() {
        return new ErrorDeNegocio(CodigoError.de(158, 1), "Solo se denuncia un mensaje que recibiste.");
    }

    public static Conflicto yaDenunciado() {
        return new Conflicto(CodigoError.de(158, 2), "Ya denunciaste este mensaje.");
    }

    public static Conflicto denunciaYaResuelta() {
        return new Conflicto(CodigoError.de(158, 3), "Esta denuncia ya tiene una decision.");
    }
}
