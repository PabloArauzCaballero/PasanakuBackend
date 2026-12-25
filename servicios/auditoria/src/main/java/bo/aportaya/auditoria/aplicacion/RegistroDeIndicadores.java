package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.dominio.VisibilidadDeIndicador;
import bo.aportaya.auditoria.infraestructura.IndicadorGuardadoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorGuardadoRepositorio.Calculado;
import bo.aportaya.auditoria.infraestructura.IndicadorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio.Hueco;
import bo.aportaya.auditoria.infraestructura.IndicadorVisibleRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.PublicacionDeIndicadores;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-98 · el trabajo de calculo que faltaba, del lado de {@code auditoria}: guarda en {@code indicador_kpi} lo que
 * cada servicio dueño calculo y publico ({@code <modulo>.indicador_calculado}). Despues {@link CU98PublicarTablero}
 * lo publica con meta, privacidad y variacion.
 *
 * <p>Solo llegan periodos CERRADOS (tableros, ambiguedad A7). Un valor no se actualiza: si el dueño lo recalculo y dio otra
 * cosa, entra una correccion y el anterior queda (ADR-098).
 */
@Service
public class RegistroDeIndicadores {

    public static final String CONSUMIDOR = "auditoria.indicadores-calculados";

    /** La de {@code indicador_kpi.valor}: se compara lo que la base guardaria, o un periodo se «corregiria» cada noche. */
    private static final int ESCALA = 4;

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000098");
    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");

    public enum Resultado {
        GUARDADO,
        /** El periodo ya tenia valor y este es el mismo, o es una foto que no se corrige. */
        YA_ESTABA,
        /** El dueño recalculo el periodo y dio otra cosa: se agrega, y el valor anterior queda. */
        CORREGIDO,
        DUPLICADO,
        /** AP-CU98-02: el codigo no tiene definicion vigente; sin ella el numero no se puede interpretar. */
        SIN_DEFINICION
    }

    public record IndicadorCalculado(
            UUID eventoId,
            UUID correlationId,
            String codigo,
            String nombre,
            BigDecimal valor,
            String unidad,
            String periodo,
            long casos,
            boolean provisorio,
            boolean reconstruible,
            OffsetDateTime calculadoEn,
            Detras detras) {}

    /** Las personas distintas que conto el dueño. {@code total} nulo: no las conto. */
    public record Detras(
            Long total, Set<String> partesOcultas, long enPartesOcultas, boolean esSaldo, boolean deImportes) {
        public static final Detras SIN_CONTAR = new Detras(null, Set.of(), 0, false, false);
    }

    /** Un periodo en que el dueño no tiene valor, y por que. */
    public record IndicadorSinValor(UUID eventoId, UUID correlationId, Hueco hueco) {}

    private final Datos datos;
    private final IndicadorGuardadoRepositorio indicadores;
    private final IndicadorSinValorRepositorio huecos;
    private final IndicadorVisibleRepositorio visibles;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("auditoria");

    public RegistroDeIndicadores(
            Datos datos,
            IndicadorGuardadoRepositorio indicadores,
            IndicadorSinValorRepositorio huecos,
            IndicadorVisibleRepositorio visibles,
            Reloj reloj) {
        this.datos = datos;
        this.indicadores = indicadores;
        this.huecos = huecos;
        this.visibles = visibles;
        this.reloj = reloj;
    }

    @Transactional
    public Resultado registrar(IndicadorCalculado e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            var definicion = indicadores.definicionVigente(dsl, e.codigo(), inicio(e.periodo()));
            if (definicion.isEmpty()) {
                // Se marca consumido igual: reprocesarlo no le crea una definicion. Queda el aviso.
                return Resultado.SIN_DEFINICION;
            }
            var calculado = new Calculado(
                    definicion.get().id(),
                    e.codigo(),
                    e.nombre(),
                    e.valor(),
                    e.unidad(),
                    e.periodo(),
                    e.casos(),
                    e.detras().total(),
                    e.provisorio(),
                    e.calculadoEn());
            visibles.deAUno(dsl, e.codigo());
            var guardado = indicadores.ultimoGuardado(dsl, calculado);
            if (guardado.isEmpty()) {
                UUID id = indicadores.guardar(dsl, calculado, 0);
                decidir(dsl, e, definicion.get().minimoCasos(), id, null);
                return Resultado.GUARDADO;
            }
            if (guardado.get().calculadoEn().isAfter(e.calculadoEn())) {
                // Llego tarde: lo que hay se calculo despues.
                return Resultado.YA_ESTABA;
            }
            // El importe de un dia que se habia retirado vuelve como correccion aunque sea el mismo.
            boolean igual = !guardado.get().retirado()
                    && guardado.get().valor().compareTo(e.valor().setScale(ESCALA, RoundingMode.HALF_UP)) == 0
                    && guardado.get().casos() == e.casos();
            UUID anterior = guardado.get().id();
            if (igual) {
                // Se decide otra vez: el mes que se retuvo porque faltaba un dia sale cuando ese dia llega.
                decidir(dsl, e, definicion.get().minimoCasos(), anterior, null);
                return Resultado.YA_ESTABA;
            }
            if (!e.reconstruible()) {
                return Resultado.YA_ESTABA;
            }
            UUID id = indicadores.guardar(dsl, calculado, guardado.get().cantidadCorrecciones() + 1);
            decidir(dsl, e, definicion.get().minimoCasos(), id, anterior);
            return Resultado.CORREGIDO;
        });
    }

    /** @param corregido el valor que este corrige, o nulo */
    private void decidir(DSLContext dsl, IndicadorCalculado e, int minimo, UUID id, UUID corregido) {
        var periodo = PeriodoDeTablero.de(e.periodo());
        LocalDate yaNoCambia = periodo.rango().fin().plusDays(PublicacionDeIndicadores.DIAS_QUE_RECUPERA);
        var valor = new VisibilidadDeIndicador.Valor(
                periodo,
                IndicadorRepositorio.esImporte(e.unidad()),
                e.detras().deImportes(),
                minimo,
                e.detras().total(),
                e.detras().partesOcultas(),
                e.detras().enPartesOcultas(),
                e.detras().esSaldo(),
                e.reconstruible()
                        && e.calculadoEn()
                                .atZoneSameInstant(LA_PAZ)
                                .toLocalDate()
                                .isBefore(yaNoCambia),
                new VisibilidadDeIndicador.Medida(e.valor(), e.casos()));
        for (Publico publico : Publico.values()) {
            boolean yaLoVieron = corregido != null && visibles.seMuestra(dsl, corregido, publico);
            boolean seMuestra = yaLoVieron
                    // El libro ya ve la operacion que lo cambio. Los demas la verian restando: no se les muestra el
                    // nuevo.
                    ? publico == Publico.LIBRO || minimo <= 0
                    : VisibilidadDeIndicador.seMuestra(
                            publico, valor, visibles.yaMostrado(dsl, e.codigo(), e.unidad(), e.periodo(), publico));
            if (seMuestra) {
                visibles.mostrar(dsl, id, publico, reloj.ahora().atOffset(ZoneOffset.UTC));
            }
        }
    }

    @Transactional
    public void registrarSinValor(IndicadorSinValor e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        datos.conContexto(ctx, dsl -> {
            if (consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                huecos.guardar(dsl, e.hueco());
            }
            return null;
        });
    }

    /** El primer instante del periodo AAAA, AAAA-MM o AAAA-MM-DD, en hora de La Paz. */
    static OffsetDateTime inicio(String periodo) {
        LocalDate dia =
                switch (periodo.length()) {
                    case 4 -> LocalDate.of(Integer.parseInt(periodo), 1, 1);
                    case 7 -> LocalDate.parse(periodo + "-01");
                    case 10 -> LocalDate.parse(periodo);
                    default -> throw new IllegalArgumentException("Periodo invalido: " + periodo);
                };
        return dia.atStartOfDay(LA_PAZ).toOffsetDateTime();
    }
}
