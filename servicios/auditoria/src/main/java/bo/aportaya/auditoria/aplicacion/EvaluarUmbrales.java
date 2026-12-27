package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.dominio.Umbral;
import bo.aportaya.auditoria.infraestructura.AvisoDeUmbralRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorRepositorio.PuntoDeSerie;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * D4 · mira si el ultimo valor MENSUAL cruzo algun umbral. Solo el que ven las areas: un valor sin publicar no se puede
 * deducir de un aviso. El evento lleva el indicador y a quien avisar, nunca el valor.
 */
@Component
public class EvaluarUmbrales {

    public static final String TIPO_DEL_EVENTO = "auditoria.umbral_cruzado";

    /** Mayor que cualquier mes: la serie compara el periodo como texto. */
    private static final String SIN_TOPE = "9999-99";

    /** Cuantos meses atras se busca el ultimo publicado. */
    private static final int MESES = 12;

    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");

    private final AvisoDeUmbralRepositorio avisos;
    private final IndicadorRepositorio indicadores;
    private final Outbox outbox;
    private final Reloj reloj;

    public EvaluarUmbrales(
            AvisoDeUmbralRepositorio avisos, IndicadorRepositorio indicadores, Outbox outbox, Reloj reloj) {
        this.avisos = avisos;
        this.indicadores = indicadores;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** En la transaccion que guardo el valor: el aviso y su evento existen juntos o no existen. */
    void evaluar(DSLContext dsl, String codigo, UUID correlacion) {
        var activos = avisos.activosDe(dsl, codigo);
        if (activos.isEmpty()) {
            return;
        }
        LocalDate hoy = reloj.ahora().atZone(LA_PAZ).toLocalDate();
        for (Umbral u : activos) {
            Optional<PuntoDeSerie> ultimo = ultimoVisible(dsl, u);
            if (ultimo.filter(p -> u.cruza(p.valor())).isEmpty()) {
                continue;
            }
            var punto = ultimo.get();
            if (avisos.emitir(dsl, u.id(), hoy, punto.periodo(), punto.valor())) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                TIPO_DEL_EVENTO,
                                "aviso_de_umbral",
                                u.id(),
                                Map.of(
                                        "version", "1",
                                        "personaId", u.personaId().toString(),
                                        "codigo", codigo,
                                        "nombre", avisos.nombreDe(dsl, codigo).orElse(codigo),
                                        "dia", hoy.toString()),
                                correlacion));
            }
        }
    }

    private Optional<PuntoDeSerie> ultimoVisible(DSLContext dsl, Umbral u) {
        return indicadores
                .serieDe(dsl, u.codigo(), "GLOBAL", null, SIN_TOPE, "", u.unidad(), MESES, Publico.AREAS)
                .stream()
                .filter(PuntoDeSerie::visible)
                .reduce((anterior, siguiente) -> siguiente);
    }
}
