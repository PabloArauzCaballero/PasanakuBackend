package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code aportes} dice que un periodo vencio sin completarse; {@code entregas} sabe a quien le tocaba cobrarlo y publica
 * {@code entregas.entrega_en_espera} para que esa persona se entere. No mueve plata ni cambia la entrega.
 */
@Service
public class AvisarEntregaEnEspera {

    static final String TIPO = "entregas.entrega_en_espera";
    static final String CONSUMIDOR = "entregas.periodo-sin-completar";

    /** El proceso que atiende el evento: fijo, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000004a3");

    public enum Resultado {
        AVISADA,
        /** El pago ya se pidio mientras el evento venia en camino: decir «en espera» seria falso. */
        YA_ORDENADA,
        /** El turno vino de un pacto anterior, sin el usuario: no se adivina a quien avisar. */
        SIN_USUARIO,
        DUPLICADO
    }

    /** Lo que trae {@code aportes.periodo_sin_completar}: solo identificadores. */
    public record PeriodoSinCompletar(UUID eventoId, UUID correlationId, UUID periodoId, UUID grupoId) {}

    private final Datos datos;
    private final TurnoDelGrupoRepositorio turnos;
    private final DesembolsoRepositorio desembolsos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("entregas");

    public AvisarEntregaEnEspera(
            Datos datos,
            TurnoDelGrupoRepositorio turnos,
            DesembolsoRepositorio desembolsos,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.turnos = turnos;
        this.desembolsos = desembolsos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public Resultado procesar(PeriodoSinCompletar evento) {
        ContextoSesion ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(evento.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, evento.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            // Sin el turno no se sabe a quien avisar: se reintenta y, si no llega, queda en la cola de fallos.
            var turno = turnos.delPeriodo(dsl, evento.periodoId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Todavia no se conoce el turno del periodo " + evento.periodoId()));
            if (!turno.grupoId().equals(evento.grupoId())) {
                throw new IllegalArgumentException("El turno del periodo es de otro grupo");
            }
            if (turno.titularUsuarioId() == null) {
                return Resultado.SIN_USUARIO;
            }
            if (desembolsos.pagoYaPedido(dsl, evento.periodoId())) {
                return Resultado.YA_ORDENADA;
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            TIPO,
                            "periodo",
                            evento.periodoId(),
                            Map.of(
                                    "periodoId", evento.periodoId().toString(),
                                    "grupoId", evento.grupoId().toString(),
                                    "usuarioId", turno.titularUsuarioId().toString(),
                                    "ocurridoEn",
                                            reloj.ahora()
                                                    .atOffset(ZoneOffset.UTC)
                                                    .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
                            evento.correlationId()));
            return Resultado.AVISADA;
        });
    }
}
