package bo.aportaya.auditoria.dominio;

/** CU-191 · La clase del error, dicha en palabras. Nunca se lee el mensaje: puede llevar datos de una persona. */
public final class MotivoDeFallo {

    private MotivoDeFallo() {}

    public static String enPalabras(String clase) {
        if (clase == null) {
            return "No quedó anotado por qué falló.";
        }
        String corto = clase.substring(clase.lastIndexOf('.') + 1);
        if (corto.equals("IllegalArgumentException") || corto.contains("Json") || corto.contains("Deserialization")) {
            return "El mensaje llegó mal formado. Reprocesarlo sin corregir a quien lo envía no lo arregla.";
        }
        if (corto.contains("PermissionDenied") || corto.contains("BadSqlGrammar")) {
            return "La base de datos no le permitió la operación al servicio.";
        }
        if (corto.contains("Timeout") || corto.contains("ResourceAccess") || corto.contains("Connect")) {
            return "Un sistema del que depende no respondió a tiempo.";
        }
        if (corto.contains("DataIntegrity") || corto.contains("DuplicateKey")) {
            return "Los datos chocaron con una regla de la base.";
        }
        if (corto.contains("DataAccess") || corto.contains("Transaction") || corto.contains("Lock")) {
            return "La base de datos falló o estaba ocupada.";
        }
        if (corto.contains("ErrorDeNegocio") || corto.contains("Conflicto") || corto.contains("Rechazad")) {
            return "Una regla del negocio rechazó el hecho.";
        }
        return "El servicio que lo recibe falló al procesarlo.";
    }
}
