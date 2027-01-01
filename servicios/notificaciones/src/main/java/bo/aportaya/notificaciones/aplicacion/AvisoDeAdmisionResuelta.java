package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-68 · quien pidio entrar a un grupo se entera del resultado en su bandeja. El texto del rechazo es neutro: ni
 * puntaje, ni motivos, ni quien decidio.
 */
@Service
public class AvisoDeAdmisionResuelta {

    static final String CONSUMIDOR = "notificaciones.admision_resuelta";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000068");

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion despacho;
    private final GruposParaAvisos grupos;
    private final Consumidos consumidos = new Consumidos("notificaciones");

    public AvisoDeAdmisionResuelta(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion despacho,
            GruposParaAvisos grupos) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.despacho = despacho;
        this.grupos = grupos;
    }

    /** Verdadero si nacio el aviso; falso si el evento se repite o el grupo no existe. */
    @Transactional
    public boolean avisar(UUID eventoId, UUID grupoId, UUID persona, boolean aceptada, UUID correlacion) {
        // La pregunta va antes de escribir: si grupos no contesta, el mensaje se reintenta.
        var grupo = grupos.grupo(grupoId, correlacion);
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
        String tipo = aceptada ? "ADMISION_ACEPTADA" : "ADMISION_NO_ACEPTADA";
        UUID evento = datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return null;
            }
            return notificaciones
                    .eventoPorTipo(dsl, tipo)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(80, 1), "El evento " + tipo + " no esta en el catalogo."));
        });
        if (evento == null || grupo.isEmpty()) {
            return false;
        }
        var texto = Map.of("grupo", grupo.get().nombre());
        despacho.ejecutar(
                new EntradaDespacho(evento, persona, "IN_APP", tipo + "_IN_APP", texto, true, eventoId + ":" + persona),
                ctx);
        return true;
    }
}
