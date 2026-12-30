package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.CambioDeAcceso;
import bo.aportaya.aportes.infraestructura.AccesosParaRecargo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** R-GRP-26 · anota lo que identidad avisa de una cuenta, para no sumar recargo mientras este suspendida. */
@Service
public class RegistrarAccesoParaRecargo {

    static final String CONSUMIDOR = "aportes.cambio-de-acceso";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000226");

    private final Datos datos;
    private final Reloj reloj;
    private final AccesosParaRecargo accesos = new AccesosParaRecargo();
    private final Consumidos consumidos = new Consumidos("aportes");

    private final AnularRecargosDeLaSuspension anular;

    public RegistrarAccesoParaRecargo(Datos datos, Reloj reloj, AnularRecargosDeLaSuspension anular) {
        this.anular = anular;
        this.datos = datos;
        this.reloj = reloj;
    }

    /** {@code true} si se anoto; {@code false} si ese aviso ya estaba. */
    @Transactional
    public boolean registrar(CambioDeAcceso cambio) {
        var ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(cambio.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            boolean anotado = consumidos.registrar(dsl, cambio.eventoId(), CONSUMIDOR)
                    && accesos.registrar(dsl, cambio, reloj.ahora().atOffset(ZoneOffset.UTC));
            if (anotado) {
                if (cambio.acceso() == CambioDeAcceso.Acceso.COMPLETO) {
                    anular.reponer(dsl, cambio.usuarioId(), cambio.correlationId());
                } else {
                    anular.desde(dsl, cambio.usuarioId(), cambio.desde(), cambio.correlationId());
                }
            }
            return anotado;
        });
    }
}
