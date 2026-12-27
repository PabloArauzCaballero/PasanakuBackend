package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.enlaces.dominio.CodigoDeEnlace;
import bo.aportaya.publicidad.enlaces.dominio.EnlaceAbierto;
import bo.aportaya.publicidad.enlaces.infraestructura.EnlaceRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-185 · Lo que pasa cuando alguien toca el enlace o escanea el QR, sin sesion.
 *
 * <p>Devuelve el destino o nada. Inexistente, en pausa, vencido y sin destino son el mismo «nada»: distinguirlos le
 * diria a quien prueba codigos cuales existen.
 */
@Service
public class AbrirEnlace {

    /** Quien opera cuando no hay sesion: el proceso, con las politicas de fila del rol de sistema. */
    private static final UUID PROCESO = UUID.nameUUIDFromBytes("publicidad.enlaces.abrir".getBytes());

    private final TransaccionDeSocios transaccion;
    private final EnlaceRepositorio enlaces;
    private final Reloj reloj;

    public AbrirEnlace(TransaccionDeSocios transaccion, EnlaceRepositorio enlaces, Reloj reloj) {
        this.transaccion = transaccion;
        this.enlaces = enlaces;
        this.reloj = reloj;
    }

    public Optional<String> destinoDe(String codigo, Traza traza) {
        return abrir(codigo, traza).map(EnlaceAbierto::destino);
    }

    public Optional<EnlaceAbierto> abrir(String codigo, Traza traza) {
        if (!CodigoDeEnlace.tieneForma(codigo)) {
            return Optional.empty();
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return transaccion.en(
                ContextoSesion.deSistema(PROCESO, traza), dsl -> enlaces.abierto(dsl, codigo, ahora));
    }
}
