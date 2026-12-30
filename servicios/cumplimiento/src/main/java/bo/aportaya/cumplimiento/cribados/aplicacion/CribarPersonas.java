package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.Cotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDelCribado;
import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc.Coincidencia;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.HuellaDeCoincidencias;
import bo.aportaya.cumplimiento.cribados.dominio.NombreNormalizado;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad.Persona;
import bo.aportaya.cumplimiento.cribados.dominio.SituacionDelControl;
import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.cribados.infraestructura.ControlDePersonasRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FrenosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FrenosRepositorio.Causa;
import bo.aportaya.cumplimiento.cribados.infraestructura.PersonasPorCribarRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.PersonasPorCribarRepositorio.Pedida;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condicion 125 · criba a las personas: a cada una al aprobarse su identidad y a todas cuando cambia una lista.
 *
 * <p>Las lecturas de otros servicios van fuera de la transaccion; el cribado y el avance se guardan juntos. Si las listas,
 * identidad o kyc no contestan, la excepcion corta la corrida y lo que falta sigue pendiente: nadie queda por limpio. Quien no
 * tiene un documento comparable queda con {@code documento_comparado = false}, que tampoco es limpio.
 */
@Service
public class CribarPersonas {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-000000000125");
    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CribadosRepositorio cribados;
    private final PersonasPorCribarRepositorio esperas;
    private final FrenoDeSalidas freno;
    private final FrenosRepositorio frenos;
    private final BitacoraDeCribados bitacora;
    private final ControlDePersonasRepositorio control;
    private final FuenteDeListas listas;
    private final PersonasDeIdentidad identidad;
    private final DocumentosEnKyc kyc;
    private final Reloj reloj;
    private final HuellaDeCoincidencias huellas;
    private final CriteriosDelCribado criterios;
    private final int porTanda;
    private final int tandasPorCorrida;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public CribarPersonas(
            Datos datos,
            TransactionTemplate transaccion,
            CribadosRepositorio cribados,
            PersonasPorCribarRepositorio esperas,
            FrenoDeSalidas freno,
            FrenosRepositorio frenos,
            BitacoraDeCribados bitacora,
            ControlDePersonasRepositorio control,
            FuenteDeListas listas,
            PersonasDeIdentidad identidad,
            DocumentosEnKyc kyc,
            Reloj reloj,
            @Value("${cumplimiento.cribado.huella.clave}") String claveDeHuella,
            CriteriosDelCribado criterios,
            @Value("${cumplimiento.cribado.recorrido.por-tanda}") int porTanda,
            @Value("${cumplimiento.cribado.recorrido.tandas-por-corrida}") int tandasPorCorrida) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.cribados = cribados;
        this.esperas = esperas;
        this.freno = freno;
        this.frenos = frenos;
        this.bitacora = bitacora;
        this.control = control;
        this.listas = listas;
        this.identidad = identidad;
        this.kyc = kyc;
        this.reloj = reloj;
        this.huellas = new HuellaDeCoincidencias(claveDeHuella);
        this.criterios = criterios;
        this.porTanda = porTanda;
        this.tandasPorCorrida = tandasPorCorrida;
    }

    /** Las que esperan por una verificacion aprobada. @return cuantas cribo */
    public int pedidas() {
        Optional<Comparador> comparador = Optional.empty();
        Optional<UUID> tras = Optional.empty();
        int hechas = 0;
        for (int tanda = 0; tanda < tandasPorCorrida; tanda++) {
            Optional<UUID> desde = tras;
            List<Pedida> pendientes = enBase(dsl -> esperas.pendientes(dsl, desde, porTanda));
            if (pendientes.isEmpty()) {
                break;
            }
            Comparador c = comparador.orElseGet(this::comparador);
            comparador = Optional.of(c);
            Map<UUID, Persona> personas =
                    identidad.de(pendientes.stream().map(Pedida::usuarioId).collect(Collectors.toSet())).stream()
                            .collect(Collectors.toMap(Persona::usuarioId, p -> p));
            Set<UUID> sinComparar = kyc.sinComparar(personas.keySet());
            hechas += enBase(dsl -> {
                int n = 0;
                // De a una persona y siempre en el mismo orden que el recorrido: dos corridas a la vez no se traban.
                for (Pedida p : pendientes.stream()
                        .sorted(Comparator.comparing(x -> x.usuarioId().toString()))
                        .toList()) {
                    Persona persona = personas.get(p.usuarioId());
                    if (persona != null) {
                        var cribado = c.cribado(persona, p.verificacionId().toString(), sinComparar);
                        boolean esAlta = !frenos.yaPasoElAlta(dsl, p.usuarioId());
                        guardar(dsl, cribado, esAlta);
                        // Primero el freno de la coincidencia y despues se suelta el del alta: no queda un hueco.
                        esperas.hecha(dsl, p.id(), ahora());
                        freno.liberar(dsl, p.usuarioId(), p.id(), Optional.empty(), UUID.randomUUID());
                        n++;
                    }
                }
                return n;
            });
            tras = Optional.of(pendientes.getLast().id());
        }
        return hechas;
    }

    /** Todas, una vez por version de listas, retomando donde quedo. @return cuantas miro en esta corrida */
    public int todas() {
        criterios.exigir(); // sin configuracion no se anota avance: el recorrido no queda hecho
        Cotejo.Instantanea vigentes = listas.vigentes();
        var recorrido = enBase(dsl -> esperas.recorrido(dsl, vigentes.versiones(), ahora()));
        if (recorrido.terminado()) {
            return 0;
        }
        Comparador c = comparador();
        Optional<UUID> ultimo = recorrido.ultimo();
        int miradas = 0;
        for (int tanda = 0; tanda < tandasPorCorrida; tanda++) {
            List<Persona> pagina = identidad.despuesDe(ultimo, porTanda);
            boolean esLaUltima = pagina.size() < porTanda;
            Set<UUID> ids = pagina.stream().map(Persona::usuarioId).collect(Collectors.toSet());
            Set<UUID> sinComparar = ids.isEmpty() ? Set.of() : kyc.sinComparar(ids);
            Optional<UUID> desde = ultimo;
            Optional<UUID> hasta = pagina.isEmpty()
                    ? Optional.empty()
                    : Optional.of(pagina.getLast().usuarioId());
            boolean mia = enBase(dsl -> {
                OffsetDateTime fin = esLaUltima ? ahora() : null;
                if (!esperas.avanzar(dsl, c.versiones(), desde, hasta, pagina.size(), fin)) {
                    return false; // otra replica hizo esta pagina
                }
                Set<UUID> ya = esperas.yaCribadas(dsl, ids, c.versiones());
                pagina.stream()
                        .filter(p -> !ya.contains(p.usuarioId()))
                        .forEach(p -> guardar(dsl, conDescarteVigente(dsl, c.cribado(p, "LISTA", sinComparar)), false));
                return true;
            });
            if (!mia) {
                break;
            }
            miradas += pagina.size();
            if (esLaUltima) {
                break;
            }
            ultimo = hasta;
        }
        return miradas;
    }

    /** Con el visto de dos personas: frena, de a tandas, a quien el recorrido habia contado. @return a cuantas */
    public int aplicar() {
        int frenadas = 0;
        for (int tanda = 0; tanda < tandasPorCorrida; tanda++) {
            int n = enBase(dsl -> {
                if (!aplica(dsl)) {
                    return 0;
                }
                var estas = control.sinFrenar(dsl, porTanda);
                estas.stream()
                        .filter(x -> control.sigueSinResolver(dsl, x.cribadoId()))
                        .forEach(x ->
                                freno.poner(dsl, x.usuarioId(), Causa.COINCIDENCIA, x.cribadoId(), UUID.randomUUID()));
                return estas.size();
            });
            frenadas += n;
            if (n < porTanda) {
                break;
            }
        }
        return frenadas;
    }

    private boolean aplica(DSLContext dsl) {
        return control.estado(dsl).filter(SituacionDelControl.Estado::aplica).isPresent();
    }

    /** En el alta frena cualquier coincidencia; con la cuenta ya abierta, solo una fuerte, y si el control ya se aplica (R-UIF-28). */
    private void guardar(DSLContext dsl, CribadosRepositorio.Nuevo cribado, boolean esAlta) {
        cribados.insertar(dsl, cribado).ifPresent(id -> {
            if (cribado.decisionPrevia().isPresent()) {
                bitacora.descarteAplicado(dsl, id, cribado.decisionPrevia().get(), ahora());
            } else if (cribado.coincidencias() > 0
                    && (esAlta || Cotejo.Fuerza.FUERTE.name().equals(cribado.fuerza()) && aplica(dsl))) {
                freno.poner(dsl, cribado.usuarioId(), Causa.COINCIDENCIA, id, UUID.randomUUID());
            }
        });
    }

    /** R-UIF-27 · los parametros los define Cumplimiento. */
    private CribadosRepositorio.Nuevo conDescarteVigente(DSLContext dsl, CribadosRepositorio.Nuevo cribado) {
        return cribado.huella()
                .flatMap(h -> cribados.descarteVigente(
                        dsl,
                        cribado.usuarioId(),
                        h,
                        cribado.ahora(),
                        criterios.exigir().diasDeVigenciaDelDescarte()))
                .map(cribado::conDescarte)
                .orElse(cribado);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private <T> T enBase(Function<DSLContext, T> trabajo) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> datos.conContexto(ctx, trabajo::apply));
    }

    private Comparador comparador() {
        criterios.exigir(); // antes de leer a nadie: sin configuracion no se compara
        Cotejo.Instantanea vigentes = listas.vigentes();
        Map<UUID, Map<Integer, Comparacion>> porPersona = new HashMap<>();
        for (Coincidencia x : kyc.coincidencias(
                vigentes.registros().stream().map(Cotejo.Registro::documento).toList())) {
            porPersona.computeIfAbsent(x.usuarioId(), k -> new HashMap<>()).put(x.posicion(), x.comparacion());
        }
        return new Comparador(vigentes, porPersona);
    }

    /** Las listas vigentes y lo que kyc contesto sobre ellas, una vez por corrida. */
    private final class Comparador {

        private final Cotejo.Instantanea vigentes;
        private final Map<UUID, Map<Integer, Comparacion>> porPersona;

        Comparador(Cotejo.Instantanea vigentes, Map<UUID, Map<Integer, Comparacion>> porPersona) {
            this.vigentes = vigentes;
            this.porPersona = porPersona;
        }

        String versiones() {
            return vigentes.versiones();
        }

        CribadosRepositorio.Nuevo cribado(Persona p, String motivo, Set<UUID> sinComparar) {
            Map<Integer, Comparacion> documentos = porPersona.getOrDefault(p.usuarioId(), Map.of());
            var nombre = NombreNormalizado.de(p.nombreCompleto());
            var nacimiento = p.nacimiento().orElse(null);
            var coincidentes = Cotejo.coincidentes(
                    nombre,
                    i -> documentos.getOrDefault(i, Comparacion.DISTINTO),
                    nacimiento,
                    vigentes,
                    criterios.exigir());
            var veredicto = Cotejo.Veredicto.de(coincidentes);
            String clave = p.usuarioId() + ":" + motivo + ":" + vigentes.versiones();
            return new CribadosRepositorio.Nuevo(
                    "PERSONA_NATURAL",
                    p.usuarioId(),
                    p.usuarioId(),
                    veredicto.resultado().name(),
                    veredicto.coincidencias(),
                    veredicto.fuerzaGuardada(),
                    !sinComparar.contains(p.usuarioId()),
                    vigentes.versiones(),
                    vigentes.simuladas(),
                    CribarPendientes.SOLICITANTE,
                    "PERSONA:" + UUID.nameUUIDFromBytes(clave.getBytes(StandardCharsets.UTF_8)),
                    ahora(),
                    huellas.de(nombre, nacimiento, coincidentes),
                    Optional.empty());
        }
    }
}
