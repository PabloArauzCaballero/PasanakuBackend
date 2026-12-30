package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-34 y R-TAR-08: deja el aviso de un precio nuevo a cada persona y, cuando consta en la bandeja de todas, lo dice una sola
 * vez con {@code notificaciones.aviso_de_tarifario_guardado}: recien ahi tarifas cuenta el preaviso. Cada persona es idempotente
 * por tarifario; cada tanda es una transaccion.
 */
@Service
public class AvisoDeTarifarioModificado {

    static final String TIPO = "TARIFARIO_MODIFICADO";
    static final String EVENTO_DE_SALIDA = "notificaciones.aviso_de_tarifario_guardado";
    private static final String CONSUMIDOR = "notificaciones.aviso_de_tarifario";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000034a2");
    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.of("America/La_Paz"));

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final AvisoPorTodosSusCanales avisos;
    private final Reloj reloj;
    private final Outbox outbox = new Outbox("notificaciones");
    private final Consumidos consumidos = new Consumidos("notificaciones");

    public AvisoDeTarifarioModificado(
            Datos datos, NotificacionRepositorio notificaciones, CU80DespacharNotificacion cu80, Reloj reloj) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.avisos = new AvisoPorTodosSusCanales(notificaciones, cu80);
        this.reloj = reloj;
    }

    /** Lo que publica tarifas (pacto {@code tarifas-notificaciones-tarifario-en-preaviso}). */
    public record EnPreaviso(UUID tarifarioId, OffsetDateTime entraEnVigencia, int diasPreaviso, UUID correlacion) {
        public EnPreaviso {
            if (diasPreaviso < 0) {
                throw new IllegalArgumentException("los dias de preaviso no pueden ser negativos");
            }
        }

        /** Solo exigen preaviso un aumento o un concepto nuevo: es lo unico que se avisa. */
        public boolean seAvisa() {
            return diasPreaviso > 0;
        }
    }

    /** @return cuantas de estas personas ya tienen el aviso en su bandeja */
    @Transactional
    public int tanda(EnPreaviso cambio, List<UUID> personas) {
        var ctx = contexto(cambio);
        var variables = Map.of("vigente_desde", FECHA.format(cambio.entraEnVigencia()));
        return datos.conContexto(ctx, dsl -> {
            int guardados = 0;
            for (UUID persona : personas) {
                String hecho = AvisoPorTodosSusCanales.claveDelHecho(TIPO, cambio.tarifarioId(), persona);
                avisos.despachar(dsl, cambio.tarifarioId(), new Aviso(TIPO, persona, variables), false, ctx);
                if (notificaciones.hayBandejaDelHecho(dsl, persona, hecho)) {
                    guardados++;
                }
            }
            return guardados;
        });
    }

    /** @return {@code true} si salio ahora el aviso de que consta en todas las bandejas */
    @Transactional
    public boolean cerrar(EnPreaviso cambio, Set<UUID> destinatarios, int guardados) {
        // Con nadie, o con alguien sin el aviso, no se dice nada: el preaviso no empieza.
        if (destinatarios.isEmpty() || guardados != destinatarios.size()) {
            return false;
        }
        var ctx = contexto(cambio);
        UUID marca = UUID.nameUUIDFromBytes(
                (EVENTO_DE_SALIDA + ":" + cambio.tarifarioId()).getBytes(StandardCharsets.UTF_8));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, marca, CONSUMIDOR)) {
                return false;
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            EVENTO_DE_SALIDA,
                            "tarifario",
                            cambio.tarifarioId(),
                            Map.of(
                                    "tarifarioId", cambio.tarifarioId().toString(),
                                    "guardadoEn",
                                            reloj.ahora()
                                                    .truncatedTo(ChronoUnit.MICROS)
                                                    .atOffset(ZoneOffset.UTC)
                                                    .toString(),
                                    "destinatarios", Integer.toString(destinatarios.size()),
                                    "guardados", Integer.toString(guardados)),
                            cambio.correlacion()));
            return true;
        });
    }

    private static ContextoSesion contexto(EnPreaviso cambio) {
        return ContextoSesion.deSistema(PROCESO, new Traza(cambio.correlacion().toString()));
    }
}
