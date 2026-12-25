package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.ClasificacionPep.NivelRiesgo;
import bo.aportaya.cumplimiento.dominio.NivelDeDiligencia;
import bo.aportaya.cumplimiento.dominio.PeriodicidadDeRevision;
import bo.aportaya.cumplimiento.dominio.RequisitosDeNivel;
import bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.CasoLftRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DiligenciaRepositorio;
import bo.aportaya.cumplimiento.infraestructura.LimiteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-02 · Elevar el nivel de debida diligencia.
 *
 * <p>Subir de nivel es lo que desbloquea topes mas altos, asi que la puerta tiene que
 * ser exactamente igual de dura que los topes que abre. Cuatro razones la cierran:
 * documentacion incompleta, un PEP con una sola firma, una coincidencia de lista sin
 * resolver, y un destino que no es superior al actual.
 *
 * <p>Nunca baja de nivel. Bajar por la via de «elevar» dejaria a alguien con los
 * topes de un nivel que ya no le corresponde sin que nadie lo haya decidido.
 */
@Service
public class CU02ElevarDiligencia {

    private static final String SIN_DOCUMENTOS = "[]";

    private final Datos datos;
    private final DiligenciaRepositorio diligencias;
    private final CalificacionRiesgoRepositorio calificaciones;
    private final DeclaracionPepRepositorio declaraciones;
    private final CasoLftRepositorio casos;
    private final LimiteRepositorio limites;
    private final Outbox outbox;
    private final Reloj reloj;
    private final RequisitosDeNivel requisitos;
    private final PeriodicidadDeRevision periodicidad;

    public CU02ElevarDiligencia(
            Datos datos,
            DiligenciaRepositorio diligencias,
            CalificacionRiesgoRepositorio calificaciones,
            DeclaracionPepRepositorio declaraciones,
            CasoLftRepositorio casos,
            LimiteRepositorio limites,
            Outbox outbox,
            Reloj reloj,
            RequisitosDeNivel requisitos,
            PeriodicidadDeRevision periodicidad) {
        this.datos = datos;
        this.diligencias = diligencias;
        this.calificaciones = calificaciones;
        this.declaraciones = declaraciones;
        this.casos = casos;
        this.limites = limites;
        this.outbox = outbox;
        this.reloj = reloj;
        this.requisitos = requisitos;
        this.periodicidad = periodicidad;
    }

    @Transactional
    public SalidaDiligencia ejecutar(EntradaDiligencia entrada, ContextoSesion ctx) {
        NivelDeDiligencia destino = NivelDeDiligencia.valueOf(entrada.nivelDestino());
        return datos.conContexto(ctx, dsl -> {
            // AP-CU02-04. Se compara contra la calificacion vigente, que es la que
            // manda: el tipo de la diligencia puede ir por detras mientras se tramita.
            // REV-6 R6-10: se lee para cambiar (candado por persona + FOR UPDATE): una autodeclaracion PEP
            // (CU-03) simultanea espera, y no decide con un dato viejo.
            var vigente = calificaciones.vigenteParaCambiar(dsl, entrada.usuarioId());
            // REV-6 R6-12: el instante se toma DESPUES del candado (nunca antes del inicio de la vigente): con la hora
            // de entrada, quien espero cerraba la vigente que abrio el otro con un fin anterior a su inicio (500).
            OffsetDateTime ahora =
                    CalificacionRiesgoRepositorio.instanteDeCambio(reloj.ahora().atOffset(ZoneOffset.UTC), vigente);
            NivelDeDiligencia actual = vigente.map(c -> NivelDeDiligencia.valueOf(c.nivelDdRequerido()))
                    .orElse(NivelDeDiligencia.SIMPLIFICADA);
            if (!destino.esSuperiorA(actual)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(2, 4),
                        "El nivel " + destino + " no es superior al actual (" + actual + "): esto no eleva nada.");
            }

            // AP-CU02-03. Una coincidencia sin resolver congela el ascenso: subirle
            // los topes a quien esta bajo investigacion es exactamente al reves.
            if (casos.hayCasoAbiertoDe(dsl, entrada.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(2, 3),
                        "Hay una coincidencia de lista sin resolver: el nivel no sube hasta que se cierre.");
            }

            // AP-CU02-01.
            List<String> faltantes = requisitos.faltantes(destino, entrada.tiposDeDocumento());
            if (!faltantes.isEmpty()) {
                UUID observada = abrirOElevar(dsl, entrada.usuarioId(), destino, "OBSERVADA", ahora);
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "cumplimiento.diligencia_observada",
                                "debida_diligencia",
                                observada,
                                Map.of(
                                        "usuarioId", entrada.usuarioId().toString(),
                                        "faltantes", String.join(",", faltantes)),
                                UUID.fromString(ctx.traza().id())));
                return new SalidaDiligencia(observada, "OBSERVADA", faltantes, List.of());
            }

            // AP-CU02-02 · R-UIF-10 (cuatro ojos reales, dec6). La primera firma es la del actor del token: nadie
            // se aprueba a si mismo por el cuerpo. Un PEP no se completa aca: queda esperando a OTRA persona
            // (confirmarSegundaRevisionDiligencia). La base lo vuelve a comprobar con tg_ddd_pep y ck_ddd_cuatro_ojos.
            boolean esPep = declaraciones.esPepVigente(dsl, entrada.usuarioId());
            if (esPep) {
                // Un reintento, o un segundo analista que vuelve a pedir lo mismo, no cambia ni quien firmo
                // primero ni el nivel que esa firma aprobo.
                var esperando =
                        diligencias.vigenteDe(dsl, entrada.usuarioId()).filter(d -> "PENDIENTE_2DA".equals(d.estado()));
                if (esperando.isPresent()) {
                    return new SalidaDiligencia(esperando.get().id(), "PENDIENTE_2DA", List.of(), List.of());
                }
                UUID pendiente = abrirOElevar(dsl, entrada.usuarioId(), destino, "EN_PROCESO", ahora);
                diligencias.esperarSegundaRevision(dsl, pendiente, ctx.usuarioId());
                return new SalidaDiligencia(pendiente, "PENDIENTE_2DA", List.of(), List.of());
            }
            UUID diligenciaId = abrirOElevar(dsl, entrada.usuarioId(), destino, "EN_PROCESO", ahora);
            diligencias.completar(dsl, diligenciaId, ctx.usuarioId(), ahora);
            return completarYPublicar(
                    dsl, ctx, entrada.usuarioId(), diligenciaId, destino, false, ctx.usuarioId(), ahora);
        });
    }

    /**
     * Cierra la diligencia ya firmada: cierra la calificacion vigente, abre la nueva, y publica los topes que
     * se desbloquean. Lo comparten la elevacion de quien no es PEP y la segunda revision de un PEP.
     */
    SalidaDiligencia completarYPublicar(
            org.jooq.DSLContext dsl,
            ContextoSesion ctx,
            UUID usuarioId,
            UUID diligenciaId,
            NivelDeDiligencia destino,
            boolean esPep,
            UUID aprobadaPor,
            OffsetDateTime ahora) {
        {
            // R-UIF-11: cerrar antes de abrir, siempre en ese orden.
            NivelRiesgo riesgo = esPep ? NivelRiesgo.ALTO : NivelRiesgo.MEDIO;
            calificaciones.cerrarVigente(dsl, usuarioId, ahora);
            calificaciones.calificar(
                    dsl,
                    usuarioId,
                    riesgo.name(),
                    destino.name(),
                    periodicidad.mesesPara(riesgo),
                    BigDecimal.ZERO,
                    Optional.of(aprobadaPor),
                    "Elevacion a " + destino,
                    ahora);

            List<TopeNuevo> nuevos = limites.vigentesPara(dsl, destino.name(), ahora.toLocalDate()).stream()
                    .map(t -> new TopeNuevo(
                            t.concepto(),
                            t.montoMaximo() == null ? null : t.montoMaximo().toPlainString(),
                            // EJEC-7b (B-10, regla 91.1.2): la moneda del tope sale del catalogo, no se supone.
                            t.moneda(),
                            t.ventana()))
                    .toList();

            // Lo escucha nucleo-financiero para poner el nivel de la cuenta. Dice el nivel y no por que se elevo: ni el
            // riesgo
            // ni la condicion que lo motivo salen de este servicio.
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "cumplimiento.diligencia_elevada",
                            "debida_diligencia",
                            diligenciaId,
                            Map.of("usuarioId", usuarioId.toString(), "nivel", destino.name()),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaDiligencia(diligenciaId, "COMPLETA", List.of(), nuevos);
        }
    }

    private static final java.util.Set<String> TERMINADAS = java.util.Set.of("COMPLETA", "RECHAZADA", "VENCIDA");

    private UUID abrirOElevar(
            org.jooq.DSLContext dsl, UUID usuarioId, NivelDeDiligencia destino, String estado, OffsetDateTime ahora) {
        // REV-6 R6-11 (mismo criterio que R6-09 en CU-03): se eleva SOLO la diligencia vigente y solo si sigue en
        // curso.
        // `elevarTipo` cambiaba el tipo de TODAS las de la persona: con una COMPLETA vieja de un solo revisor y PEP
        // vigente, el trigger tg_ddd_pep (R-UIF-10) la rechazaba y la elevacion del analista respondia 500. Una
        // diligencia terminada no se reetiqueta: se abre una nueva con su propio proceso.
        var existente = diligencias.vigenteDe(dsl, usuarioId);
        if (existente.isPresent() && !TERMINADAS.contains(existente.get().estado())) {
            diligencias.elevarTipoDe(dsl, existente.get().id(), destino.name());
            return existente.get().id();
        }
        return diligencias.abrir(dsl, usuarioId, destino.name(), estado, SIN_DOCUMENTOS, SIN_DOCUMENTOS, ahora);
    }

    public record EntradaDiligencia(
            ClaveIdempotencia clave, UUID usuarioId, String nivelDestino, List<String> tiposDeDocumento
            // dec6: sin aprobadaPor ni segundaRevisionPor. El aprobador es el actor del token.
            ) {}

    public record SalidaDiligencia(
            UUID diligenciaId, String estado, List<String> faltantes, List<TopeNuevo> limitesNuevos) {}

    /** @param moneda ISO-4217 de {@code monto}, la de {@code catalogo.limite_operativo_billetera} (NOT NULL) */
    public record TopeNuevo(String concepto, String monto, String moneda, String ventana) {}
}
