package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio.RegistroEvento;
import bo.aportaya.auditoria.web.generado.modelo.EventoBitacora;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeBitacora;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Caso de uso: consulta la bitacora inmutable del sistema (comun.bitacora_evento).
 * Registro append-only encadenado por hash SHA-256 para auditoria y cumplimiento regulatorio.
 */
@Service
public class ConsultarBitacora {

    /** Lo que Cumplimiento no comparte con las demas areas (deber de reserva): se ve solo con su permiso. */
    static final java.util.Set<String> RESERVADAS = java.util.Set.of("cribado_contraparte", "freno_de_salidas");

    private final Datos datos;
    private final BitacoraRepositorio bitacoraRepositorio;
    private final ObjectMapper mapper;

    public ConsultarBitacora(Datos datos, BitacoraRepositorio bitacoraRepositorio, ObjectMapper mapper) {
        this.datos = datos;
        this.bitacoraRepositorio = bitacoraRepositorio;
        this.mapper = mapper;
    }

    /** D9 (H7.S5.M2 fila 27): una fila de rastro por actor listado, misma transaccion; sin origen no se lee. */
    @Transactional
    public PaginaDeBitacora listar(
            String entidad,
            String accion,
            UUID actorUsuarioId,
            OffsetDateTime desde,
            OffsetDateTime hasta,
            Integer limiteParam,
            OffsetDateTime antesDe,
            UUID antesDeId,
            ContextoSesion ctx,
            String ipOrigen,
            boolean veLoReservado) {
        exigirOrigen(ipOrigen);
        int limite = limiteParam != null ? Math.min(Math.max(limiteParam, 1), 100) : 25;

        List<RegistroEvento> registros = datos.conContexto(ctx, dsl -> {
            List<RegistroEvento> leidos = bitacoraRepositorio.listar(
                    dsl, entidad, accion, actorUsuarioId, desde, hasta, antesDe, antesDeId, limite);
            leidos.stream()
                    .map(RegistroEvento::actorUsuarioId)
                    .filter(java.util.Objects::nonNull)
                    .distinct()
                    .forEach(actor -> rastro(dsl, ctx, actor, ipOrigen));
            return leidos;
        });

        List<EventoBitacora> items =
                registros.stream().map(r -> aEventoBitacora(r, veLoReservado)).toList();

        PaginaDeBitacora pagina = new PaginaDeBitacora(items);
        if (registros.size() == limite) {
            RegistroEvento ultimo = registros.get(registros.size() - 1);
            pagina.setProximoAntesDe(ultimo.fechaHora());
            pagina.setProximoAntesDeId(ultimo.id());
        }
        pagina.setTotalAproximado(items.size());
        return pagina;
    }

    @Transactional
    public Optional<EventoBitacora> buscarPorId(UUID id, ContextoSesion ctx, String ipOrigen, boolean veLoReservado) {
        exigirOrigen(ipOrigen);
        return datos.conContexto(ctx, dsl -> {
                    Optional<RegistroEvento> leido = bitacoraRepositorio.buscarPorId(dsl, id);
                    leido.map(RegistroEvento::actorUsuarioId).ifPresent(actor -> rastro(dsl, ctx, actor, ipOrigen));
                    return leido;
                })
                .map(r -> aEventoBitacora(r, veLoReservado));
    }

    /** Sin origen de la peticion no se lee, haya o no actores en la pagina: el rastro no depende del contenido. */
    private static void exigirOrigen(String ipOrigen) {
        if (ipOrigen == null || ipOrigen.isBlank()) {
            throw new IllegalArgumentException("La lectura de la bitacora exige el origen de la peticion.");
        }
    }

    private static void rastro(org.jooq.DSLContext dsl, ContextoSesion ctx, UUID actor, String ipOrigen) {
        RastroDeLectura.registrar(
                dsl,
                ctx.usuarioId(),
                actor,
                "FICHA_PARTICIPANTE",
                "CU-58: consulta de la bitacora de auditoria (AUDITORIA_LEER)",
                ipOrigen,
                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
    }

    private EventoBitacora aEventoBitacora(RegistroEvento r, boolean veLoReservado) {
        EventoBitacora e = new EventoBitacora(
                r.id(),
                r.secuencia(),
                r.entidad(),
                r.entidadId(),
                r.accion(),
                r.origen(),
                r.correlationId(),
                r.hashRegistro(),
                r.fechaHora());
        e.setHashAnterior(r.hashAnterior());
        if (RESERVADAS.contains(r.entidad()) && !veLoReservado) {
            return e; // que hubo un hecho y cuando, para que la cadena se vea entera; ni quien, ni que, ni por que
        }
        e.setActorUsuarioId(r.actorUsuarioId());
        e.setActorRol(r.actorRol());
        e.setIpOrigen(r.ipOrigen());
        e.setAgenteUsuario(r.agenteUsuario());
        e.setValorAnterior(parsearJson(r.valorAnteriorJson()));
        e.setValorNuevo(parsearJson(r.valorNuevoJson()));
        e.setCamposModificados(r.camposModificados());
        e.setMotivo(r.motivo());
        return e;
    }

    private Object parsearJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return mapper.readValue(json, Object.class);
        } catch (Exception ex) {
            return json;
        }
    }
}
