package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.infraestructura.CalendarioDeAportesRepositorio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * B-15 / F2.L1.M04 · {@code grupos.periodo_abierto}: un periodo acaba de pasar de {@code PROGRAMADO} a {@code ABIERTO}.
 * Con el calendario de aportes del periodo —el MISMO hecho que {@code GET /grupos/periodos/{id}/calendario-de-aportes}
 * ({@link CalendarioDeAportesRepositorio})— para que {@code aportes} genere las cuotas sin preguntar nada: un consumidor
 * no tiene el token de nadie.
 *
 * <p>Va por el outbox en la MISMA transaccion del {@code UPDATE} que abre el periodo (regla 98.3.3): si la apertura se
 * revierte, el evento tambien. Importes como cadena de dos decimales. Pacto:
 * {@code contratos/pactos/grupos-aportes-periodo-abierto.json}.
 */
final class PublicacionDePeriodoAbierto {

    static final String TIPO = "grupos.periodo_abierto";

    private static final CalendarioDeAportesRepositorio CALENDARIO = new CalendarioDeAportesRepositorio();

    private PublicacionDePeriodoAbierto() {}

    static void emitir(DSLContext dsl, Outbox outbox, UUID periodoId, OffsetDateTime abiertoEn, UUID correlationId) {
        var periodo = CALENDARIO
                .deLosCupos(dsl, periodoId)
                .orElseThrow(() -> new IllegalStateException("El periodo " + periodoId + " se abrio y no existe."));
        List<Map<String, Object>> cupos = periodo.cupos().stream()
                .map(c -> {
                    Map<String, Object> importe = new LinkedHashMap<>();
                    importe.put("monto", c.montoEsperado().monto().toPlainString());
                    importe.put("moneda", c.montoEsperado().moneda().name());
                    Map<String, Object> cupo = new LinkedHashMap<>();
                    cupo.put("cupoId", c.cupoId().toString());
                    cupo.put("participanteId", c.participanteId().toString());
                    c.usuarioId().ifPresent(u -> cupo.put("usuarioId", u.toString()));
                    cupo.put("montoEsperado", importe);
                    return cupo;
                })
                .toList();
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("periodoId", periodoId.toString());
        carga.put("grupoId", periodo.grupoId().toString());
        carga.put("numero", periodo.numero());
        carga.put("estado", periodo.estado());
        carga.put("fechaLimitePago", periodo.fechaLimitePago().toString());
        carga.put("fechaFinGracia", periodo.fechaFinGracia().toString());
        carga.put("fechaEntregaPrevista", periodo.fechaEntregaPrevista().toString());
        carga.put("abiertoEn", abiertoEn.toString());
        carga.put("cupos", cupos);
        outbox.emitir(dsl, new EventoDominio(TIPO, "periodo", periodoId, carga, correlationId));
    }
}
