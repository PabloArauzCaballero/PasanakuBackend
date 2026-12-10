package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H3.S1.M4 · activar o desactivar el pago automatico de la cuota de MI participacion.
 *
 * <p>Es opt-in y de la persona: nadie paga solo sin haberlo pedido, y solo se pide para una participacion propia. La
 * pertenencia la resuelve {@code grupos} ({@link PertenenciaDelParticipante}, FUERA de la transaccion, falla cerrado); una
 * ajena o inexistente da el mismo vacio. La preferencia se guarda con el contexto de sistema porque la tabla niega por
 * omision al titular (no hay politica de lectura propia), y {@code usuario_id} es el de la sesion, nunca uno enviado.
 */
@Service
public class ConfigurarPagoAutomatico {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a41");

    private final PertenenciaDelParticipante pertenencia;
    private final Datos datos;
    private final PagoAutomaticoRepositorio preferencias;
    private final Reloj reloj;

    public ConfigurarPagoAutomatico(
            PertenenciaDelParticipante pertenencia,
            Datos datos,
            PagoAutomaticoRepositorio preferencias,
            Reloj reloj) {
        this.pertenencia = pertenencia;
        this.datos = datos;
        this.preferencias = preferencias;
        this.reloj = reloj;
    }

    /** El estado en que quedo; vacio si la participacion no es de la sesion (404 sin confirmar que exista). */
    public Optional<Boolean> cambiar(UUID participanteId, boolean activo, ContextoSesion ctx) {
        if (!pertenencia.participanteEsDemostradamenteDelUsuario(participanteId, ctx)) {
            return Optional.empty();
        }
        return Optional.of(guardar(participanteId, activo, ctx));
    }

    /** Si el pago automatico esta activo en esa participacion; vacio si no es de la sesion. Sin fila = apagado. */
    public Optional<Boolean> consultar(UUID participanteId, ContextoSesion ctx) {
        if (!pertenencia.participanteEsDemostradamenteDelUsuario(participanteId, ctx)) {
            return Optional.empty();
        }
        return Optional.of(leer(participanteId));
    }

    @Transactional
    boolean guardar(UUID participanteId, boolean activo, ContextoSesion ctx) {
        var sistema = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        return datos.conContexto(sistema, dsl -> {
            preferencias.guardar(
                    dsl, participanteId, ctx.usuarioId(), activo, reloj.ahora().atOffset(ZoneOffset.UTC));
            return activo;
        });
    }

    @Transactional(readOnly = true)
    boolean leer(UUID participanteId) {
        var sistema = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        return datos.conContexto(
                sistema,
                dsl -> preferencias
                        .ver(dsl, participanteId)
                        .map(PagoAutomaticoRepositorio.Preferencia::activo)
                        .orElse(false));
    }
}
