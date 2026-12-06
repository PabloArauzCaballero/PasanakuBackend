package bo.aportaya.conversaciones.aplicacion.tiempo_real;

/** AP-CU153-02 · la version pedida ya no esta en el feed o faltan mas de los que se entregan: recargar por REST. */
public class FueraDelFeed extends RuntimeException {

    public static final String CODIGO = "AP-CU153-02";

    public FueraDelFeed() {
        super("La version pedida ya no esta en el feed: recargar la conversacion");
    }
}
