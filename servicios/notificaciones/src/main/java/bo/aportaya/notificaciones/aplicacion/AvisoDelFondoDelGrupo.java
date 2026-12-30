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
 * ADR-056 · el fondo del grupo no alcanzo, esta bajo su minimo o su cierre se freno: se avisa en la bandeja a cada
 * integrante, sin decir quien debe ni cuanto. Tesoreria se entera por la alarma ALR-85. Esos hechos solo existen con el
 * modelo A encendido.
 */
@Service
public class AvisoDelFondoDelGrupo {

    static final String EVENTO_NOTIFICABLE = "FONDO_DEL_GRUPO_EN_ATENCION";
    static final String PLANTILLA = "FONDO_DEL_GRUPO_EN_ATENCION_IN_APP";
    static final String CONSUMIDOR = "notificaciones.fondo_del_grupo";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000056");

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion despacho;
    private final GruposParaAvisos grupos;
    private final Consumidos consumidos = new Consumidos("notificaciones");

    public AvisoDelFondoDelGrupo(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion despacho,
            GruposParaAvisos grupos) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.despacho = despacho;
        this.grupos = grupos;
    }

    /** Cuantos integrantes recibieron el aviso; cero si el evento se repite o el grupo no existe. */
    @Transactional
    public int avisar(UUID eventoId, UUID grupoId, UUID correlacion) {
        // La pregunta va antes de escribir: si grupos no contesta, el mensaje se reintenta.
        var grupo = grupos.grupo(grupoId, correlacion);
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
        UUID evento = datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return null;
            }
            return notificaciones
                    .eventoPorTipo(dsl, EVENTO_NOTIFICABLE)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(80, 1), "El evento " + EVENTO_NOTIFICABLE + " no esta en el catalogo."));
        });
        if (evento == null || grupo.isEmpty()) {
            return 0;
        }
        var texto = Map.of("grupo", grupo.get().nombre());
        var personas = grupo.get().integrantes().stream()
                .map(GruposParaAvisos.Integrante::usuarioId)
                .distinct()
                .toList();
        for (UUID persona : personas) {
            despacho.ejecutar(
                    new EntradaDespacho(evento, persona, "IN_APP", PLANTILLA, texto, true, eventoId + ":" + persona),
                    ctx);
        }
        return personas.size();
    }
}
