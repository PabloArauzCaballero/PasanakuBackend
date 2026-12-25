package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.AlcanceDelIncidente;
import bo.aportaya.cumplimiento.dominio.AvisoPorOtroMedio;
import bo.aportaya.cumplimiento.dominio.CierreDelAviso;
import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos;
import bo.aportaya.cumplimiento.dominio.EstimacionDeAfectados;
import bo.aportaya.cumplimiento.dominio.PersonaAfectada;
import bo.aportaya.cumplimiento.infraestructura.AfectadosRepositorio;
import bo.aportaya.cumplimiento.infraestructura.AfectadosRepositorio.Lista;
import bo.aportaya.cumplimiento.infraestructura.CierreDelAvisoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.EstimacionesRepositorio;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-55 · avisarles a las personas cuyos datos toco un incidente (R-SEG-21).
 *
 * <p>Seguridad carga a quienes afecto y <b>otra persona</b> lo confirma. Recien ahi sale un evento por persona, en la misma
 * transaccion; {@code notificaciones} guarda cada aviso y devuelve su constancia ({@link AnotarAvisoAlAfectado}). El incidente
 * queda notificado cuando las constancias dicen que le llego a todos ({@link CU55CerrarElAviso}), no cuando alguien lo marca.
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
    private final CierreDelAvisoRepositorio cierres;
    private final CU55CerrarElAviso cierre;
    private final EstimacionesRepositorio estimaciones;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Duration espera;

    /** @param espera pasado este tiempo sin constancia, la persona se muestra como «no le llego». No es un plazo legal. */
    public CU55AvisarALosAfectados(
            Datos datos,
            IncidenteSeguridadRepositorio incidentes,
            AfectadosRepositorio afectados,
            CierreDelAvisoRepositorio cierres,
            CU55CerrarElAviso cierre,
            EstimacionesRepositorio estimaciones,
            Outbox outbox,
            Reloj reloj,
            @Value("${cumplimiento.incidentes.espera-del-aviso}") Duration espera) {
        this.datos = datos;
        this.incidentes = incidentes;
        this.afectados = afectados;
        this.cierres = cierres;
        this.cierre = cierre;
        this.estimaciones = estimaciones;
        this.outbox = outbox;
        this.reloj = reloj;
        this.espera = espera;
    }

    @Transactional
    public ListaCargada cargar(UUID incidenteId, List<UUID> usuarios, AlcanceDelIncidente alcance, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var incidente = cierre.conDatosPersonales(dsl, incidenteId);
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
            var incidente = cierre.conDatosPersonales(dsl, incidenteId);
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
                // Si era lo unico que faltaba resolver, ya no hay nada que esperar.
                cierre.siLeLlegoATodos(dsl, incidente, ctx);
                return null;
            }
            cierre.reabrir(dsl, incidente, "Se confirmaron mas afectados", ctx);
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

    /** A quien ya figura «no le llego» le aviso una persona. No cierra nada: eso lo confirma otra ({@link CU55CerrarElAviso}). */
    @Transactional
    public void avisadoPorOtroMedio(UUID incidenteId, UUID usuarioId, AvisoPorOtroMedio aviso, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            var incidente = cierre.conDatosPersonales(dsl, incidenteId);
            boolean fechaPosible =
                    !aviso.cuando().isAfter(ahora()) && !aviso.cuando().isBefore(incidente.detectadoEn());
            UUID fila = Optional.of(incidenteId)
                    .filter(i -> fechaPosible)
                    .flatMap(i -> afectados.anotarAvisoAMano(
                            dsl, i, usuarioId, aviso, ctx.usuarioId(), ahora().minus(espera)))
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(55, 9),
                            "No figura como «no le llego» en este incidente, o la fecha no puede ser."));
            cierres.anotarOtroMedio(dsl, fila, aviso, ctx, ahora());
            return null;
        });
    }

    @Transactional(readOnly = true)
    public EstadoDelAviso consultar(UUID incidenteId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var incidente = incidentes.leer(dsl, incidenteId).orElseThrow(CU55CerrarElAviso::noExiste);
            ConteoDeAvisos conteo = cierre.contar(dsl, incidente);
            return new EstadoDelAviso(
                    incidente.id(),
                    incidente.codigo(),
                    conteo.situacion(
                            incidente.datosPersonalesAfectados(),
                            incidente.notificadoEn().isPresent()),
                    conteo,
                    incidente.notificadoEn(),
                    incidente.notificadoEn().isEmpty() && conteo.sePuedePedirElCierre(),
                    !afectados.avisoAMano(dsl, incidenteId, ctx.usuarioId()),
                    estimaciones.ultimas(dsl, incidenteId),
                    cierres.ultimo(dsl, incidenteId, incidente.notificadoEn().isEmpty() ? "PEDIDO" : "CONFIRMADO")
                            .filter(c -> incidente.notificadoEn().isEmpty() || c.esDeEstosAfectados(conteo)),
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
            boolean sePuedePedirElCierre,
            boolean noAvisoAMano,
            List<EstimacionDeAfectados> estimaciones,
            Optional<CierreDelAviso> cierre,
            Optional<ListaCargada> porConfirmar) {}
}
