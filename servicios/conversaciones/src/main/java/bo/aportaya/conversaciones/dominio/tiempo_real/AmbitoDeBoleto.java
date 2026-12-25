package bo.aportaya.conversaciones.dominio.tiempo_real;

/** Para que canal vale un boleto del WebSocket (ADR-075 §3): cada conexion recibe solo lo de su ambito. */
public enum AmbitoDeBoleto {
    CHAT,
    SOPORTE_PERSONA,
    SOPORTE_OPERADOR;

    /** Los boletos anteriores a ADR-075 no traen ambito: valen para el chat, como siempre. */
    public static AmbitoDeBoleto de(String valor) {
        return valor == null ? CHAT : valueOf(valor);
    }
}
