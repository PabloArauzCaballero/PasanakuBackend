package bo.aportaya.identidad.dominio;

/**
 * D39 (supuesto a confirmar con Pablo): el codigo por correo como segundo factor del operador, SOLO en TEST, porque
 * alli no hay SMS. Es un interruptor, apagado por omision: apagado, el operador sigue con {@code TOTP} y
 * {@code RESPALDO} (R-SEG-10). Quien lo construye ({@code ConfiguracionDeFactorPorCorreoDeOperador}) lo enciende
 * solo si hay perfil de prueba y ningun perfil productivo.
 */
public record FactorPorCorreoDeOperador(boolean encendido) {

    public static final FactorPorCorreoDeOperador APAGADO = new FactorPorCorreoDeOperador(false);
}
