package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.infraestructura.IndicadorEnCursoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorGuardadoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorGuardadoRepositorio.Calculado;
import bo.aportaya.auditoria.infraestructura.IndicadorPublicadoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio.Hueco;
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
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-98 · el trabajo de calculo que faltaba, del lado de {@code auditoria}: guarda en {@code indicador_kpi} lo que
 * cada servicio dueño calculo y publico ({@code <modulo>.indicador_calculado}). Despues {@link CU98PublicarTablero}
 * lo publica con meta, privacidad y variacion.
 *
 * <p>En {@code indicador_kpi} solo entran periodos CERRADOS (tableros, ambiguedad A7). Un valor no se actualiza: si el
 * dueño lo recalculo y dio otra cosa, entra una correccion y el anterior queda (ADR-098). Lo calculado de un periodo
 * todavia abierto va aparte, a {@code indicador_en_curso}, y solo si es una cantidad sin minimo de personas: ahi no hay
 * historia, correcciones, publicacion a las areas ni avisos.
 */
@Service
public class RegistroDeIndicadores {

    public static final String CONSUMIDOR = "auditoria.indicadores-calculados";

    /** La de {@code indicador_kpi.valor}: se compara lo que la base guardaria, o un periodo se «corregiria» cada noche. */
    private static final int ESCALA = 4;

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000098");
    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");

    /** Dias que un indicador tarda en tener su valor despues del cierre: el dueño lo calcula recien entonces (C7). */
    private static final Map<String, Integer> MADURACION = Map.of("RETENCION_60D", 60);

    public enum Resultado {
        GUARDADO,
        /** El periodo ya tenia valor y este es el mismo, o es una foto que no se corrige. */
        YA_ESTABA,
        /** El dueño recalculo el periodo y dio otra cosa: se agrega, y el valor anterior queda. */
        CORREGIDO,
        DUPLICADO,
        /** Cantidad del mes abierto: quedo en {@code indicador_en_curso}. */
        EN_CURSO,
        /** De un periodo abierto y no es una cantidad no sensible del mes: no se guarda. */
        EN_CURSO_IGNORADO,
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
            Detras detras,
            boolean soloLibro) {}

    /** Las personas distintas que conto el dueño. {@code total} nulo: no las conto. {@code margen}, solo de un importe. */
    public record Detras(Long total, boolean esSaldo, BigDecimal margen) {
        public static final Detras SIN_CONTAR = new Detras(null, false, null);
    }

    /** Un periodo en que el dueño no tiene valor, y por que. */
    public record IndicadorSinValor(UUID eventoId, UUID correlationId, Hueco hueco) {}

    private final Datos datos;
    private final IndicadorGuardadoRepositorio indicadores;
    private final IndicadorSinValorRepositorio huecos;
    private final IndicadorPublicadoRepositorio publicados;
    private final MargenMinimo margenMinimo;
    private final EvaluarUmbrales umbrales;
    private final Reloj reloj;
    private final IndicadorEnCursoRepositorio enCurso;
    private final Consumidos consumidos = new Consumidos("auditoria");

    public RegistroDeIndicadores(
            Datos datos,
            IndicadorGuardadoRepositorio indicadores,
            IndicadorSinValorRepositorio huecos,
            IndicadorPublicadoRepositorio publicados,
            MargenMinimo margenMinimo,
            EvaluarUmbrales umbrales,
            Reloj reloj,
            IndicadorEnCursoRepositorio enCurso) {
        this.datos = datos;
        this.indicadores = indicadores;
        this.huecos = huecos;
        this.publicados = publicados;
        this.margenMinimo = margenMinimo;
        this.umbrales = umbrales;
        this.reloj = reloj;
        this.enCurso = enCurso;
    }

    @Transactional
    public Resultado registrar(IndicadorCalculado e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            if (deUnPeriodoAbierto(e)) {
                return guardarEnCurso(dsl, e);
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
                    e.detras().esSaldo(),
                    e.detras().margen(),
                    // Un saldo tambien: restando dos cierres se ve a quien salio, y cinco que entran en uno y salen en
                    // el
                    // siguiente no tapan a nadie entre el primero y el tercero. No hay cuenta de personas que alcance.
                    e.soloLibro() || e.detras().esSaldo(),
                    e.provisorio(),
                    e.calculadoEn());
            publicados.deAUno(dsl, e.codigo());
            Resultado resultado = guardar(dsl, e, calculado);
            publicar(dsl, e.codigo(), e.calculadoEn());
            umbrales.evaluar(dsl, e.codigo(), e.correlationId());
            return resultado;
        });
    }

    /**
     * Abierto cuando se calculo. El dueño solo publica asi el mes; un dia o un año se reconoce por venir marcado
     * provisorio. Se mira la fecha del calculo y no la de llegada: lo provisorio que llega tarde no se vuelve definitivo.
     */
    private static boolean deUnPeriodoAbierto(IndicadorCalculado e) {
        var rango = PeriodoDeTablero.de(e.periodo()).rango();
        LocalDate dia = e.calculadoEn().atZoneSameInstant(LA_PAZ).toLocalDate();
        return !dia.isBefore(rango.inicio())
                && !dia.isAfter(rango.fin())
                && (e.periodo().length() == 7 || e.provisorio());
    }

    /** El dueño ya filtra; aca se vuelve a exigir, con la definicion vigente, que es la que sabe del minimo. */
    private Resultado guardarEnCurso(DSLContext dsl, IndicadorCalculado e) {
        boolean cantidad = e.periodo().length() == 7
                && "CONTEO".equals(e.unidad())
                && !e.soloLibro()
                && !e.detras().esSaldo();
        if (!cantidad) {
            return Resultado.EN_CURSO_IGNORADO;
        }
        var definicion = indicadores.definicionVigente(dsl, e.codigo(), e.calculadoEn());
        if (definicion.isEmpty()) {
            return Resultado.SIN_DEFINICION;
        }
        if (definicion.get().minimoCasos() > 0) {
            return Resultado.EN_CURSO_IGNORADO;
        }
        enCurso.guardar(dsl, e.codigo(), e.nombre(), e.unidad(), e.periodo(), e.valor(), e.casos(), e.calculadoEn());
        return Resultado.EN_CURSO;
    }

    private Resultado guardar(DSLContext dsl, IndicadorCalculado e, Calculado calculado) {
        var guardado = indicadores.ultimoGuardado(dsl, calculado);
        if (guardado.isEmpty()) {
            indicadores.guardar(dsl, calculado, 0);
            return Resultado.GUARDADO;
        }
        // El importe de un dia que se habia retirado vuelve como correccion aunque sea el mismo.
        boolean igual = !guardado.get().retirado()
                && guardado.get().valor().compareTo(e.valor().setScale(ESCALA, RoundingMode.HALF_UP)) == 0
                && guardado.get().casos() == e.casos();
        boolean llegoTarde = guardado.get().calculadoEn().isAfter(e.calculadoEn());
        if (igual || llegoTarde || !e.reconstruible()) {
            return Resultado.YA_ESTABA;
        }
        indicadores.guardar(dsl, calculado, guardado.get().cantidadCorrecciones() + 1);
        return Resultado.CORREGIDO;
    }

    /** Lo de las areas sale cuando el mes ya no se recalcula, y desde ahi no cambia (ADR-098). */
    private void publicar(DSLContext dsl, String codigo, OffsetDateTime calculadoEn) {
        LocalDate hoy = calculadoEn.atZoneSameInstant(LA_PAZ).toLocalDate();
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        publicados.publicarMeses(dsl, codigo, hoy, espera(codigo), ahora, margenMinimo.porcentaje());
        publicados.publicarAnios(dsl, codigo, hoy, espera(codigo), ahora);
    }

    @Transactional
    public void registrarSinValor(IndicadorSinValor e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        datos.conContexto(ctx, dsl -> {
            if (consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                publicados.deAUno(dsl, e.hueco().codigo());
                huecos.guardar(dsl, e.hueco());
                publicar(dsl, e.hueco().codigo(), e.hueco().calculadoEn());
                // Ese calculo tambien pudo publicar un mes a las areas.
                umbrales.evaluar(dsl, e.hueco().codigo(), e.correlationId());
            }
            return null;
        });
    }

    /** Si ese calculo todavia entraba en la publicacion del periodo. */
    static boolean aTiempo(String codigo, String periodo, OffsetDateTime calculadoEn) {
        LocalDate cierre = PeriodoDeTablero.de(periodo).rango().fin();
        return !calculadoEn.atZoneSameInstant(LA_PAZ).toLocalDate().isAfter(cierre.plusDays(espera(codigo)));
    }

    private static int espera(String codigo) {
        return PublicacionDeIndicadores.DIAS_QUE_RECUPERA + MADURACION.getOrDefault(codigo, 0);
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
