package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.transparencia.dominio.GrupoPerfecto;
import bo.aportaya.transparencia.dominio.puertos.PuntualidadDelCiclo;
import bo.aportaya.transparencia.infraestructura.LogroDeGrupoRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H3.S7.M3 · Al cerrarse el fondo de un grupo ({@code garantia.fondo_cerrado}, el cierre del ciclo), evalua el logro
 * «Grupo perfecto» y, si corresponde, lo otorga UNA vez por ciclo y avisa por el outbox
 * ({@code transparencia.grupo_perfecto_otorgado}) para que {@code garantia} adelante la devolucion del fondo.
 *
 * <p>Idempotente en dos capas: el evento ya consumido se descarta, y el logro tiene clave unica determinista
 * ({@link GrupoPerfecto#claveDeIdempotencia}). Si la puntualidad no se pudo saber, NO se registra el evento como
 * consumido: el mensaje se reintenta (fallar cerrado; nunca se asume puntual). Con atrasos en proceso de expediente
 * tampoco se consume: cuando el expediente quede firme o se resuelva, el cierre se vuelve a evaluar.
 *
 * <p>Supuesto, a confirmar con Pablo: un grupo tiene un solo ciclo, asi que el ciclo es 1 (el evento de cierre no lo
 * trae).
 */
@Service
public class OtorgarGrupoPerfecto {

    static final String CONSUMIDOR = "transparencia.grupo-perfecto-al-cerrar-el-fondo";
    static final String TIPO = "GRUPO_PERFECTO";
    static final int CICLO_UNICO = 1;
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e8");

    public enum Resultado {
        OTORGADO,
        YA_OTORGADO,
        NO_CORRESPONDE,
        PENDIENTE_DE_EXPEDIENTES,
        SIN_DATOS_DE_PUNTUALIDAD,
        DUPLICADO
    }

    /** Lo que dice el evento {@code garantia.fondo_cerrado}: identificadores, sin importes. */
    public record FondoCerrado(UUID eventoId, UUID correlationId, UUID grupoId) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final org.springframework.beans.factory.ObjectProvider<PuntualidadDelCiclo> puntualidad;
    private final LogroDeGrupoRepositorio logros;
    private final Outbox outbox;
    private final Reloj reloj;
    private final int minimoDeParticipantes;
    private final Consumidos consumidos = new Consumidos("transparencia");

    public OtorgarGrupoPerfecto(
            Datos datos,
            TransactionTemplate transaccion,
            org.springframework.beans.factory.ObjectProvider<PuntualidadDelCiclo> puntualidad,
            LogroDeGrupoRepositorio logros,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.logros.grupo-perfecto.minimo-de-participantes}") int minimoDeParticipantes) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.puntualidad = puntualidad;
        this.logros = logros;
        this.outbox = outbox;
        this.reloj = reloj;
        this.minimoDeParticipantes = minimoDeParticipantes;
    }

    public Resultado procesar(FondoCerrado e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        // La puntualidad se pregunta FUERA de la transaccion (llamada remota).
        // Sin adaptador del dueno (todavia no existe) o sin respuesta: no se decide, se reintenta.
        var fuente = puntualidad.getIfAvailable();
        java.util.Optional<
                        java.util.Map<
                                UUID, java.util.List<bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo>>>
                periodos;
        try {
            periodos = fuente == null ? java.util.Optional.empty() : fuente.de(e.grupoId());
        } catch (RuntimeException caido) {
            periodos = java.util.Optional.empty();
        }
        if (periodos.isEmpty()) {
            return Resultado.SIN_DATOS_DE_PUNTUALIDAD;
        }
        var veredicto = GrupoPerfecto.evaluar(true, periodos.get(), minimoDeParticipantes);
        if (veredicto == GrupoPerfecto.Veredicto.PENDIENTE_DE_EXPEDIENTES) {
            return Resultado.PENDIENTE_DE_EXPEDIENTES;
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            if (veredicto == GrupoPerfecto.Veredicto.NO_CORRESPONDE) {
                return Resultado.NO_CORRESPONDE;
            }
            String clave = GrupoPerfecto.claveDeIdempotencia(e.grupoId(), CICLO_UNICO);
            if (!logros.otorgar(dsl, e.grupoId(), CICLO_UNICO, TIPO, clave, ahora)) {
                return Resultado.YA_OTORGADO;
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "transparencia.grupo_perfecto_otorgado",
                            "logro_de_grupo",
                            e.grupoId(),
                            Map.of("grupoId", e.grupoId().toString(), "ciclo", Integer.toString(CICLO_UNICO)),
                            e.correlationId()));
            return Resultado.OTORGADO;
        }));
    }
}
