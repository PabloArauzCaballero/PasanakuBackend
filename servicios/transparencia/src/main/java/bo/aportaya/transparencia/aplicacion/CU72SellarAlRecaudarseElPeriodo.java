package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-72 · F1.L5.M22 · el sello sin una persona: cuando aportes avisa que un periodo quedo recaudado
 * ({@code aportes.periodo_recaudado}), transparencia sella solo, con los hechos del mayor ({@link
 * CU72SellarDesdeElMayor}).
 *
 * <p><b>Ventana.</b> El bloque cubre {@code [fin del ultimo bloque del grupo, ocurridoEn)} (el primero arranca en el
 * inicio de los tiempos): las ventanas son contiguas y el intervalo del mayor es {@code [desde, hasta)}, asi que nada se
 * sella dos veces ni queda un hueco; un asiento que llega tarde cae en el bloque siguiente.
 *
 * <p><b>Idempotente por periodo, no por evento.</b> La marca ({@code evento_consumido}) se toma con el id del
 * PERIODO: el mismo periodo avisado de nuevo (reenvio, o {@code GRACIA_VENCIDA} despues de {@code COMPLETO}) no abre otro
 * bloque. La marca y el bloque van en la MISMA transaccion: si el dueño de los hechos no responde (503), el mayor no tiene
 * hechos (AP-CU72-06) o hay excepciones de conciliacion abiertas (AP-CU72-01), la excepcion sube, no queda ni marca ni
 * bloque, y el evento se reintenta.
 */
@Service
public class CU72SellarAlRecaudarseElPeriodo {

    static final String CONSUMIDOR = "transparencia.sello-por-periodo-recaudado";
    static final String MOTIVO = "PERIODO_RECAUDADO";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e7");
    private static final OffsetDateTime INICIO_DE_LOS_TIEMPOS = Instant.EPOCH.atOffset(ZoneOffset.UTC);

    private final Datos datos;
    private final CadenaRepositorio cadenas;
    private final CU72SellarDesdeElMayor sello;
    private final Consumidos consumidos = new Consumidos("transparencia");

    public CU72SellarAlRecaudarseElPeriodo(Datos datos, CadenaRepositorio cadenas, CU72SellarDesdeElMayor sello) {
        this.datos = datos;
        this.cadenas = cadenas;
        this.sello = sello;
    }

    @Transactional
    public Salida procesar(PeriodoRecaudado e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        boolean nuevo = datos.conContexto(ctx, dsl -> consumidos.registrar(dsl, e.periodoId(), CONSUMIDOR));
        if (!nuevo) {
            return new Salida(Resultado.DUPLICADO, null);
        }
        OffsetDateTime desde = datos.conContexto(ctx, dsl -> cadenas.hastaDelUltimoBloque(dsl, e.grupoId()))
                .orElse(INICIO_DE_LOS_TIEMPOS);
        OffsetDateTime hasta = e.ocurridoEn();
        if (!hasta.isAfter(desde)) {
            // Ya cubierto por un bloque posterior (eventos fuera de orden): no hay ventana que sellar.
            return new Salida(Resultado.YA_CUBIERTO, null);
        }
        var bloque = sello.sellar(e.grupoId(), MOTIVO, desde, hasta, ctx);
        return new Salida(Resultado.SELLADO, bloque.bloqueId());
    }

    /** Lo que dice el pacto {@code aportes-transparencia-periodo-recaudado}: sin importes ni datos de personas. */
    public record PeriodoRecaudado(
            UUID eventoId,
            UUID correlationId,
            UUID periodoId,
            UUID grupoId,
            String motivo,
            OffsetDateTime ocurridoEn) {}

    public enum Resultado {
        SELLADO,
        DUPLICADO,
        YA_CUBIERTO
    }

    public record Salida(Resultado resultado, UUID bloqueId) {}
}
