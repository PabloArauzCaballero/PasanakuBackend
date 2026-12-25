package bo.aportaya.plataforma.documentos;

/** El documento no entra en el tope de paginas. No se corta: un extracto incompleto que parece completo es peor. */
public class DocumentoDemasiadoLargo extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DocumentoDemasiadoLargo(int maximo) {
        super("El documento supera las " + maximo + " paginas: partilo por meses o bajalo completo en CSV.");
    }
}
