package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.ClasificacionPep;
import bo.aportaya.cumplimiento.dominio.ClasificacionPep.BeneficiarioFinal;
import bo.aportaya.cumplimiento.dominio.ClasificacionPep.Declaracion;
import bo.aportaya.cumplimiento.dominio.ClasificacionPep.NivelRiesgo;
import bo.aportaya.cumplimiento.dominio.ClasificacionPep.Resultado;
import bo.aportaya.cumplimiento.dominio.NivelDeDiligencia;
import bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.CasoLftRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DiligenciaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-03 · Declaracion PEP y beneficiario final.
 *
 * <p>Tres escrituras en una sola transaccion —declaracion, recalificacion y tipo de
 * diligencia— porque las tres describen el mismo hecho. Una declaracion PEP guardada
 * sin su recalificacion deja a la persona con el riesgo de ayer y el monitoreo de
 * ayer, que es peor que no haberla guardado: aparenta control donde no lo hay.
 */
@Service
public class CU03DeclararPep {

    private static final String DILIGENCIA_REFORZADA = "REFORZADA";
    private static final String SIN_DOCUMENTOS = "[]";
    private static final java.util.Set<String> TERMINADAS = java.util.Set.of("COMPLETA", "RECHAZADA", "VENCIDA");

    private final Datos datos;
    private final DeclaracionPepRepositorio declaraciones;
    private final CalificacionRiesgoRepositorio calificaciones;
    private final DiligenciaRepositorio diligencias;
    private final CasoLftRepositorio casos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int mesesRevisionRiesgoAlto;
    private final int diasPlazoCasoLft;

    public CU03DeclararPep(
            Datos datos,
            DeclaracionPepRepositorio declaraciones,
            CalificacionRiesgoRepositorio calificaciones,
            DiligenciaRepositorio diligencias,
            CasoLftRepositorio casos,
            Outbox outbox,
            Reloj reloj,
            // Periodicidad y plazo son politica, no constantes de codigo
            // (invariante 10): se declaran donde se ven y se auditan.
            @Value("${cumplimiento.revision.meses-riesgo-alto:6}") int mesesRevisionRiesgoAlto,
            @Value("${cumplimiento.caso-lft.dias-plazo:30}") int diasPlazoCasoLft) {
        this.datos = datos;
        this.declaraciones = declaraciones;
        this.calificaciones = calificaciones;
        this.diligencias = diligencias;
        this.casos = casos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.mesesRevisionRiesgoAlto = mesesRevisionRiesgoAlto;
        this.diasPlazoCasoLft = diasPlazoCasoLft;
    }

    /** Los mismos roles que la politica de fila trata como privilegiados (`fn_seg_rol_privilegiado`). */
    private static final java.util.Set<String> ROLES_PRIVILEGIADOS =
            java.util.Set.of("BACKOFFICE", "CUMPLIMIENTO", "AUDITOR");

    @Transactional
    public SalidaDeclaracion ejecutar(EntradaDeclaracion entrada, ContextoSesion ctx) {
        // D4 (R6-04): declarar por otra persona sin ser privilegiado es un recurso ajeno: 404, antes de abrir nada.
        boolean propia = entrada.usuarioId().equals(ctx.usuarioId());
        if (!propia && !ROLES_PRIVILEGIADOS.contains(ctx.rol())) {
            throw new RecursoAjeno();
        }
        Declaracion declaracion = new Declaracion(
                entrada.esPep(),
                entrada.tipoPep().map(ClasificacionPep.TipoPep::valueOf),
                entrada.cargo(),
                entrada.institucion());

        // AP-CU03-01 y AP-CU03-02 se deciden ANTES de abrir nada: si la declaracion
        // no sirve, no puede quedar rastro de que se guardo.
        if (!ClasificacionPep.declaracionCompleta(declaracion)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(3, 1),
                    "Quien declara ser PEP tiene que decir su cargo y la institucion: sin eso no hay nada que cotejar.");
        }
        Optional<BeneficiarioFinal> sinDocumento = ClasificacionPep.primeroSinDocumento(entrada.beneficiariosFinales());
        if (sinDocumento.isPresent()) {
            // Por posicion y no por nombre: un mensaje de error no repite datos de una
            // persona (90.2.1), aunque se los haya dado quien lo recibe.
            int posicion = entrada.beneficiariosFinales().indexOf(sinDocumento.get()) + 1;
            throw new ErrorDeNegocio(
                    CodigoError.de(3, 2),
                    "Falta identificar al beneficiario final numero " + posicion + " de la lista.");
        }

        Resultado resultado = ClasificacionPep.clasificar(declaracion, entrada.beneficiariosFinales());
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        // EJEC-6 (B-04b) + REV-6 R6-01. `declaracion_pep`, `beneficiario_final`, `calificacion_riesgo_cliente` y
        // `debida_diligencia` solo las escribe un privilegiado o el sistema (politica de fila). Bajo la sesion
        // PARTICIPANTE del propio titular el INSERT violaba la politica (42501) y nadie podia declararse con el rol
        // real del servicio. Dos alcances distintos, a proposito:
        //  1. La declaracion PROPIA y sus beneficiarios se escriben con el rol de sistema: es lo que la persona dice.
        //  2. Lo que cumplimiento DEDUCE de esa declaracion (calificacion de riesgo y diligencia) tambien lo escribe el
        //     sistema, pero solo puede SUBIR o mantener lo vigente, nunca bajarlo: una autodeclaracion no deshace la
        //     calificacion que dejo un analista (REV-6 ATQ-8). Criterio conservador; confirmacion de cumplimiento
        //     pendiente (Pablo).
        // La declaracion de OTRA persona sigue con el contexto de la sesion, y la politica decide como hasta ahora.
        return datos.conContexto(ctx, dsl -> {
            UUID declaracionId = comoSistemaSi(propia, dsl, () -> registrarDeclaracion(dsl, entrada, ahora));
            String nivelVigente =
                    comoSistemaSi(propia, dsl, () -> recalificarSinBajar(dsl, entrada.usuarioId(), resultado, ahora));

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "cumplimiento.pep_declarado",
                            "declaracion_pep",
                            declaracionId,
                            Map.of(
                                    "usuarioId", entrada.usuarioId().toString(),
                                    "esPep", Boolean.toString(entrada.esPep()),
                                    "nivelRiesgo", nivelVigente),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaDeclaracion(declaracionId, resultado.exigeDiligenciaReforzada(), nivelVigente);
        });
    }

    private static <T> T comoSistemaSi(boolean elevar, DSLContext dsl, Supplier<T> trabajo) {
        return elevar ? Datos.comoSistema(dsl, trabajo) : trabajo.get();
    }

    private UUID registrarDeclaracion(DSLContext dsl, EntradaDeclaracion entrada, OffsetDateTime ahora) {
        UUID declaracionId = declaraciones.declarar(
                dsl,
                entrada.usuarioId(),
                entrada.esPep(),
                entrada.tipoPep(),
                entrada.cargo(),
                entrada.institucion(),
                ahora);
        declaraciones.reemplazarBeneficiarios(dsl, entrada.usuarioId(), entrada.beneficiariosFinales());
        return declaracionId;
    }

    /**
     * La calificacion que resulta de la declaracion, sin bajar nunca la vigente: nivel y diligencia requerida son el
     * maximo entre lo vigente y lo declarado. Si eso no sube nada, la vigente queda intacta (con su analista, su
     * motivo y su proxima revision). Devuelve el nivel que queda vigente.
     */
    private String recalificarSinBajar(DSLContext dsl, UUID usuarioId, Resultado resultado, OffsetDateTime alEntrar) {
        NivelRiesgo declarado = resultado.nivel();
        NivelDeDiligencia ddDeclarada =
                resultado.exigeDiligenciaReforzada() ? NivelDeDiligencia.REFORZADA : NivelDeDiligencia.SIMPLIFICADA;
        int mesesDeclarados =
                resultado.exigeDiligenciaReforzada() ? mesesRevisionRiesgoAlto : mesesRevisionRiesgoAlto * 2;

        // REV-6 R6-10: se lee para cambiar (candado por persona + FOR UPDATE), no para mirar.
        var vigente = calificaciones.vigenteParaCambiar(dsl, usuarioId);
        // REV-6 R6-12: el instante se toma DESPUES del candado, no al entrar: si otro (CU-02) abrio una vigente
        // mientras se esperaba, cerrarla con la hora de entrada daria un rango invertido y la declaracion se perderia.
        OffsetDateTime ahora = CalificacionRiesgoRepositorio.instanteDeCambio(
                mayorInstante(alEntrar, reloj.ahora().atOffset(ZoneOffset.UTC)), vigente);
        NivelRiesgo nivel = vigente.map(v -> mayor(NivelRiesgo.valueOf(v.nivel()), declarado))
                .orElse(declarado);
        NivelDeDiligencia dd = vigente.map(v -> mayor(NivelDeDiligencia.valueOf(v.nivelDdRequerido()), ddDeclarada))
                .orElse(ddDeclarada);
        boolean sube = vigente.isEmpty()
                || nivel != NivelRiesgo.valueOf(vigente.get().nivel())
                || dd != NivelDeDiligencia.valueOf(vigente.get().nivelDdRequerido());
        if (sube) {
            // La revision mas cercana de las dos: subir el riesgo no puede alejar la proxima revision. Se toma el
            // minimo
            // de la periodicidad Y de la fecha: si el analista la tenia para dentro de 8 dias, sigue en 8 dias, no en
            // «ahora + periodicidad» (REV-6 R6-08, ATQ-11).
            int meses = vigente.map(v -> Math.min(v.periodicidadMeses(), mesesDeclarados))
                    .orElse(mesesDeclarados);
            LocalDate porPeriodicidad = ahora.toLocalDate().plusMonths(meses);
            LocalDate proxima = vigente.map(CalificacionRiesgoRepositorio.Calificacion::proximaRevision)
                    .filter(java.util.Objects::nonNull)
                    .filter(f -> f.isBefore(porPeriodicidad))
                    .orElse(porPeriodicidad);
            // R-UIF-11: cerrar antes de abrir. El EXCLUDE sobre tstzrange no tolera
            // dos vigentes ni por un instante dentro de la misma transaccion.
            calificaciones.cerrarVigente(dsl, usuarioId, ahora);
            calificaciones.calificar(
                    dsl,
                    usuarioId,
                    nivel.name(),
                    dd.name(),
                    meses,
                    BigDecimal.ZERO,
                    Optional.empty(),
                    "Declaracion PEP",
                    ahora,
                    proxima);
        }

        if (resultado.exigeDiligenciaReforzada()) {
            // El trigger tg_ddd_pep exige REFORZADA cuando hay PEP vigente. Una mas exigente no se baja. Una menor:
            //  - si sigue en curso, se eleva ESA fila (y solo esa);
            //  - si ya termino (COMPLETA, RECHAZADA, VENCIDA), se abre una REFORZADA nueva EN_PROCESO, pendiente de su
            //    propia revision. Cambiarle la etiqueta a una terminada la daria por revisada en reforzada sin que
            // nadie
            //    la reviso (91.4), y el trigger la rechaza si tenia un solo revisor: 500 y la declaracion PEP perdida
            //    (REV-6 R6-09, ATQ-12). Antes `elevarTipo` cambiaba TODAS las diligencias de la persona.
            var diligencia = diligencias.vigenteDe(dsl, usuarioId);
            boolean menor = diligencia
                    .map(d -> NivelDeDiligencia.valueOf(d.tipo()).compareTo(NivelDeDiligencia.REFORZADA) < 0)
                    .orElse(false);
            if (diligencia.isEmpty()
                    || (menor && TERMINADAS.contains(diligencia.get().estado()))) {
                diligencias.abrir(
                        dsl, usuarioId, DILIGENCIA_REFORZADA, "EN_PROCESO", SIN_DOCUMENTOS, SIN_DOCUMENTOS, ahora);
            } else if (menor) {
                diligencias.elevarTipoDe(dsl, diligencia.get().id(), DILIGENCIA_REFORZADA);
            }
        }
        return nivel.name();
    }

    private static OffsetDateTime mayorInstante(OffsetDateTime a, OffsetDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    private static <E extends Enum<E>> E mayor(E a, E b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    /**
     * Lo que hace cumplimiento cuando auditoria confirma una coincidencia de lista.
     *
     * <p>Llega por evento y no por consulta. Desde H4.S5.M6 {@code coincidencia_lista} vive en
     * el esquema de cumplimiento (antes en el de auditoria); el aviso de confirmacion no cambio.
     */
    @Transactional
    public Optional<UUID> alConfirmarseCoincidencia(
            UUID usuarioId, UUID eventoId, String nombreCoincidente, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            // Un segundo aviso sobre la misma persona no abre un segundo expediente:
            // duplicar casos dispersa la investigacion en vez de reforzarla.
            if (casos.hayCasoAbiertoDe(dsl, usuarioId)) {
                return Optional.<UUID>empty();
            }
            UUID casoId = casos.abrir(
                    dsl,
                    usuarioId,
                    ctx.usuarioId(),
                    "ALERTA",
                    "ALTA",
                    "Coincidencia de lista confirmada para " + nombreCoincidente,
                    ahora,
                    ahora.plusDays(diasPlazoCasoLft));

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "cumplimiento.caso_lft_abierto",
                            "caso_investigacion_lft",
                            casoId,
                            Map.of("usuarioId", usuarioId.toString(), "origen", "ALERTA"),
                            UUID.fromString(ctx.traza().id())));
            return Optional.of(casoId);
        });
    }

    public record EntradaDeclaracion(
            UUID usuarioId,
            boolean esPep,
            Optional<String> tipoPep,
            Optional<String> cargo,
            Optional<String> institucion,
            List<BeneficiarioFinal> beneficiariosFinales) {

        public static EntradaDeclaracion noPep(UUID usuarioId) {
            return new EntradaDeclaracion(
                    usuarioId, false, Optional.empty(), Optional.empty(), Optional.empty(), List.of());
        }
    }

    public record SalidaDeclaracion(UUID declaracionId, boolean exigeDiligenciaReforzada, String nivelRiesgo) {}
}
