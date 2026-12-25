package bo.aportaya.conversaciones.web.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.AutorizacionEnVivo;
import bo.aportaya.conversaciones.dominio.Lado;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.web.socket.CloseStatus;

/**
 * Lo que el socket le tolera a un cliente (tiempo-real-v1.md «error» y «Cierres», ADR-071 §8): marcos invalidos (tres
 * en 10 s → 1008), conversaciones ajenas confirmadas (cuentan como invalidos), y el limite de marcos y de envios (tres
 * excesos en 10 s → 4429). Separado de {@link ManejadorDelChat} para que el manejador solo despache (R0 de #642).
 */
final class DisciplinaDelSocket {

    private final AutorizacionEnVivo autorizacion;

    DisciplinaDelSocket(AutorizacionEnVivo autorizacion) {
        this.autorizacion = autorizacion;
    }

    /**
     * El lado de la persona, o vacio con {@code error AP-RT-02} ya respondido. Solo la ausencia CONFIRMADA cuenta como
     * marco invalido (hallazgo 4 de R0); una caida del puerto de acceso no castiga al cliente (hallazgo 7).
     */
    Optional<Lado> ajena(ConexionEnVivo conexion, UUID conversacionId, UUID idCliente) {
        AutorizacionEnVivo.Veredicto acceso = autorizacion.consultar(conexion.usuarioId(), conversacionId);
        if (acceso.lado().isEmpty()) {
            conexion.enviar(Marcos.error("AP-RT-02", idCliente, "La conversacion no existe"));
            if (acceso.respondio() && conexion.otroInvalido(Instant.now())) {
                conexion.cerrar(CloseStatus.POLICY_VIOLATION);
            }
        }
        return acceso.lado();
    }

    /** Cubo de fichas del socket: sin ficha el marco no se procesa (ADR-071 §8). */
    boolean admitido(ConexionEnVivo conexion) {
        if (conexion.admiteMarco(System.nanoTime())) {
            return true;
        }
        excedido(conexion, null, "Demasiados marcos por segundo");
        return false;
    }

    /** `error` por cada exceso y, al tercero en 10 s, 4429 «superó el límite de envío» (ADR-071 §8). */
    void excedido(ConexionEnVivo conexion, UUID idCliente, String mensaje) {
        conexion.enviar(Marcos.error("AP-CU152-05", idCliente, mensaje));
        if (conexion.otroExceso(Instant.now())) {
            conexion.cerrar(ConexionEnVivo.LIMITE_DE_ENVIO);
        }
    }

    void invalido(ConexionEnVivo conexion, String codigo, String mensaje) {
        conexion.enviar(Marcos.error(codigo, null, mensaje));
        if (conexion.otroInvalido(Instant.now())) {
            conexion.cerrar(CloseStatus.POLICY_VIOLATION);
        }
    }
}
