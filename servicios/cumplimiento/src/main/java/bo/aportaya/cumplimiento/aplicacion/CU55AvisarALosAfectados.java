package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.AlcanceDelIncidente;
import bo.aportaya.cumplimiento.dominio.AvisoPorOtroMedio;
import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos;
import bo.aportaya.cumplimiento.dominio.PersonaAfectada;
import bo.aportaya.cumplimiento.infraestructura.AfectadosRepositorio;
import bo.aportaya.cumplimiento.infraestructura.AfectadosRepositorio.Lista;
import bo.aportaya.cumplimiento.infraestructura.IncidenteSeguridadRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-55 · avisarles a las personas cuyos datos toco un incidente (R-SEG-21).
 *
 * <p>Seguridad carga a quienes afecto y <b>otra persona</b> lo confirma. Recien ahi sale un evento por persona, en la misma
 * transaccion; {@code notificaciones} guarda cada aviso y devuelve su constancia ({@link AnotarAvisoAlAfectado}). El incidente
 * queda notificado cuando las constancias dicen que le llego a todos, no cuando alguien lo marca.
 */
@Service
public class CU55AvisarALosAfectados {

    private static final String JUSTIFICACION = "CU-55: afectados por un incidente de seguridad";

    /** Las del contrato ({@code listarAfectados}). */
    private static final Set<String> SITUACIONES =
            Set.of("POR_CONFIRMAR", "EN_CAMINO", "SIN_ENTREGAR", "AVISADO", "POR_OTRO_MEDIO");

    private final Datos datos;
    private final IncidenteSeguridadRepositorio incidentes;
    private final AfectadosRepositorio afectados;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Duration espera;

    /** @param espera pasado este tiempo sin constancia, la persona se muestra como «no le llego». No es un plazo legal. */
    public CU55AvisarALosAfectados(
            Datos datos,
            IncidenteSeguridadRepositorio incidentes,
            AfectadosRepositorio afectados,
            Outbox outbox,
            Reloj reloj,
            @Value("${cumplimiento.incidentes.espera-del-aviso}") Duration espera) {
        this.datos = datos;
        this.incidentes = incidentes;
        this.afectados = afectados;
        this.outbox = outbox;
        this.reloj = reloj;
        this.espera = espera;
    }

    @Transactional
    public ListaCargada cargar(UUID incidenteId, List<UUID> usuarios, AlcanceDelIncidente alcance, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var incidente = conDatosPersonales(dsl, incidenteId);
            if (usuarios.isEmpty() || new HashSet<>(usuarios).size() != usuarios.size()) {
                throw new ErrorDeNegocio(CodigoError.de(55, 5), "La lista esta vacia o repite a alguien.");
            }
            if (alcance.desde()
                    .filter(d -> d.isAfter(dia(incidente.detectadoEn())))
                    .isPresent()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(55, 5), "Los datos no pudieron exponerse despues de detectado el incidente.");
            }
            OffsetDateTime ahora = ahora();
            try {
                UUID lista = afectados.cargar(dsl, incidenteId, usuarios, alcance, ctx.usuarioId(), ahora);
                return new ListaCargada(lista, usuarios.size(), alcance, ctx.usuarioId(), ahora, false);
            } catch (org.jooq.exception.IntegrityConstraintViolationException
                    | org.springframework.dao.DataIntegrityViolationException rechazo) {
                throw new ErrorDeNegocio(
                        CodigoError.de(55, 5),
                        "La lista nombra a quien no existe o a quien ya estaba, o hay otra sin confirmar.");
            }
        });
    }

    @Transactional
    public void resolver(UUID incidenteId, UUID listaId, boolean confirma, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            var incidente = conDatosPersonales(dsl, incidenteId);
            Lista lista = afectados
                    .porConfirmar(dsl, incidenteId)
                    .filter(l -> l.id().equals(listaId))
                    .orElseThrow(CU55AvisarALosAfectados::yaResuelta);
            if (confirma && lista.cargadaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(55, 7), "Quien carga la lista no la puede confirmar.");
            }
            if (!afectados.resolver(dsl, listaId, confirma ? "CONFIRMADA" : "DESCARTADA", ctx.usuarioId(), ahora())) {
                throw yaResuelta();
            }
            if (!confirma) {
                afectados.descartar(dsl, listaId);
                return null;
            }
            for (UUID persona : afectados.personasDe(dsl, listaId)) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "seguridad.titular_afectado",
                                "incidente_seguridad",
                                incidenteId,
                                Map.of(
                                        "usuarioId",
                                        persona.toString(),
                                        "codigo",
                                        incidente.codigo(),
                                        "datos",
                                        String.join(",", lista.alcance().tiposDeDato()),
                                        "desde",
                                        lista.alcance()
                                                .desde()
                                                .map(LocalDate::toString)
                                                .orElse("")),
                                UUID.fromString(ctx.traza().id())));
            }
            return null;
        });
    }

    /** A quien no tenia como recibirlo le aviso una persona. Si era el ultimo que faltaba, el incidente queda notificado. */
    @Transactional
    public void avisadoPorOtroMedio(UUID incidenteId, UUID usuarioId, AvisoPorOtroMedio aviso, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            var incidente = conDatosPersonales(dsl, incidenteId);
            if (aviso.cuando().isAfter(ahora())
                    || aviso.cuando().isBefore(incidente.detectadoEn())
                    || !afectados.anotarAvisoAMano(dsl, incidenteId, usuarioId, aviso, ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(55, 9),
                        "No es un afectado sin aviso de este incidente, o la fecha no puede ser.");
            }
            cerrarSiLeLlegoATodos(dsl, incidente, ctx);
            return null;
        });
    }

    /** Lo cierra una persona cuando a alguien no se le pudo avisar. Con todos avisados se cierra solo. */
    @Transactional
    public void cerrar(UUID incidenteId, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            var incidente = conDatosPersonales(dsl, incidenteId);
            ConteoDeAvisos conteo = afectados.contar(dsl, incidenteId, ahora().minus(espera));
            if (!conteo.sePuedeCerrar()) {
                throw new ErrorDeNegocio(CodigoError.de(55, 8), "Todavia no le llego a nadie, o hay avisos en camino.");
            }
            marcarNotificado(dsl, incidente, conteo, ctx);
            return null;
        });
    }

    /** Dentro de la transaccion de quien llama, con el incidente ya bloqueado. */
    void cerrarSiLeLlegoATodos(DSLContext dsl, IncidenteSeguridadRepositorio.Estado incidente, ContextoSesion ctx) {
        ConteoDeAvisos conteo = afectados.contar(dsl, incidente.id(), ahora().minus(espera));
        if (conteo.leLlegoATodos()) {
            marcarNotificado(dsl, incidente, conteo, ctx);
        }
    }

    @Transactional(readOnly = true)
    public EstadoDelAviso consultar(UUID incidenteId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var incidente = incidentes.leer(dsl, incidenteId).orElseThrow(CU55AvisarALosAfectados::noExiste);
            ConteoDeAvisos conteo = afectados.contar(dsl, incidenteId, ahora().minus(espera));
            return new EstadoDelAviso(
                    incidente.id(),
                    incidente.codigo(),
                    conteo.situacion(
                            incidente.datosPersonalesAfectados(),
                            incidente.notificadoEn().isPresent()),
                    conteo,
                    incidente.notificadoEn(),
                    incidente.notificadoEn().isEmpty() && conteo.sePuedeCerrar(),
                    afectados
                            .porConfirmar(dsl, incidenteId)
                            .map(l -> new ListaCargada(
                                    l.id(),
                                    l.cantidad(),
                                    l.alcance(),
                                    l.cargadaPor(),
                                    l.cargadaEn(),
                                    !l.cargadaPor().equals(ctx.usuarioId()))));
        });
    }

    /** Escribe el rastro, por eso no es de solo lectura: sin rastro no se muestra a nadie (regla 90.2.7). */
    @Transactional
    public List<PersonaAfectada> personas(
            UUID incidenteId,
            String situacion,
            Optional<UUID> despuesDe,
            int limite,
            String ipOrigen,
            ContextoSesion ctx) {
        if (!SITUACIONES.contains(situacion)) {
            throw new ErrorDeNegocio(CodigoError.de(55, 4), "Filtro de listado invalido: situacion desconocida.");
        }
        return datos.conContexto(ctx, dsl -> {
            OffsetDateTime ahora = ahora();
            List<PersonaAfectada> pagina = afectados.personas(
                    dsl, incidenteId, situacion, ahora.minus(espera), despuesDe.orElse(null), limite);
            pagina.forEach(a -> RastroDeLectura.registrar(
                    dsl, ctx.usuarioId(), a.usuarioId(), "FICHA_PARTICIPANTE", JUSTIFICACION, ipOrigen, ahora));
            return pagina;
        });
    }

    private void marcarNotificado(
            DSLContext dsl, IncidenteSeguridadRepositorio.Estado incidente, ConteoDeAvisos conteo, ContextoSesion ctx) {
        if (!incidentes.marcarNotificado(dsl, incidente.id(), ahora())) {
            return;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "seguridad.titulares_notificados",
                        "incidente_seguridad",
                        incidente.id(),
                        Map.of(
                                "codigo", incidente.codigo(),
                                "avisados", String.valueOf(conteo.avisados()),
                                "porOtroMedio", String.valueOf(conteo.porOtroMedio()),
                                "sinEntregar", String.valueOf(conteo.sinEntregar())),
                        UUID.fromString(ctx.traza().id())));
    }

    /** Toma el candado del incidente: carga, confirmacion y constancias van de a una. */
    private IncidenteSeguridadRepositorio.Estado conDatosPersonales(DSLContext dsl, UUID incidenteId) {
        var incidente = incidentes.estado(dsl, incidenteId).orElseThrow(CU55AvisarALosAfectados::noExiste);
        if (!incidente.datosPersonalesAfectados()) {
            // Avisar un incidente que no toco datos personales asusta sin motivo y gasta la credibilidad del canal.
            throw new ErrorDeNegocio(
                    CodigoError.de(55, 3), "Ese incidente no afecto datos personales: no hay a quien notificar.");
        }
        return incidente;
    }

    private static ErrorDeNegocio noExiste() {
        return new ErrorDeNegocio(CodigoError.de(55, 3), "Ese incidente no existe.");
    }

    private static ErrorDeNegocio yaResuelta() {
        return new ErrorDeNegocio(CodigoError.de(55, 6), "Esa lista ya se resolvio o no es de este incidente.");
    }

    private static LocalDate dia(OffsetDateTime cuando) {
        return cuando.atZoneSameInstant(Reloj.ZONA).toLocalDate();
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    public record ListaCargada(
            UUID listaId,
            int cantidad,
            AlcanceDelIncidente alcance,
            UUID cargadaPor,
            OffsetDateTime cargadaEn,
            boolean laPuedeConfirmar) {}

    public record EstadoDelAviso(
            UUID incidenteId,
            String codigo,
            ConteoDeAvisos.Situacion situacion,
            ConteoDeAvisos conteo,
            Optional<OffsetDateTime> notificadoEn,
            boolean sePuedeCerrar,
            Optional<ListaCargada> porConfirmar) {}
}
