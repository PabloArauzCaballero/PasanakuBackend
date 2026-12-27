package bo.aportaya.notificaciones.dominio;

import java.util.Set;

/**
 * Quien usa el tope diario de correos, que es corto (la casilla de Gmail, no un proveedor de envio masivo). Decision
 * provisoria de la orquestadora, 2026-12-25; cuando haya un proveedor masivo, {@link #SOLO_EN_LA_APP} deja de hacer falta.
 */
public enum PrioridadDelCorreo {
    /** Seguridad de la cuenta. Sale siempre, con una parte del tope que nadie mas usa. */
    SEGURIDAD,
    /** Las alarmas del sistema a sus superusuarios: su propia parte del tope. No la usa nadie mas, ni ellas usan otra. */
    ALARMA,
    /** Lo que la persona tiene que saber: plazos, mora, un movimiento que no llego o se devolvio. Con el tope lleno, espera. */
    OBLIGATORIO,
    /** Queda en la app y en el telefono. */
    SOLO_EN_LA_APP;

    /**
     * Obligatorios que solo confirman que algo salio bien: no compiten por el tope. Los demas obligatorios si salen, y
     * tambien «te acreditamos tu turno»: es la plata mas grande que recibe y asi se nota rapido un cobro indebido.
     */
    private static final Set<String> CONFIRMACIONES = Set.of(
            "APORTE_ACREDITADO",
            "COMISION_COBRADA",
            "FACTURA_EMITIDA",
            "RECARGA_ACREDITADA",
            "RETIRO_EJECUTADO",
            "SORTEO_REALIZADO",
            "TRANSFERENCIA_RECIBIDA");

    public static PrioridadDelCorreo de(String tipo, String categoria, boolean obligatorio) {
        if ("SEGURIDAD".equals(categoria)) {
            return SEGURIDAD;
        }
        if ("ALARMA_CRITICA_DEL_SISTEMA".equals(tipo)) {
            return ALARMA;
        }
        return obligatorio && !CONFIRMACIONES.contains(tipo) ? OBLIGATORIO : SOLO_EN_LA_APP;
    }
}
