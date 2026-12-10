package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.SolvenciaDelFondo;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio.FondoActivo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F3.S3.M7 · la metrica de solvencia, EN SERIE y con alerta que sale del proceso: recorre los fondos vivos, evalua cada
 * uno ({@link EvaluarSolvenciaDelFondo}: saldo del mayor contra el umbral parametrizado) y, si baja del umbral, publica
 * {@code garantia.fondo_en_alerta} por el outbox, una vez por dia y fondo (supuesto S4, a confirmar con Pablo).
 *
 * <p>Un fondo que falla (mayor caido, moneda distinta) no frena a los demas: se cuenta como no verificable o fallido y la
 * vuelta sigue. El aviso lleva ids, moneda y faltante del FONDO (del grupo, no de una persona; regla 90.2.1).
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class SolvenciaPeriodicaDeLosFondos {

    private static final Logger LOG = LoggerFactory.getLogger(SolvenciaPeriodicaDeLosFondos.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f5");

    public record Vuelta(
            int evaluados, int solventes, int enAlerta, int noVerificables, int avisosPublicados, int fallidos) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final FondoRepositorio fondos;
    private final EvaluarSolvenciaDelFondo evaluar;
    private final Outbox outbox;
    private final Reloj reloj;

    public SolvenciaPeriodicaDeLosFondos(
            Datos datos,
            TransactionTemplate transaccion,
            FondoRepositorio fondos,
            EvaluarSolvenciaDelFondo evaluar,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.fondos = fondos;
        this.evaluar = evaluar;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    public Vuelta evaluarTodos(UUID correlationId) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
        List<FondoActivo> vivos = transaccion.execute(t -> datos.conContexto(ctx, fondos::activosPorGrupo));
        int solventes = 0;
        int alertas = 0;
        int noVerificables = 0;
        int avisos = 0;
        int fallidos = 0;
        OffsetDateTime inicioDelDia = reloj.hoy()
                .atStartOfDay()
                .atZone(java.time.ZoneId.of("America/La_Paz"))
                .toOffsetDateTime();
        for (var fondo : vivos) {
            try {
                SolvenciaDelFondo resultado = evaluar.evaluar(fondo.grupoId());
                switch (resultado.estado()) {
                    case SOLVENTE -> solventes++;
                    case NO_VERIFICABLE -> noVerificables++;
                    case EN_ALERTA -> {
                        alertas++;
                        boolean publicado = Boolean.TRUE.equals(transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
                            if (fondos.avisoDeAlertaDesde(
                                    dsl, fondo.id(), inicioDelDia.withOffsetSameInstant(ZoneOffset.UTC))) {
                                return false;
                            }
                            outbox.emitir(
                                    dsl,
                                    new EventoDominio(
                                            "garantia.fondo_en_alerta",
                                            "fondo_garantia",
                                            fondo.id(),
                                            Map.of(
                                                    "grupoId", fondo.grupoId().toString(),
                                                    "moneda", fondo.moneda().name(),
                                                    "faltante",
                                                            resultado
                                                                    .faltante()
                                                                    .orElseThrow()
                                                                    .toString(),
                                                    "umbral", resultado.umbral().toString()),
                                            correlationId));
                            return true;
                        })));
                        if (publicado) {
                            avisos++;
                        }
                    }
                }
            } catch (RuntimeException e) {
                fallidos++;
                LOG.warn(
                        "F3.S3.M7 · no se pudo evaluar el fondo {}: {}",
                        fondo.id(),
                        e.getClass().getSimpleName());
            }
        }
        return new Vuelta(vivos.size(), solventes, alertas, noVerificables, avisos, fallidos);
    }
}
