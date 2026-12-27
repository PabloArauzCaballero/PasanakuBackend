package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.EtapaDeIncidente;
import bo.aportaya.auditoria.dominio.HechoGrave;
import bo.aportaya.auditoria.dominio.IncidenteOperativo;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.GestionDeIncidentesRepositorio;
import bo.aportaya.auditoria.infraestructura.GestionDeIncidentesRepositorio.Declaracion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-159 · Declare an operational incident and move it one stage at a time, each step in the chained bitacora.
 *
 * <p>The change and its bitacora row share one transaction: a stage that moved without its trace, or a trace of a
 * move that did not happen, cannot exist. The bitacora stores ids, stages and the note, never personal data.
 */
@Service
public class CU159GestionarIncidente {

    static final CodigoError ETAPA_NO_ADMITIDA = CodigoError.de(159, 1);
    static final CodigoError CAUSA_RAIZ_REQUERIDA = CodigoError.de(159, 2);
    static final CodigoError INCIDENTE_CAMBIO_DE_ETAPA = CodigoError.de(159, 3);
    static final CodigoError INCIDENTE_INEXISTENTE = CodigoError.de(159, 4);

    private static final String ENTIDAD = "incidente_operativo";
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT);

    public record Declarar(String titulo, String severidad, String sistemaAfectado, String descripcion, int impacto) {}

    public record Avanzar(
            String desde, String hacia, String nota, Optional<String> causaRaiz, Optional<String> acciones) {}

    private final Datos datos;
    private final GestionDeIncidentesRepositorio incidentes;
    private final BitacoraRepositorio bitacora;
    private final Reloj reloj;
    private final ObjectMapper mapper;

    public CU159GestionarIncidente(
            Datos datos,
            GestionDeIncidentesRepositorio incidentes,
            BitacoraRepositorio bitacora,
            Reloj reloj,
            ObjectMapper mapper) {
        this.datos = datos;
        this.incidentes = incidentes;
        this.bitacora = bitacora;
        this.reloj = reloj;
        this.mapper = mapper;
    }

    @Transactional
    public IncidenteOperativo declarar(Declarar d, ContextoSesion ctx) {
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        String codigo = codigoNuevo(ahora);
        return datos.conContexto(ctx, dsl -> {
            IncidenteOperativo nuevo = incidentes.declarar(
                    dsl,
                    new Declaracion(
                            codigo, d.titulo(), d.severidad(), d.sistemaAfectado(), d.descripcion(), d.impacto()),
                    ahora);
            rastro(
                    dsl,
                    nuevo.id(),
                    "CREACION",
                    ctx,
                    null,
                    Map.of("estado", nuevo.estado(), "codigo", codigo),
                    null,
                    ahora);
            return nuevo;
        });
    }

    /** Lo que detecto el sistema, en la transaccion de quien lo recibe. Vacio si ese hecho ya tiene uno sin resolver. */
    Optional<IncidenteOperativo> declararDetectado(
            org.jooq.DSLContext dsl, HechoGrave hecho, UUID agregadoId, ContextoSesion ctx) {
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        String codigo = codigoNuevo(ahora);
        var nuevo = incidentes.declararDetectado(
                dsl,
                new Declaracion(
                        codigo,
                        hecho.titulo(),
                        hecho.severidad(),
                        hecho.sistema(),
                        hecho.descripcion() + " Registro: " + agregadoId + ".",
                        0),
                hecho.evento(),
                agregadoId,
                ahora);
        // Lo abrio un proceso: la bitacora lo dice sin persona. El usuario del proceso no existe en identidad.
        nuevo.ifPresent(i -> bitacora.registrarCambioDeAcceso(
                dsl,
                new BitacoraRepositorio.CambioDeAcceso(
                        ENTIDAD,
                        i.id(),
                        "CREACION",
                        null,
                        ctx.rol(),
                        "TAREA_PROGRAMADA",
                        correlacion(ctx),
                        json(Map.of("estado", i.estado(), "codigo", codigo, "origen", hecho.evento())),
                        null,
                        ahora)));
        return nuevo;
    }

    /** INC-YYYYMMDD-XXXX: readable on a call; the 4 hex chars only need to separate incidents of the same day. */
    private static String codigoNuevo(OffsetDateTime ahora) {
        return "INC-" + DIA.format(ahora) + "-"
                + UUID.randomUUID().toString().substring(0, 4).toUpperCase(Locale.ROOT);
    }

    @Transactional
    public IncidenteOperativo avanzar(UUID id, Avanzar a, ContextoSesion ctx) {
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var situacion = incidentes.situacion(dsl, id).orElseThrow(() -> new IncidenteInexistente());
            boolean hayCausa = situacion.tieneCausaRaiz() || a.causaRaiz().isPresent();
            EtapaDeIncidente.evaluar(a.desde(), a.hacia(), hayCausa).ifPresent(r -> {
                throw switch (r) {
                    case ETAPA_NO_ADMITIDA ->
                        new ErrorDeNegocio(
                                ETAPA_NO_ADMITIDA,
                                "Solo se puede pasar a la etapa siguiente.",
                                Map.of("desde", a.desde()));
                    case CAUSA_RAIZ_REQUERIDA ->
                        new ErrorDeNegocio(
                                CAUSA_RAIZ_REQUERIDA,
                                "Para pasar a post mortem hace falta la causa raíz.",
                                Map.of("campo", "causaRaiz"));
                };
            });
            IncidenteOperativo movido = incidentes
                    .avanzar(dsl, id, a.desde(), a.hacia(), a.causaRaiz(), a.acciones(), ahora)
                    .orElseThrow(() -> new ConflictoDeEstado(
                            INCIDENTE_CAMBIO_DE_ETAPA,
                            "Otra persona movió este incidente. Recargá para ver su etapa actual.",
                            Map.of("etapaActual", situacion.estado())));
            rastro(
                    dsl,
                    id,
                    "CAMBIO_ESTADO",
                    ctx,
                    Map.of("estado", a.desde()),
                    Map.of("estado", a.hacia()),
                    a.nota(),
                    ahora);
            return movido;
        });
    }

    private void rastro(
            org.jooq.DSLContext dsl,
            UUID id,
            String accion,
            ContextoSesion ctx,
            Map<String, Object> antes,
            Map<String, Object> despues,
            String nota,
            OffsetDateTime ahora) {
        bitacora.registrarCambioDeCatalogo(
                dsl,
                ENTIDAD,
                id,
                accion,
                ctx.usuarioId(),
                ctx.rol(),
                correlacion(ctx),
                json(antes),
                json(despues),
                nota,
                ahora);
    }

    private static UUID correlacion(ContextoSesion ctx) {
        try {
            return UUID.fromString(ctx.traza().id());
        } catch (IllegalArgumentException noEsUuid) {
            return UUID.nameUUIDFromBytes(ctx.traza().id().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    private String json(Map<String, Object> valor) {
        if (valor == null) {
            return null;
        }
        try {
            return mapper.writeValueAsString(new LinkedHashMap<>(valor));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo serializar el rastro", e);
        }
    }

    /** 404 with its AP-CU159-04: the id names no incident. */
    static final class IncidenteInexistente extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        IncidenteInexistente() {
            super(INCIDENTE_INEXISTENTE, "No existe ese incidente.");
        }

        @Override
        public int estadoHttp() {
            return 404;
        }
    }
}
