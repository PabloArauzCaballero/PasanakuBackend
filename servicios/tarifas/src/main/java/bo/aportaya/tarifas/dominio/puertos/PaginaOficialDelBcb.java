package bo.aportaya.tarifas.dominio.puertos;

import bo.aportaya.tarifas.dominio.CotizacionOficialNoDisponible;

/**
 * De donde se descarga la pagina oficial del BCB (D29). Es un puerto para que la descarga se ensaye con un doble sin
 * salir a la red y para que la URL sea configuracion, no codigo.
 */
public interface PaginaOficialDelBcb {

    /** La URL que se descargo y su contenido: la URL es parte de la procedencia que se guarda. */
    record Descarga(String url, String html) {}

    /**
     * Descarga la pagina con tiempo maximo explicito (regla 98.2.1).
     *
     * @throws CotizacionOficialNoDisponible si no respondio, respondio un estado distinto de 200 o excedio el tamano
     *     tolerado
     */
    Descarga descargar();
}
