package bo.aportaya.kyc.dominio;

/**
 * El titular como lo ve quien puede trabajar la cola y no puede abrir documentos de identidad. Misma forma que el
 * directorio de participantes de identidad (CU-134): lo ofuscado no alcanza para reconstruir el dato.
 */
public final class TitularOfuscado {

    private TitularOfuscado() {}

    /** {@code Marisol Quispe Mamani} → {@code Marisol Q.} */
    public static String nombre(String completo) {
        if (completo == null || completo.isBlank()) {
            return "•••";
        }
        String[] partes = completo.trim().split("\\s+");
        return partes.length == 1 ? partes[0].charAt(0) + "•••" : partes[0] + " " + partes[1].charAt(0) + ".";
    }

    /** {@code +59171234512} → {@code +591 7•••••12} */
    public static String telefono(String e164) {
        if (e164 == null || e164.length() < 8) {
            return "•••";
        }
        String pais = e164.startsWith("+591") ? "+591" : e164.substring(0, 3);
        String resto = e164.substring(pais.length());
        return pais + " " + resto.charAt(0) + "•".repeat(Math.max(1, resto.length() - 3))
                + resto.substring(resto.length() - 2);
    }

    /** {@code juana@gmail.com} → {@code j•••@g•••.com} */
    public static String correo(String correo) {
        if (correo == null) {
            return null;
        }
        int arroba = correo.indexOf('@');
        int punto = correo.lastIndexOf('.');
        if (arroba < 1 || punto < arroba + 2) {
            return "•••";
        }
        return correo.charAt(0) + "•••@" + correo.charAt(arroba + 1) + "•••" + correo.substring(punto);
    }
}
