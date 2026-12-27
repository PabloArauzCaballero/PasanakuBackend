package bo.aportaya.conversaciones.web.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionDeSoporte;
import org.springframework.stereotype.Component;

/**
 * Los avisos de soporte a las conexiones de esta replica. La persona del ticket recibe solo lo que puede ver; los
 * operadores, todo, salvo de un ticket propio (nadie atiende el suyo, R-TKT-04). Un aviso repetido (el camino corto
 * local y despues Kafka) se descarta por version.
 */
@Component
public class SocketsDeSoporte implements DifusionDeSoporte {

    private final SocketsEnVivo sockets;

    public SocketsDeSoporte(SocketsEnVivo sockets) {
        this.sockets = sockets;
    }

    @Override
    public void alActualizarse(Novedad n) {
        for (ConexionEnVivo conexion : sockets.abiertas()) {
            if (!conexion.autenticada()) {
                continue;
            }
            boolean esLaPersona = n.personaId().equals(conexion.usuarioId());
            boolean corresponde =
                    switch (conexion.ambito()) {
                        case CHAT -> false;
                        case SOPORTE_PERSONA -> esLaPersona && n.visibleParaPersona();
                        case SOPORTE_OPERADOR -> !esLaPersona;
                    };
            if (corresponde) {
                avisar(conexion, n);
            }
        }
    }

    private static void avisar(ConexionEnVivo conexion, Novedad n) {
        synchronized (conexion) {
            if (conexion.ultima(n.ticketId()).orElse(0L) >= n.version()) {
                return;
            }
            conexion.seguir(n.ticketId(), n.version());
        }
        boolean operador =
                conexion.ambito() == bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto.SOPORTE_OPERADOR;
        conexion.enviar(Marcos.novedadDeSoporte(n.ticketId(), n.secuencia(), operador ? n.version() : null));
    }
}
