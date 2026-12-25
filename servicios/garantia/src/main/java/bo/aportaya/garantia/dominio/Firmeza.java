package bo.aportaya.garantia.dominio;

import java.time.OffsetDateTime;

/**
 * Cuando un expediente esta <b>FIRME</b>: el unico momento en que el sistema puede sancionar (regla 91.4).
 *
 * <p>Es una funcion pura de los hechos que el expediente ya tiene guardados, sin estado propio y sin reloj interno: la
 * hora entra como argumento, asi que se prueba con un reloj controlado y el mismo expediente da la misma respuesta en
 * cualquier maquina. Un estado {@code FIRME} que se escribe es un campo que alguien puede mover; uno que se
 * <b>deduce</b> de «vencio el plazo» o «se resolvio la apelacion» no.
 *
 * <p>Orden de la deduccion (supuesto A1 del plan {@code 2026-12-10-dec6-corr-h3d}, a confirmar con Pablo):
 * <ol>
 *   <li>un expediente cerrado (subsanado, anulado...) ya no se sanciona: {@link Situacion#TERMINADO};
 *   <li>una apelacion en curso frena todo; aceptada, cierra; rechazada, deja firme;
 *   <li>sin descargo, queda firme al vencer el plazo de descargo; con descargo sin resolver, no;
 *   <li>descargo aceptado, cierra; rechazado, queda firme al vencer el plazo de apelacion.
 * </ol>
 */
public final class Firmeza {

    public enum Situacion {
        /** Puede presentar descargo todavia: sancionar ahora seria castigar antes de oirlo. */
        EN_PLAZO_DE_DESCARGO,
        /** Presento descargo y nadie lo resolvio. */
        DESCARGO_SIN_RESOLVER,
        /** Se rechazo el descargo y aun puede apelar. */
        EN_PLAZO_DE_APELACION,
        /** Hay una apelacion abierta. */
        EN_APELACION,
        /** El expediente se cerro a favor de la persona o por error: no hay nada que sancionar. */
        TERMINADO,
        /** Ya se puede ejecutar. */
        FIRME;

        /** Le corre, o le va a correr, un plazo para responder. */
        public boolean puedeResponder() {
            return this == EN_PLAZO_DE_DESCARGO || this == EN_PLAZO_DE_APELACION;
        }

        public boolean esFirme() {
            return this == FIRME;
        }
    }

    /**
     * Lo que el expediente tiene guardado; los {@code null} son «no hubo». Un limite {@code null} es un plazo que todavia
     * no corre, porque no consta que el aviso a la persona se guardo (R-GAR-21): con el, nunca esta firme.
     */
    public record Hechos(
            String estadoCorriente,
            OffsetDateTime limiteDeDescargo,
            String estadoDelDescargo,
            OffsetDateTime limiteDeApelacion,
            String estadoDeLaApelacion) {}

    private Firmeza() {}

    public static Situacion de(Hechos h, OffsetDateTime ahora) {
        if (EstadoDelExpediente.esTerminal(h.estadoCorriente())) {
            return Situacion.TERMINADO;
        }
        if (h.estadoDeLaApelacion() != null) {
            switch (h.estadoDeLaApelacion()) {
                case "ACEPTADA":
                    return Situacion.TERMINADO;
                case "RECHAZADA":
                    return Situacion.FIRME;
                case "PRESENTADA", "ADMITIDA", "EN_REVISION":
                    return Situacion.EN_APELACION;
                default: // DESISTIDA: vuelve a contar el plazo, como si no hubiera apelado
                    break;
            }
        }
        if (h.estadoDelDescargo() == null) {
            return vencio(h.limiteDeDescargo(), ahora) ? Situacion.FIRME : Situacion.EN_PLAZO_DE_DESCARGO;
        }
        return switch (h.estadoDelDescargo()) {
            case "ACEPTADO" -> Situacion.TERMINADO;
            case "RECHAZADO" ->
                vencio(h.limiteDeApelacion(), ahora) ? Situacion.FIRME : Situacion.EN_PLAZO_DE_APELACION;
            default -> Situacion.DESCARGO_SIN_RESOLVER;
        };
    }

    private static boolean vencio(OffsetDateTime limite, OffsetDateTime ahora) {
        return limite != null && ahora.isAfter(limite);
    }
}
