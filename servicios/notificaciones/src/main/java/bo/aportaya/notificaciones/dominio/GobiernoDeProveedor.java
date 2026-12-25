package bo.aportaya.notificaciones.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * E6 · Encender, apagar o cambiar la prioridad de un proveedor de mensajería, con cuatro ojos. Puro: qué se puede pedir
 * y cuándo un cambio ya no aplica. Los proveedores de dinero y de identidad no pasan por acá: son de otros servicios.
 */
public final class GobiernoDeProveedor {

    /** La fila que el correo por Gmail usa: su encendido lo decide el entorno ({@code ProveedorRepositorio}). */
    public static final String CORREO_POR_ENTORNO = "CORREO_GMAIL_API";

    private GobiernoDeProveedor() {}

    public enum Accion {
        ENCENDER,
        APAGAR,
        PRIORIDAD
    }

    public enum Estado {
        PENDIENTE,
        APLICADO,
        RECHAZADO
    }

    /** Quién decide si el proveedor está encendido. */
    public enum EncendidoPor {
        /** Dos operadores, desde el backoffice. */
        OPERADORES,
        /** Una variable del despliegue: apagarlo acá no tendría efecto. */
        ENTORNO,
        /** La bandeja de la app: siempre encendida, es donde queda todo aviso. */
        FIJO
    }

    public record Actual(UUID id, String codigo, String nombre, List<String> canales, boolean activo, int prioridad) {}

    public record Cambio(
            UUID id,
            UUID proveedorId,
            String proveedorCodigo,
            String proveedorNombre,
            Accion accion,
            Integer prioridadAnterior,
            Integer prioridadNueva,
            String motivo,
            Estado estado,
            UUID propuestoPor,
            OffsetDateTime propuestoEn,
            OffsetDateTime revisadoEn,
            String motivoRechazo) {}

    /** Envíos de la ventana, tal como están en la base: el costo va por moneda y nunca se suma entre monedas. */
    public record Consumo(long envios, long fallidos, List<Costo> costos) {
        public static final Consumo NADA = new Consumo(0, 0, List.of());
    }

    public record Costo(BigDecimal monto, String moneda) {}

    /** Lo medido en Prometheus; vacío es «no se midió», nunca cero. */
    public record Medicion(Optional<Integer> latenciaP95Ms, Optional<BigDecimal> errorPorcentaje) {
        public static final Medicion NINGUNA = new Medicion(Optional.empty(), Optional.empty());
    }

    public static EncendidoPor encendidoPor(String codigo, List<String> canales) {
        if (canales.contains(Canal.IN_APP.name())) {
            return EncendidoPor.FIJO;
        }
        return CORREO_POR_ENTORNO.equals(codigo) ? EncendidoPor.ENTORNO : EncendidoPor.OPERADORES;
    }

    /** ¿Se puede pedir esta acción sobre este proveedor? La prioridad de Gmail sí rige en el enrutamiento; su encendido no. */
    public static boolean admite(Actual p, Accion accion) {
        return switch (encendidoPor(p.codigo(), p.canales())) {
            case FIJO -> false;
            case ENTORNO -> accion == Accion.PRIORIDAD;
            case OPERADORES -> true;
        };
    }

    /** El pedido no cambia nada: ya está así. */
    public static boolean yaEstaAsi(Actual p, Accion accion, Integer prioridad) {
        return switch (accion) {
            case ENCENDER -> p.activo();
            case APAGAR -> !p.activo();
            case PRIORIDAD -> prioridad != null && prioridad == p.prioridad();
        };
    }
}
