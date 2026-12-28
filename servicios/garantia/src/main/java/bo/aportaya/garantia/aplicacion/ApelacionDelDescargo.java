package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.EstadoDelExpediente;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H3.S6.M2 · La apelacion de un descargo rechazado, y su resolucion por <b>otra persona</b> (cuatro ojos reales,
 * F1.S2.M1).
 *
 * <p>Quien apela es el imputado, dentro del plazo de apelacion y solo contra un descargo {@code RECHAZADO}. Quien
 * resuelve no puede ser ni el imputado ni quien resolvio el descargo: lo exige esta clase (con su codigo de error) y
 * ademas el trigger {@code tg_apelacion_sancion_cuatro_ojos} en la base, porque la aplicacion se reinicia y la base no.
 *
 * <p>Aceptada, el expediente se cierra {@code SUBSANADO}; rechazada, queda firme ({@link Situacion#FIRME}). Mientras la
 * apelacion esta abierta, {@link FirmezaDelExpediente} devuelve {@code EN_APELACION} y CU-27 no sanciona.
 */
@Service
public class ApelacionDelDescargo {

    private final Datos datos;
    private final ExpedienteRepositorio expedientes;
    private final ApelacionRepositorio apelaciones;
    private final FirmezaDelExpediente firmeza;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Duration plazoDeResolucion;
    private final ResueltoAFavor aFavor;

    public ApelacionDelDescargo(
            Datos datos,
            ExpedienteRepositorio expedientes,
            ApelacionRepositorio apelaciones,
            FirmezaDelExpediente firmeza,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.incumplimiento.plazo-de-resolucion-de-apelacion:P5D}") Duration plazoDeResolucion) {
        this.datos = datos;
        this.expedientes = expedientes;
        this.apelaciones = apelaciones;
        this.firmeza = firmeza;
        this.outbox = outbox;
        this.reloj = reloj;
        this.plazoDeResolucion = plazoDeResolucion;
        this.aFavor = new ResueltoAFavor(outbox);
    }

    public record EntradaApelacion(UUID expedienteId, String argumento) {}

    public record SalidaApelacion(UUID apelacionId, String estado, boolean esNueva) {}

    public record EntradaResolucionDeApelacion(UUID expedienteId, boolean aceptada, String resolucion) {}

    public record SalidaResolucionDeApelacion(UUID apelacionId, String estado, String estadoDelExpediente) {}

    /** El imputado apela el rechazo de su descargo. Repetir la apelacion devuelve la que ya existe. */
    @Transactional
    public SalidaApelacion apelar(EntradaApelacion entrada, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            // D4: el recurso ajeno es un 404 sin codigo nuevo y sin revelar que existe. La RLS ya lo oculta a quien no
            // es el imputado; si un rol privilegiado lo viera, apelar sigue siendo solo del imputado.
            var expediente = expedientes
                    .bloquear(dsl, entrada.expedienteId())
                    .filter(e -> e.usuarioId().equals(ctx.usuarioId()))
                    .orElseThrow(ConsultarExpediente.ExpedienteNoEncontrado::new);
            // Con el candado tomado: CU-27 usa el mismo.
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            // Desde aca escribe el servicio como sistema: el imputado no lee ni escribe `sancion` (politica de fila), y
            // con
            // su propia sesion apelar respondia 42501 (ADR-093). Que el expediente es suyo ya quedo validado arriba.
            return Datos.comoSistema(dsl, () -> presentar(dsl, entrada, expediente, ahora, ctx));
        });
    }

    private SalidaApelacion presentar(
            DSLContext dsl,
            EntradaApelacion entrada,
            ExpedienteRepositorio.Expediente expediente,
            OffsetDateTime ahora,
            ContextoSesion ctx) {
        var previa = apelaciones.apelacionDe(dsl, expediente.id());
        if (previa.isPresent()) {
            return new SalidaApelacion(previa.get().id(), previa.get().estado(), false);
        }
        var descargo = apelaciones.descargoDe(dsl, expediente.id()).orElse(null);
        if (descargo == null || !"RECHAZADO".equals(descargo.estado())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(25, 7), "Solo se apela un descargo rechazado: este expediente no lo tiene.");
        }
        if (firmeza.de(dsl, expediente, ahora) != Situacion.EN_PLAZO_DE_APELACION) {
            throw new ErrorDeNegocio(
                    CodigoError.de(25, 7),
                    "El plazo para apelar vencio el "
                            + firmeza.limiteDeApelacion(dsl, expediente.id()).orElse(null) + ".");
        }
        UUID sancionId = apelaciones.abrirSancion(
                dsl,
                expediente.id(),
                expediente.usuarioId(),
                expediente.participanteId(),
                "Restriccion por el expediente " + expediente.codigoExpediente() + ", en apelacion.",
                descargo.resueltoEn(),
                ahora);
        UUID apelacionId = apelaciones.presentar(
                dsl, sancionId, ctx.usuarioId(), entrada.argumento(), ahora, ahora.plus(plazoDeResolucion));
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "garantia.apelacion_presentada",
                        "apelacion_sancion",
                        apelacionId,
                        Map.of("expedienteId", expediente.id().toString()),
                        UUID.fromString(ctx.traza().id())));
        return new SalidaApelacion(apelacionId, "PRESENTADA", true);
    }

    /** Resuelve la apelacion: otra persona, nunca quien resolvio el descargo ni el imputado. */
    @Transactional
    public SalidaResolucionDeApelacion resolver(EntradaResolucionDeApelacion entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var expediente = expedientes
                    .bloquear(dsl, entrada.expedienteId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(25, 2), "Ese expediente no existe."));
            var apelacion = apelaciones
                    .apelacionDe(dsl, expediente.id())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(25, 10), "Ese expediente no tiene apelacion que resolver."));
            var descargo = apelaciones.descargoDe(dsl, expediente.id()).orElseThrow();

            if (expediente.usuarioId().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(25, 5), "Quien resuelve la apelacion no puede ser el imputado.");
            }
            if (ctx.usuarioId().equals(descargo.resueltoPor())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(25, 9),
                        "La apelacion la resuelve otra persona: quien resolvio el descargo no puede resolverla.");
            }
            if (EstadoDelExpediente.ANULADO_POR_ERROR.equals(expedientes.estadoCorriente(dsl, expediente.id()))) {
                throw new ErrorDeNegocio(CodigoError.de(25, 6), "Ese expediente ya esta cerrado.");
            }
            if (!apelaciones.resolver(
                    dsl, apelacion.id(), entrada.aceptada(), ctx.usuarioId(), entrada.resolucion(), ahora)) {
                throw new ErrorDeNegocio(CodigoError.de(25, 10), "Esa apelacion ya fue resuelta.");
            }
            apelaciones.cerrarSancion(dsl, apelacion.sancionId(), !entrada.aceptada(), ahora);

            String siguiente = expedientes.estadoCorriente(dsl, expediente.id());
            if (entrada.aceptada()) {
                expedientes.registrarTransicion(
                        dsl,
                        expediente.id(),
                        siguiente,
                        EstadoDelExpediente.SUBSANADO,
                        entrada.resolucion(),
                        expediente.montoInvolucrado(),
                        ctx.usuarioId(),
                        false,
                        ahora);
                siguiente = EstadoDelExpediente.SUBSANADO;
                aFavor.aplicar(dsl, expediente, ResueltoAFavor.Origen.APELACION, ctx, ahora);
            }
            outbox.emitir(
                    dsl,
                    EventosDelExpediente.apelacionResuelta(
                            apelacion.id(), expediente, entrada.aceptada(), siguiente, ctx));
            return new SalidaResolucionDeApelacion(
                    apelacion.id(), entrada.aceptada() ? "ACEPTADA" : "RECHAZADA", siguiente);
        });
    }
}
