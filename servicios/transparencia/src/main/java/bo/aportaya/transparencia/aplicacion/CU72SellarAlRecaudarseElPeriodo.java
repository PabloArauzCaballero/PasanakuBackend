package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-72 · F1.L5.M22 · el sello sin una persona: cuando aportes avisa que un periodo quedo recaudado
 * ({@code aportes.periodo_recaudado}), transparencia sella solo, con los hechos del mayor ({@link
 * CU72SellarDesdeElMayor}).
 *
 * <p><b>Ventana.</b> El bloque cubre {@code [fin del ultimo bloque del grupo, ocurridoEn)} (el primero arranca en el
 * primer hecho que el mayor tiene del grupo): las ventanas son contiguas y el intervalo del mayor es {@code [desde, hasta)}, asi que nada se
 * sella dos veces ni queda un hueco; un asiento que llega tarde cae en el bloque siguiente, aunque su fecha sea de una ventana ya sellada.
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
    /** tanda2-l3l5 H1.S2.M14: la entrega acreditada sella igual que el periodo recaudado, con su propia marca. */
    static final String CONSUMIDOR_ENTREGA = "transparencia.sello-por-entrega-acreditada";

    static final String MOTIVO_ENTREGA = "ENTREGA";
    /** H1.S2.M14: la disolucion cerrada tambien sella, con su propia marca. */
    static final String CONSUMIDOR_DISOLUCION = "transparencia.sello-por-disolucion-cerrada";

    static final String MOTIVO_DISOLUCION = "DISOLUCION";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e7");

    private final Datos datos;
    private final CadenaRepositorio cadenas;
    private final CU72SellarDesdeElMayor sello;
    private final Reloj reloj;
    private final Duration esperaDeAsientos;
    private final Consumidos consumidos = new Consumidos("transparencia");

    public CU72SellarAlRecaudarseElPeriodo(
            Datos datos,
            CadenaRepositorio cadenas,
            CU72SellarDesdeElMayor sello,
            Reloj reloj,
            @Value("${aportaya.sello-por-periodo.espera-de-asientos}") Duration esperaDeAsientos) {
        this.datos = datos;
        this.cadenas = cadenas;
        this.sello = sello;
        this.reloj = reloj;
        this.esperaDeAsientos = esperaDeAsientos;
    }

    @Transactional
    public Salida procesar(PeriodoRecaudado e) {
        return sellarVentana(CONSUMIDOR, e.periodoId(), e.grupoId(), MOTIVO, e.ocurridoEn(), e.correlationId());
    }

    /**
     * H1.S2.M14 · {@code entregas.desembolso_acreditado}: la entrega acreditada sella el grupo. Idempotente por ENTREGA
     * (reenvio, u orden acreditada de nuevo con otra referencia, no abre otro bloque); misma ventana y mismas garantias
     * transaccionales que el periodo recaudado.
     */
    @Transactional
    public Salida procesarEntrega(EntregaAcreditada e) {
        return sellarVentana(
                CONSUMIDOR_ENTREGA, e.entregaId(), e.grupoId(), MOTIVO_ENTREGA, e.acreditadoEn(), e.correlationId());
    }

    /** H1.S2.M14 · {@code garantia.disolucion_cerrada}: el grupo disuelto se sella una sola vez por disolucion. */
    @Transactional
    public Salida procesarDisolucion(DisolucionCerrada e) {
        return sellarVentana(
                CONSUMIDOR_DISOLUCION,
                e.disolucionId(),
                e.grupoId(),
                MOTIVO_DISOLUCION,
                e.cerradaEn(),
                e.correlationId());
    }

    private Salida sellarVentana(
            String consumidor, UUID idDelHecho, UUID grupoId, String motivo, OffsetDateTime hasta, UUID correlationId) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
        boolean nuevo = datos.conContexto(ctx, dsl -> consumidos.registrar(dsl, idDelHecho, consumidor));
        if (!nuevo) {
            return new Salida(Resultado.DUPLICADO, null);
        }
        var ultimo = datos.conContexto(ctx, dsl -> cadenas.hastaDelUltimoBloque(dsl, grupoId));
        if (ultimo.isPresent() && !hasta.isAfter(ultimo.get())) {
            // Ya cubierto por un bloque posterior (eventos fuera de orden): no hay ventana que sellar.
            return new Salida(Resultado.YA_CUBIERTO, null);
        }
        // Un bloque no cubre lo que todavia no paso: con la fecha adelantada de un aviso, lo que ocurriera despues
        // dentro
        // de esa ventana se daria por sellado.
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        boolean pasoLaEspera = !hasta.plus(esperaDeAsientos).isAfter(ahora);
        // El primer aviso de un grupo puede salir antes que su primer asiento, y mirando solo hasta el aviso no
        // apareceria nunca: pasada la espera, el primer bloque llega hasta ahora.
        boolean primeroHastaAhora = ultimo.isEmpty() && pasoLaEspera && sello.empiezaDespuesDe(grupoId, hasta);
        var bloque = sello.sellarAlDia(
                grupoId,
                motivo,
                ultimo,
                primeroHastaAhora || hasta.isAfter(ahora) ? ahora : hasta,
                () -> datos.conContexto(ctx, dsl -> cadenas.asientosSellados(dsl, grupoId)),
                ctx);
        if (bloque.isPresent()) {
            return new Salida(Resultado.SELLADO, bloque.get().bloqueId());
        }
        // Nada nuevo. Si el aviso es de recien, su asiento puede estar en camino: se reintenta. Si no, otro aviso ya
        // sello
        // lo suyo (dos a la vez) y esto termino bien; lo que apareciera despues lo recoge el sello siguiente.
        if (!pasoLaEspera) {
            throw CU72SellarDesdeElMayor.sinHechos();
        }
        return new Salida(Resultado.YA_SELLADO, null);
    }

    /** Lo que dice el pacto {@code aportes-transparencia-periodo-recaudado}: sin importes ni datos de personas. */
    public record PeriodoRecaudado(
            UUID eventoId,
            UUID correlationId,
            UUID periodoId,
            UUID grupoId,
            String motivo,
            OffsetDateTime ocurridoEn) {}

    /** Lo que dice el evento {@code entregas.desembolso_acreditado}: identificadores e instante, sin importes. */
    public record EntregaAcreditada(
            UUID eventoId, UUID correlationId, UUID entregaId, UUID grupoId, OffsetDateTime acreditadoEn) {}

    /** Lo que dice el evento {@code garantia.disolucion_cerrada}: identificadores e instante, sin importes. */
    public record DisolucionCerrada(
            UUID eventoId, UUID correlationId, UUID disolucionId, UUID grupoId, OffsetDateTime cerradaEn) {}

    public enum Resultado {
        SELLADO,
        DUPLICADO,
        YA_CUBIERTO,
        YA_SELLADO
    }

    public record Salida(Resultado resultado, UUID bloqueId) {}
}
