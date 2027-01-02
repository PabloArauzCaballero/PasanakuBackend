package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.EscaleraDeRecordatorios;
import bo.aportaya.notificaciones.dominio.EscaleraDeRecordatorios.Resultado;
import bo.aportaya.notificaciones.infraestructura.ProgramacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-81 · Programar recordatorios de aporte.
 *
 * <p>Trabajo diario, **idempotente por dia**: correrlo dos veces el mismo dia no manda
 * dos recordatorios. La idempotencia sale de la fecha, no de una clave del llamador.
 *
 * <p>Las obligaciones **llegan desde afuera**. Viven en el esquema de aportes y
 * notificaciones no las lee (invariante 11): quien dispara el trabajo las trae ya
 * resueltas, con si estan pagas y cuantos avisos se mandaron.
 */
@Service
public class CU81ProgramarRecordatorios {

    private final Datos datos;
    private final ProgramacionRepositorio programaciones;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU81ProgramarRecordatorios(Datos datos, ProgramacionRepositorio programaciones, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.programaciones = programaciones;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public SalidaRecordatorios ejecutar(EntradaRecordatorios entrada, ContextoSesion ctx) {
        LocalDate hoy = reloj.ahora().atOffset(ZoneOffset.UTC).toLocalDate();

        // AP-CU81-01: un periodo cerrado no tiene nada que recordar.
        if (!entrada.periodoAbierto()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(81, 1), "Ese periodo no esta abierto: no hay aportes que recordar.");
        }

        return datos.conContexto(ctx, dsl -> {
            List<ProgramacionRepositorio.Escalon> escalones = programaciones.para(dsl, entrada.grupoId());

            // AP-CU81-02: sin escalera propia se aplican solo los obligatorios, que
            // son las filas con grupo_id nulo. No se inventa una escalera por omision.
            boolean hayPropia = escalones.stream().anyMatch(ProgramacionRepositorio.Escalon::esDelGrupo);

            Optional<EscaleraDeRecordatorios.Escalon> escalonHoy = vigentesDe(escalones).stream()
                    .filter(e -> entrada.vencimiento().plusDays(e.desfaseDias()).equals(hoy))
                    .map(e -> EscaleraDeRecordatorios.escalonDe(e.desfaseDias()))
                    .findFirst();

            List<DetalleObligacion> detalle = new ArrayList<>();
            int enviados = 0;
            int cancelados = 0;
            int pospuestos = 0;

            for (Obligacion obligacion : entrada.obligaciones()) {
                Resultado resultado = EscaleraDeRecordatorios.debeRecordar(
                        obligacion.yaPago(),
                        obligacion.suprimido(),
                        obligacion.enviosPrevios(),
                        entrada.topeDeEnvios(),
                        escalonHoy.isPresent());

                switch (resultado) {
                    case ENVIADO -> {
                        enviados++;
                        // No manda el aviso: lo PIDE. Despachar es CU-80, y meterlo
                        // aca acoplaria la escalera al transporte.
                        outbox.emitir(
                                dsl,
                                new EventoDominio(
                                        "notificaciones.recordatorio_debido",
                                        "programacion_recordatorio",
                                        obligacion.obligacionId(),
                                        Map.of(
                                                "usuarioId",
                                                        obligacion.usuarioId().toString(),
                                                "escalon",
                                                        escalonHoy.orElseThrow().name(),
                                                "periodoId", entrada.periodoId().toString()),
                                        UUID.fromString(ctx.traza().id())));
                    }
                    case CANCELADO_YA_PAGADO -> cancelados++;
                    case POSPUESTO_TOPE, SUPRIMIDO -> pospuestos++;
                }
                detalle.add(new DetalleObligacion(obligacion.obligacionId(), resultado.name()));
            }

            return new SalidaRecordatorios(
                    entrada.obligaciones().size(), enviados, cancelados, pospuestos, hayPropia, detalle);
        });
    }

    /**
     * Las filas que rigen: TODAS las de cada tramo (antes, el dia, gracia, despues), y en un tramo donde el grupo definio
     * las suyas, solo las del grupo.
     */
    static List<ProgramacionRepositorio.Escalon> vigentesDe(List<ProgramacionRepositorio.Escalon> escalones) {
        var delGrupo = escalones.stream()
                .filter(ProgramacionRepositorio.Escalon::esDelGrupo)
                .map(e -> EscaleraDeRecordatorios.escalonDe(e.desfaseDias()))
                .collect(Collectors.toSet());
        return escalones.stream()
                .filter(e -> e.esDelGrupo() || !delGrupo.contains(EscaleraDeRecordatorios.escalonDe(e.desfaseDias())))
                .toList();
    }

    public record Obligacion(UUID obligacionId, UUID usuarioId, boolean yaPago, boolean suprimido, int enviosPrevios) {}

    public record EntradaRecordatorios(
            UUID periodoId,
            Optional<UUID> grupoId,
            LocalDate vencimiento,
            boolean periodoAbierto,
            int topeDeEnvios,
            List<Obligacion> obligaciones) {}

    public record SalidaRecordatorios(
            int programados,
            int enviados,
            int cancelados,
            int pospuestos,
            boolean conEscaleraPropia,
            List<DetalleObligacion> detalle) {}

    public record DetalleObligacion(UUID obligacionId, String resultado) {}
}
