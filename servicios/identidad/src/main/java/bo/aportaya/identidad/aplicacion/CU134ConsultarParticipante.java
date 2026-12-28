package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.LoQueLeeLaPersona;
import bo.aportaya.identidad.dominio.ActoDeGobierno;
import bo.aportaya.identidad.dominio.Enmascarado;
import bo.aportaya.identidad.dominio.RegistroDeMedida;
import bo.aportaya.identidad.dominio.RegistroDeParticipante.Fila;
import bo.aportaya.identidad.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.identidad.infraestructura.TopeDeConsultas;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-134 · directorio y ficha del participante. Toda lectura deja su fila en
 * {@code registro_acceso_datos} en la MISMA transaccion (R-SEG-02): si el rastro no se escribe, no se
 * muestra nada. Nadie se lee a si mismo desde el backoffice (R-SEG-04); revelar un dato exige segundo
 * factor (R-SEG-12). La ficha no devuelve saldo, movimientos ni casos de cumplimiento.
 */
@Service
public class CU134ConsultarParticipante {

    private final Datos datos;
    private final ParticipantesRepositorio participantes;
    private final MedidasDeCuentaRepositorio medidas;
    private final EvidenciaDeStepUp evidencias;
    private final Reloj reloj;
    private final AvisoDeAcceso aviso;
    private final Topes topes;

    /** Cuantas busquedas por hora puede hacer una persona, y cuantas de ellas por telefono. */
    public record Topes(int porHora, int porTelefonoPorHora) {
        public Topes {
            if (porHora < 1 || porTelefonoPorHora < 1) {
                throw new IllegalStateException("aportaya.identidad.busqueda-de-participantes: los topes son >= 1");
            }
        }
    }

    public CU134ConsultarParticipante(
            Datos datos,
            ParticipantesRepositorio participantes,
            MedidasDeCuentaRepositorio medidas,
            EvidenciaDeStepUp evidencias,
            Reloj reloj,
            AvisoDeAcceso aviso,
            @Value("${aportaya.identidad.busqueda-de-participantes.tope-por-hora:120}") int porHora,
            @Value("${aportaya.identidad.busqueda-de-participantes.tope-por-telefono-por-hora:30}")
                    int porTelefonoPorHora) {
        this.datos = datos;
        this.participantes = participantes;
        this.medidas = medidas;
        this.evidencias = evidencias;
        this.reloj = reloj;
        this.aviso = aviso;
        this.topes = new Topes(porHora, porTelefonoPorHora);
    }

    public record Busqueda(
            Optional<String> codigoPublico,
            Optional<String> telefonoE164,
            Optional<String> estado,
            String justificacion,
            String ticketSoporteId,
            Optional<OffsetDateTime> antesDe,
            Optional<UUID> antesDeId,
            int limite) {}

    public record Resumen(Fila fila, String nombreAbreviado) {}

    public record FichaEnmascarada(
            Fila resumen,
            String nombreCompleto,
            OffsetDateTime ultimoAcceso,
            String telefonoEnmascarado,
            String correoEnmascarado,
            List<RegistroDeMedida.Expediente> medidas) {}

    @Transactional
    public List<Resumen> buscar(Busqueda b, String ip, ContextoSesion ctx) {
        exigirJustificacion(b.justificacion());
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            contarBusqueda(dsl, b, ctx, ahora);
            List<Fila> filas = participantes.buscar(
                    dsl,
                    b.codigoPublico(),
                    b.telefonoE164(),
                    b.estado(),
                    b.antesDe(),
                    b.antesDeId(),
                    Math.max(1, Math.min(50, b.limite())),
                    ahora);
            // Una fila de rastro por persona devuelta: el rastro dice a quien se vio, no solo que se busco. Sin
            // resultados tambien queda una, con cantidad 0 y el propio actor como afectado: no se fabrica rastro sobre
            // una persona que no esta, y lo que se escribio en el filtro no se guarda.
            if (filas.isEmpty()) {
                participantes.registrarLectura(
                        dsl,
                        ctx.usuarioId(),
                        ctx.usuarioId(),
                        b.telefonoE164().isPresent() ? "TELEFONO" : "FICHA_PARTICIPANTE",
                        "BUSQUEDA",
                        b.justificacion(),
                        b.ticketSoporteId(),
                        0,
                        ip,
                        ahora);
            }
            for (Fila f : filas) {
                participantes.registrarLectura(
                        dsl,
                        ctx.usuarioId(),
                        f.usuarioId(),
                        "FICHA_PARTICIPANTE",
                        "BUSQUEDA",
                        b.justificacion(),
                        b.ticketSoporteId(),
                        1,
                        ip,
                        ahora);
            }
            return filas.stream()
                    .map(f -> new Resumen(f, Enmascarado.nombreAbreviado(f.nombres(), f.apellidos())))
                    .toList();
        });
    }

    /**
     * El rastro de una busqueda que freno el tope: es la senal de alguien probando numeros. Va en su propia transaccion,
     * porque la de la busqueda se deshizo con el rechazo.
     */
    @Transactional
    public void registrarFrenada(Busqueda b, String ip, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            participantes.registrarLectura(
                    dsl,
                    ctx.usuarioId(),
                    ctx.usuarioId(),
                    b.telefonoE164().isPresent() ? "TELEFONO" : "FICHA_PARTICIPANTE",
                    "BUSQUEDA",
                    "Frenada por el tope de busquedas por hora",
                    null,
                    0,
                    ip,
                    ahora());
            return null;
        });
    }

    void contarBusqueda(DSLContext dsl, Busqueda b, ContextoSesion ctx, OffsetDateTime ahora) {
        boolean dentro = TopeDeConsultas.contar(dsl, ctx.usuarioId(), "BUSQUEDA_PARTICIPANTE", topes.porHora(), ahora)
                && (b.telefonoE164().isEmpty()
                        || TopeDeConsultas.contar(
                                dsl, ctx.usuarioId(), "BUSQUEDA_PARTICIPANTE_TEL", topes.porTelefonoPorHora(), ahora));
        if (!dentro) {
            throw new LimiteDeUsoExcedido(
                    Duration.between(ahora, ahora.truncatedTo(ChronoUnit.HOURS).plusHours(1)));
        }
    }

    @Transactional
    public Optional<FichaEnmascarada> ficha(
            UUID usuarioId, String justificacion, String ticketSoporteId, String ip, ContextoSesion ctx) {
        exigirJustificacion(justificacion);
        noSobreSiMismo(ctx, usuarioId);
        OffsetDateTime ahora = ahora();
        return datos.conContexto(
                ctx, dsl -> participantes.ficha(dsl, usuarioId, ahora).map(f -> {
                    participantes.registrarLectura(
                            dsl,
                            ctx.usuarioId(),
                            usuarioId,
                            "FICHA_PARTICIPANTE",
                            "LECTURA",
                            justificacion,
                            ticketSoporteId,
                            1,
                            ip,
                            ahora);
                    return new FichaEnmascarada(
                            f.resumen(),
                            f.resumen().nombres() + " " + f.resumen().apellidos(),
                            f.ultimoAcceso(),
                            Enmascarado.telefono(f.telefonoE164()),
                            Enmascarado.correo(f.correo()),
                            medidas.deUsuario(dsl, usuarioId));
                }));
    }

    /** D-3 (provisional, a confirmar con el usuario): cuanto se ve un dato revelado antes de tener que pedirlo de nuevo. */
    public static final Duration VIGENCIA_DE_LA_REVELACION = Duration.ofMinutes(15);

    /** El dato completo y hasta cuando se puede mostrar. */
    public record DatoCompleto(String valor, OffsetDateTime venceEn) {}

    /** Un campo por vez, con segundo factor de quien lee y su propia fila de rastro. */
    @Transactional
    public Optional<DatoCompleto> revelar(
            UUID usuarioId, String campo, String justificacion, String evidenciaMfa, String ip, ContextoSesion ctx) {
        exigirJustificacion(justificacion);
        noSobreSiMismo(ctx, usuarioId);
        // B-04: el consumo escribe en identidad.evidencia_step_up_consumida (RLS forzada): el contexto de la sesion se
        // fija ANTES, o el rol real del servicio recibe 42501 (mismo defecto que #556; CU134StepUpConRolRealTest).
        if (!datos.conContexto(
                ctx,
                dsl -> evidencias.consumir(
                        ctx.usuarioId(), evidenciaMfa, ActoDeGobierno.REVELAR_DATO_DE_PARTICIPANTE, usuarioId))) {
            throw new ErrorDeNegocio(
                    CodigoError.de(134, 3),
                    "Confirma con tu segundo factor antes de ver un dato completo de otra persona (R-SEG-12).");
        }
        OffsetDateTime ahora = ahora();
        return datos.conContexto(
                ctx, dsl -> participantes.ficha(dsl, usuarioId, ahora).map(f -> {
                    String tipo = "CORREO".equals(campo) ? "CORREO" : "TELEFONO";
                    participantes.registrarLectura(
                            dsl, ctx.usuarioId(), usuarioId, tipo, "LECTURA", justificacion, null, 1, ip, ahora);
                    aviso.pedir(
                            dsl,
                            "DATO_PERSONAL_VISTO_COMPLETO",
                            "identidad.dato_revelado",
                            ctx.usuarioId(),
                            Optional.empty(),
                            BitacoraDeAccesos.correlacionDe(ctx),
                            ahora);
                    String valor = "CORREO".equals(campo) ? f.correo() : f.telefonoE164();
                    return valor == null ? null : new DatoCompleto(valor, ahora.plus(VIGENCIA_DE_LA_REVELACION));
                }));
    }

    /** Para {@code entregas} (D-11): solo un booleano y el expediente, nunca la causal. */
    @Transactional(readOnly = true)
    public Optional<UUID> medidaQueRetiene(UUID usuarioId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> medidas.vigenteQueRetiene(dsl, usuarioId, ahora()));
    }

    /** El expediente de la persona y si ya contesto. Es de {@link CU134ConsultarMiMedida}. */
    public record MiMedida(
            RegistroDeMedida.Expediente expediente,
            boolean descargoPresentado,
            List<LoQueLeeLaPersona.Texto> textos) {}

    @Transactional(readOnly = true)
    public Optional<MiMedida> laMia(ContextoSesion ctx) {
        return new CU134ConsultarMiMedida(datos, medidas).ejecutar(ctx);
    }

    static void exigirJustificacion(String justificacion) {
        if (justificacion == null || justificacion.strip().length() < 10) {
            throw new ErrorDeNegocio(
                    CodigoError.de(134, 1),
                    "Escribi por que necesitas ver estos datos (al menos 10 caracteres): queda en el rastro.");
        }
    }

    static void noSobreSiMismo(ContextoSesion ctx, UUID afectado) {
        if (afectado.equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(134, 2),
                    "Tu propia cuenta de participante la ves en la app; desde el backoffice actua otra persona.");
        }
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
