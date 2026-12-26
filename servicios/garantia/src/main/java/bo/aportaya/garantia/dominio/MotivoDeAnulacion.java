package bo.aportaya.garantia.dominio;

/** R-GAR-23 · por que se anulo un expediente por error nuestro. Lista cerrada: es lo que permite abrir otro por esa cuota. */
public enum MotivoDeAnulacion {
    YA_NO_SE_DEBIA("Improcedente: la cuota dejo de deberse mientras se abria el expediente"),
    REPROGRAMADA("Improcedente: la cuota se reprogramo mientras se abria el expediente");

    private final String enPalabras;

    MotivoDeAnulacion(String enPalabras) {
        this.enPalabras = enPalabras;
    }

    public String enPalabras() {
        return enPalabras;
    }
}
