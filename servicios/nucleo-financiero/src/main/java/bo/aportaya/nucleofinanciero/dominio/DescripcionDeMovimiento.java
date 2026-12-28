package bo.aportaya.nucleofinanciero.dominio;

/**
 * Que fue cada movimiento, dicho para la persona. La glosa del libro lleva identificadores internos; la unica que se muestra
 * es la de una transferencia, porque es el concepto que alguien escribio para que el otro lo lea.
 */
final class DescripcionDeMovimiento {

    private DescripcionDeMovimiento() {}

    static String de(String tipo, boolean credito, String glosa) {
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
            case "COMPRA_A_ALIADO" -> credito ? "Venta en la tienda" : "Compra en la tienda";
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

    private static String conConcepto(String que, String concepto) {
        // Un concepto de solo emojis no se puede dibujar en el PDF: queda la descripcion sola.
        return concepto == null || concepto.codePoints().noneMatch(DescripcionDeMovimiento::seLee)
                ? que
                : que + ": " + concepto.strip();
    }

    private static boolean seLee(int c) {
        return Character.isDigit(c)
                || Character.isLetter(c) && Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN;
    }
}
