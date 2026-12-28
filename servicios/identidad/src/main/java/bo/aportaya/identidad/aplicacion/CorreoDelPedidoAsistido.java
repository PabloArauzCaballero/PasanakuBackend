package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.infraestructura.CupoDeCorreosEnBase;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * El codigo que confirma el correo nuevo de un pedido de recuperacion asistida. Lo pide cualquiera sin sesion, asi que gasta
 * de la parte de quien no tiene sesion (y con el tope por red), no de los lugares reservados para quien ya tiene cuenta
 * (condicion 158).
 */
@Component
public class CorreoDelPedidoAsistido {

    private static final Logger LOG = LoggerFactory.getLogger(CorreoDelPedidoAsistido.class);

    private final CorreoDeVerificacion correo;
    private final CupoDeCorreosEnBase cupo;

    public CorreoDelPedidoAsistido(CorreoDeVerificacion correo, CupoDeCorreosEnBase cupo) {
        this.correo = correo;
        this.cupo = cupo;
    }

    /** Dentro de la transaccion que guarda el pedido. Sin lugar no se manda y quien pide recibe la misma respuesta. */
    Optional<UUID> lugar(DSLContext dsl, String ip) {
        var lugar = cupo.pedir(dsl, Parte.ALTA, null, ip);
        if (!lugar.hay()) {
            LOG.warn("recuperacion asistida: sin lugar en el cupo ({})", lugar.motivo());
            return Optional.empty();
        }
        return Optional.of(lugar.reserva());
    }

    /** Despues del commit. Sale exista o no la cuenta: que falle el proveedor no cambia la respuesta. */
    void mandar(String destino, String codigo, Duration vigencia, UUID reserva) {
        try {
            correo.enviarCodigoDeRecuperacionAsistida(destino, codigo, vigencia);
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "recuperacion asistida: no salio el codigo ({})",
                    fallo.getClass().getSimpleName());
            cupo.devolver(reserva, fallo);
        }
    }
}
