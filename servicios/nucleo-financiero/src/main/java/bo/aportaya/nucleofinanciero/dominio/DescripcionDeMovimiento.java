package bo.aportaya.nucleofinanciero.dominio;

/**
 * Que fue cada movimiento, dicho para la persona. La glosa del libro lleva identificadores internos; la unica que se muestra
 * es la de una transferencia, porque es el concepto que alguien escribio para que el otro lo lea.
 */
public final class DescripcionDeMovimiento {

    /** Las dos patas del pago por QR en un local: comparten tipo con la compra en la tienda y solo la glosa las separa. */
    public static final String PAGO_EN_UN_NEGOCIO = "Pago en un negocio";

    public static final String COBRO_EN_EL_LOCAL = "Cobro por QR en el local";

    private DescripcionDeMovimiento() {}

    public static String de(String tipo, boolean credito, String glosa) {
        return switch (tipo) {
            case "RECARGA" -> "Depósito a tu cuenta";
            case "RETIRO" -> "Retiro a tu banco";
            case "APORTE_A_GRUPO" -> credito ? "Aporte recibido" : "Cuota de tu pasanaku";
            case "ENTREGA_DE_FONDO" -> "Entrega de tu turno";
            case "TRANSFERENCIA_P2P" ->
                conConcepto(credito ? "Transferencia recibida" : "Transferencia enviada", glosa);
            case "DEVOLUCION" -> credito ? "Devolución" : "Devolución enviada";
            case "REVERSO" -> "Corrección de una operación anterior";
            case "COBRO_COMISION" -> "Comisión";
            case "COBRO_IMPUESTO" -> "Impuesto";
            case "RECARGO_MORA" -> "Recargo por atraso";
            case "COMPRA_A_ALIADO" -> conUnNegocio(credito, glosa);
            case "COMPRA_EN_MERCADO" -> "Compra de un turno";
            case "COBERTURA_GARANTIA" -> "Cobertura del fondo de garantía";
            case "REPOSICION_GARANTIA" -> "Reposición al fondo de garantía";
            case "INVERSION" -> "Inversión";
            case "RESCATE_INVERSION" -> "Rescate de inversión";
            case "AJUSTE_OPERATIVO" -> "Ajuste";
            // Un tipo nuevo no puede dejar a nadie sin extracto: se muestra sin nombre propio, con su referencia.
            default -> credito ? "Ingreso" : "Egreso";
        };
    }

    private static String conUnNegocio(boolean credito, String glosa) {
        if (PAGO_EN_UN_NEGOCIO.equals(glosa) || COBRO_EN_EL_LOCAL.equals(glosa)) {
            return glosa;
        }
        return credito ? "Venta en la tienda" : "Compra en la tienda";
    }

    private static String conConcepto(String que, String concepto) {
        // Un concepto sin letras ni numeros (solo emojis) no dice nada escrito: queda la descripcion sola. En cualquier
        // alfabeto se conserva: la planilla y la app lo muestran, y el PDF quita lo que su fuente no dibuja.
        return concepto == null || concepto.codePoints().noneMatch(DescripcionDeMovimiento::seLee)
                ? que
                : que + ": " + concepto.strip();
    }

    private static boolean seLee(int c) {
        return Character.isLetterOrDigit(c);
    }
}
