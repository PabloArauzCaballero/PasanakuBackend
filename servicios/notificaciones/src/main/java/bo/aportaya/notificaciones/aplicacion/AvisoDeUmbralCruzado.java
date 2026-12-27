package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.puertos.PermisosVigentes;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-98, D4 · el correo a quien puso un umbral sobre un indicador, que pide auditoria con
 * {@code auditoria.umbral_cruzado}. Dice que indicador es y nada mas: sin valores. El tope de uno por dia lo pone
 * auditoria; aca el {@code event_id} se registra en la misma transaccion y la segunda entrega no manda nada. Antes de
 * mandar se le pregunta a identidad si la persona sigue viendo ese indicador; si no contesta, no sale.
 */
@Service
public class AvisoDeUmbralCruzado {

    public static final String TIPO_DEL_EVENTO = "auditoria.umbral_cruzado";
    static final String EVENTO_NOTIFICABLE = "UMBRAL_DE_INDICADOR_CRUZADO";
    static final String PLANTILLA = "UMBRAL_DE_INDICADOR_CRUZADO_CORREO";
    static final String CANAL = "CORREO";
    static final String CONSUMIDOR = "notificaciones.aviso_de_umbral";
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000098");

    public record Aviso(UUID personaId, String codigo, String nombre, List<String> requiereAlguno, UUID correlacion) {
        public Aviso {
            Objects.requireNonNull(personaId, "personaId");
            Objects.requireNonNull(correlacion, "correlacion");
            requiereAlguno = List.copyOf(Objects.requireNonNull(requiereAlguno, "requiereAlguno"));
            if (codigo == null || !codigo.matches("[A-Z0-9_]{1,40}")) {
                throw new IllegalArgumentException("codigo de indicador invalido");
            }
            if (nombre == null || nombre.isBlank() || nombre.length() > 200) {
                throw new IllegalArgumentException("nombre de indicador invalido");
            }
        }
    }

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion despacho;
    private final PermisosVigentes permisos;
    private final Consumidos consumidos = new Consumidos("notificaciones");

    public AvisoDeUmbralCruzado(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion despacho,
            PermisosVigentes permisos) {
        this.permisos = permisos;
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.despacho = despacho;
    }

    /** @return {@code false} si ese evento ya se habia despachado o si la persona ya no ve el indicador */
    @Transactional
    public boolean registrar(UUID eventoId, Aviso aviso) {
        Objects.requireNonNull(eventoId, "eventoId");
        // La pregunta va antes de la transaccion: si identidad no contesta, el mensaje se reintenta.
        boolean loVe = permisos.tieneAlguno(aviso.personaId(), aviso.requiereAlguno(), aviso.correlacion());
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(aviso.correlacion().toString()));
        UUID evento = datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return null;
            }
            return notificaciones
                    .eventoPorTipo(dsl, EVENTO_NOTIFICABLE)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(80, 1), "El evento " + EVENTO_NOTIFICABLE + " no esta en el catalogo."));
        });
        if (evento == null || !loVe) {
            return false;
        }
        var texto = Map.of("indicador", aviso.nombre() + " (" + aviso.codigo() + ")");
        despacho.ejecutar(
                new EntradaDespacho(evento, aviso.personaId(), CANAL, PLANTILLA, texto, true, eventoId.toString()),
                ctx);
        return true;
    }
}
