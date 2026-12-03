package bo.aportaya.notificaciones.dominio;

/**
 * En que particion de {@code cola_envio} entra un envio, segun la categoria de su evento. Puro.
 *
 * <p>Las particiones son las de CU-83 ({@code OBLIGATORIO, TRANSACCIONAL, COMERCIAL, MASIVO}) y el trabajador las
 * recorre en ese orden: lo obligatorio nunca espera a lo masivo. La correspondencia con las categorias del catalogo
 * ({@code evento_notificable.categoria}) no estaba escrita en ningun lado; esta es la decision D-2 de EJEC-12, pendiente
 * de confirmar con el dueño de CU-83:
 *
 * <ul>
 *   <li>{@code SEGURIDAD} y {@code REGULATORIA}: el aviso es parte del acto (un plazo que no corre si no salio) →
 *       {@code OBLIGATORIO}.
 *   <li>{@code TRANSACCIONAL} y {@code COBRANZA}: movimientos de dinero y su cobro → {@code TRANSACCIONAL}.
 *   <li>Todo lo demas ({@code COMERCIAL}, {@code SOPORTE}) → {@code COMERCIAL}. {@code MASIVO} es de las campañas, que
 *       no pasan por CU-80.
 * </ul>
 */
public final class ParticionDeEnvio {

    private ParticionDeEnvio() {}

    public static String para(String categoria) {
        return switch (categoria) {
            case "SEGURIDAD", "REGULATORIA" -> "OBLIGATORIO";
            case "TRANSACCIONAL", "COBRANZA" -> "TRANSACCIONAL";
            default -> "COMERCIAL";
        };
    }
}
