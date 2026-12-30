package bo.aportaya.conversaciones.dominio.soporte;

import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat.Conflicto;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat.LimiteDeEnvio;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat.NoDisponible;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat.NoEncontrado;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;

/**
 * Los desenlaces de CU-160 y CU-161. Reusa las formas del chat (404, 409, 422, 429, 503), que
 * {@code web/chat/ErroresDelChatHttp} ya traduce. Ningun mensaje lleva texto de la persona ni quien atiende.
 */
public final class ErroresDeSoporte {

    private ErroresDeSoporte() {}

    /** No existe, es de otra persona o es del propio operador: 404 igual en los tres casos. */
    public static NoEncontrado noEncontrado() {
        return new NoEncontrado();
    }

    public static Conflicto demasiadosAbiertos() {
        return new Conflicto(
                CodigoError.de(160, 1),
                "Ya tenes varios tickets sin cerrar. Segui por uno de ellos o cerra el que ya no uses.");
    }

    public static ErrorDeNegocio mensajeVacio(String que) {
        return new ErrorDeNegocio(CodigoError.de(160, 2), que);
    }

    public static Conflicto cerrado() {
        return new Conflicto(
                CodigoError.de(160, 3), "Este ticket esta cerrado. Abri uno nuevo si todavia necesitas ayuda.");
    }

    public static LimiteDeEnvio limite(Duration reintentarEn) {
        return new LimiteDeEnvio(CodigoError.de(160, 4), reintentarEn);
    }

    public static LimiteDeEnvio casosDelDia(Duration reintentarEn) {
        return new LimiteDeEnvio(
                CodigoError.de(160, 9),
                "Llegaste al maximo de casos nuevos por hoy. Podes seguir escribiendo en los que ya abriste.",
                reintentarEn);
    }

    public static ErrorDeNegocio adjuntoNoAdmitido(String que) {
        return new ErrorDeNegocio(CodigoError.de(160, 5), "Ese archivo no se puede enviar: " + que + ".");
    }

    /** El motivo que dio el almacen, ya escrito como frase. */
    public static ErrorDeNegocio adjuntoRechazado(String motivo) {
        return new ErrorDeNegocio(CodigoError.de(160, 5), "Ese archivo no se puede enviar. " + motivo);
    }

    public static Conflicto adjuntoNoDisponible() {
        return new Conflicto(CodigoError.de(160, 6), "Ese adjunto ya no se puede usar. Subilo de nuevo.");
    }

    public static NoDisponible almacenNoDisponible() {
        return new NoDisponible(
                CodigoError.de(160, 7), "No pudimos guardar o leer el archivo en este momento. Intenta de nuevo.");
    }

    public static ErrorDeNegocio idClienteYaUsado() {
        return new ErrorDeNegocio(CodigoError.de(160, 8), "Ese identificador ya se uso en otro ticket.");
    }

    public static Conflicto yaCalificado() {
        return new Conflicto(CodigoError.de(160, 10), "Ya calificaste esta atencion.");
    }

    public static Conflicto noCalificable() {
        return new Conflicto(
                CodigoError.de(160, 11),
                "Vas a poder calificar la atencion cuando te contesten y el ticket se cierre.");
    }

    public static Conflicto yaTomado() {
        return new Conflicto(CodigoError.de(161, 1), "Otro operador ya tomo este ticket.");
    }

    public static Conflicto deOtroOperador() {
        return new Conflicto(
                CodigoError.de(161, 2), "Este ticket no esta a tu nombre. Tomalo o pedi que te lo reasignen.");
    }

    public static Conflicto transicionNoAdmitida() {
        return new Conflicto(CodigoError.de(161, 3), "El estado actual del ticket no admite ese cambio.");
    }

    public static Conflicto clienteEnPlazo() {
        return new Conflicto(
                CodigoError.de(162, 1),
                "El cliente todavia esta a tiempo de contestar. Espera su respuesta o su plazo.");
    }

    public static Conflicto reclamoTerminado() {
        return new Conflicto(CodigoError.de(162, 2), "Este reclamo de entrega ya termino.");
    }

    public static Conflicto resuelveUnaParte() {
        return new Conflicto(CodigoError.de(162, 3), "Sos parte de ese negocio: lo tiene que resolver otra persona.");
    }

    public static Conflicto reclamoSinResolver() {
        return new Conflicto(CodigoError.de(162, 4), "Este ticket tiene un reclamo de entrega sin resolver.");
    }

    public static Conflicto propuestaPendiente() {
        return new Conflicto(
                CodigoError.de(162, 5), "Ya hay una resolucion propuesta: falta que otra persona la confirme.");
    }

    public static Conflicto sinEsaPropuesta() {
        return new Conflicto(CodigoError.de(162, 6), "Esa propuesta ya no esta pendiente. Volve a mirar el ticket.");
    }

    public static Conflicto confirmaOtraPersona() {
        return new Conflicto(CodigoError.de(162, 7), "La propusiste vos: la tiene que confirmar otra persona.");
    }

    /** Falta la evidencia o no sirve para esta persona, este reclamo y este importe. */
    public static ErrorDeNegocio sinSegundoFactor() {
        return new ErrorDeNegocio(
                CodigoError.de(162, 10), "Confirma con tu segundo factor para autorizar este movimiento.");
    }

    public static Conflicto tituloRepetido() {
        return new Conflicto(CodigoError.de(161, 5), "Ya hay una respuesta guardada con ese titulo.");
    }

    public static Conflicto respuestaCambiada() {
        return new Conflicto(
                CodigoError.de(161, 6), "Otra persona cambio o archivo esta respuesta mientras la editabas.");
    }

    public static Conflicto demasiadasRespuestas() {
        return new Conflicto(
                CodigoError.de(161, 7), "Ya no entran mas respuestas guardadas. Archiva las que no se usen.");
    }

    public static ErrorDeNegocio operadorNoDisponible() {
        return new ErrorDeNegocio(CodigoError.de(161, 4), "Esa persona no esta disponible para atender este ticket.");
    }
}
