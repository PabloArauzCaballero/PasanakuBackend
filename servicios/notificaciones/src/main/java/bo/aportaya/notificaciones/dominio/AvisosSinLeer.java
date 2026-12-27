package bo.aportaya.notificaciones.dominio;

/** Cuantos avisos le faltan leer a la persona, con la publicidad aparte. */
public record AvisosSinLeer(int deCuenta, int comerciales) {}
