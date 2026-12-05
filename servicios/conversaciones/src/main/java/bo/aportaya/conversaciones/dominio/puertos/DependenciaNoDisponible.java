package bo.aportaya.conversaciones.dominio.puertos;

/**
 * Un servicio o almacen del que depende el chat no respondio a tiempo. Quien la recibe falla cerrado: no escribe
 * nada y responde 503 con el codigo del caso de uso (AP-CU150-03, AP-CU151-07).
 */
public class DependenciaNoDisponible extends RuntimeException {

    public DependenciaNoDisponible(String dependencia, Throwable causa) {
        super(dependencia + " no respondio", causa);
    }
}
