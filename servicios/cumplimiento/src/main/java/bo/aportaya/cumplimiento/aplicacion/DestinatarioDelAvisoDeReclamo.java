package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.DestinatarioDeReclamo;
import bo.aportaya.cumplimiento.infraestructura.DestinatarioDeReclamoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A quien avisar de una novedad de su reclamo. Lo pregunta {@code notificaciones}; la lectura deja rastro (regla 90.2.7). */
@Service
public class DestinatarioDelAvisoDeReclamo {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000053");

    private final Datos datos;
    private final DestinatarioDeReclamoRepositorio reclamos;
    private final Reloj reloj;

    public DestinatarioDelAvisoDeReclamo(Datos datos, DestinatarioDeReclamoRepositorio reclamos, Reloj reloj) {
        this.datos = datos;
        this.reclamos = reclamos;
        this.reloj = reloj;
    }

    @Transactional
    public Optional<DestinatarioDeReclamo> de(
            UUID agregadoId, boolean esInstancia, ContextoSesion quienPregunta, String ip) {
        // Como sistema: la politica de fila del reclamo es de su titular, y quien pregunta es otro servicio.
        var ctx = ContextoSesion.deSistema(PROCESO, quienPregunta.traza());
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), Reloj.ZONA);
        return datos.conContexto(ctx, dsl -> {
            var hallado = esInstancia ? reclamos.deLaInstancia(dsl, agregadoId) : reclamos.delReclamo(dsl, agregadoId);
            hallado.ifPresent(d -> RastroDeLectura.registrar(
                    dsl,
                    quienPregunta.usuarioId(),
                    d.usuarioId(),
                    "FICHA_PARTICIPANTE",
                    "CU-52: aviso de una novedad del reclamo (SERVICIO_NOTIFICACIONES)",
                    ip,
                    ahora));
            return hallado;
        });
    }
}
