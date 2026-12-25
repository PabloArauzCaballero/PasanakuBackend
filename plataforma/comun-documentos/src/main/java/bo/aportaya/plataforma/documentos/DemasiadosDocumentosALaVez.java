package bo.aportaya.plataforma.documentos;

/** Ya se estan generando todos los que este servicio admite. No es una falla del pedido: se reintenta en un rato. */
public class DemasiadosDocumentosALaVez extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DemasiadosDocumentosALaVez() {
        super("Se estan generando otros documentos: volve a pedirlo en un momento.");
    }
}
