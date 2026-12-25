package bo.aportaya.publicidad.socios.dominio;

/**
 * Si cumplimiento tiene frenado a un negocio (R-PUB-35). {@code version} sube con cada confirmacion y cada liberacion: un
 * aviso viejo que llega tarde se reconoce.
 */
public record Freno(boolean frenado, long version) {}
