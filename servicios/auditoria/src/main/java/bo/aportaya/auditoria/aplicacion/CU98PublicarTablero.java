package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.AreasVisibles;
import bo.aportaya.auditoria.dominio.PublicacionParaLasAreas;
import bo.aportaya.auditoria.dominio.PublicacionParaLasAreas.MotivoOculto;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.dominio.SentidoDeMeta;
import bo.aportaya.auditoria.dominio.Variacion;
import bo.aportaya.auditoria.infraestructura.IndicadorEnCursoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-98 · Publicar el tablero de indicadores.
 *
 * <p>Que la direccion mire siempre los mismos numeros, calculados de la misma forma,
 * con su meta al lado — para discutir que hacer en vez de discutir de donde salio la
 * cifra.
 *
 * <p><b>Esta clase no calcula ningun indicador.</b> Lee lo que el trabajo de calculo
 * dejo en {@code indicador_kpi}, unido a la {@code definicion_indicador} con la que se
 * calculo, y decide tres cosas de publicacion: si cumple la meta, si el valor se puede
 * mostrar sin identificar personas, y como se lee la variacion. Calcular aca crearia
 * un segundo lugar donde nace el mismo numero, y entonces hay dos numeros.
 *
 * <p><b>La transaccion es de solo lectura</b> y existe igual: {@code conContexto}
 * exige una transaccion abierta para que {@code SET LOCAL} fije el contexto de RLS.
 * Sin eso, la consulta correria sin politica de fila y devolveria indicadores de
 * dimensiones que quien pregunta no puede ver — sin error y sin rastro.
 */
@Service
public class CU98PublicarTablero {

    private final Datos datos;
    private final IndicadorRepositorio indicadores;
    private final IndicadorSinValorRepositorio huecos;
    private final MargenMinimo margenMinimo;
    private final IndicadorEnCursoRepositorio enCurso;
    private final Reloj reloj;

    public CU98PublicarTablero(
            Datos datos,
            IndicadorRepositorio indicadores,
            IndicadorSinValorRepositorio huecos,
            MargenMinimo margenMinimo,
            IndicadorEnCursoRepositorio enCurso,
            Reloj reloj) {
        this.datos = datos;
        this.indicadores = indicadores;
        this.huecos = huecos;
        this.margenMinimo = margenMinimo;
        this.enCurso = enCurso;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public SalidaTablero ejecutar(EntradaTablero entrada, ContextoSesion ctx) {
        return ejecutar(entrada, ctx, AreasVisibles.TODAS, Publico.AREAS);
    }

    /**
     * Tableros por rol: solo las areas que quien pregunta puede ver. El filtro es del servidor y va ANTES de decidir
     * si el tablero es provisorio: lo que no se ve no condiciona la lectura de lo que si.
     */
    @Transactional(readOnly = true)
    public SalidaTablero ejecutar(EntradaTablero entrada, ContextoSesion ctx, Set<String> duenos, Publico publico) {
        Dimension dimension = Dimension.de(entrada.dimension());

        if (dimension != Dimension.GLOBAL && entrada.dimensionId().isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(98, 2), "La dimension " + dimension + " necesita el identificador de a quien mira.");
        }

        UUID dimensionId = entrada.dimensionId().orElse(null);

        return datos.conContexto(ctx, dsl -> {
            List<Indicador> cerrados =
                    indicadores.delPeriodo(dsl, entrada.periodo(), dimension.name(), dimensionId, publico).stream()
                            .filter(fila -> duenos.contains(fila.duenoFamilia()))
                            .map(fila -> publicar(dsl, fila, entrada, dimension, dimensionId, publico))
                            .toList();
            List<Indicador> publicados = dimension == Dimension.GLOBAL
                    ? TarjetasEnCurso.sumar(dsl, enCurso, reloj, entrada.periodo(), duenos, cerrados)
                    : cerrados;

            // Provisorio es del tablero entero y no de cada tarjeta: si un solo
            // indicador del periodo se calculo sin cuadrar, la lectura de todos queda
            // condicionada. Decirlo una vez arriba evita que alguien cite el unico que
            // estaba definitivo como si el resto tambien lo estuviera.
            boolean provisorio = publicados.stream().anyMatch(Indicador::provisorio);

            return new SalidaTablero(
                    entrada.periodo(),
                    dimension.name(),
                    entrada.dimensionId(),
                    provisorio,
                    publicados,
                    dimension == Dimension.GLOBAL ? sinValor(dsl, entrada.periodo(), duenos, publicados) : List.of());
        });
    }

    /** Los huecos del periodo con su motivo, solo de las areas que quien pregunta puede ver. */
    private List<SinValor> sinValor(
            org.jooq.DSLContext dsl, String periodo, Set<String> duenos, List<Indicador> publicados) {
        return huecos.delPeriodo(dsl, periodo, RegistroDeIndicadores.inicio(periodo)).stream()
                .filter(s -> duenos.contains(s.duenoFamilia()))
                // Lo ya publicado a las areas no se retira: el hueco no se dice al lado del valor.
                .filter(s -> publicados.stream().noneMatch(p -> p.codigo().equals(s.codigo())))
                .map(s -> new SinValor(s.codigo(), s.motivo(), s.calculadoEn(), s.corregido()))
                .toList();
    }

    private Indicador publicar(
            org.jooq.DSLContext dsl,
            IndicadorRepositorio.Fila fila,
            EntradaTablero entrada,
            Dimension dimension,
            UUID dimensionId,
            Publico publico) {

        // Sin meta no hay semaforo. `Optional` vacio y no `false`: decir «no cumple»
        // sobre un indicador que nadie se comprometio a mover es inventar un rojo.
        Optional<Boolean> cumpleMeta = fila.meta()
                .filter(meta -> fila.visible())
                .map(meta -> SentidoDeMeta.valueOf(fila.sentidoMeta()).cumple(fila.valor(), meta));

        boolean suprimido = !fila.visible();

        Optional<BigDecimal> variacion =
                suprimido ? Optional.empty() : variacionDe(dsl, fila, entrada, dimension, dimensionId, publico);

        List<PuntoDeSerie> serie = suprimido
                // Si el valor se suprime, la serie tambien: publicarla seria dar el
                // numero por la puerta de atras, y la supresion quedaria decorativa.
                ? List.of()
                : indicadores
                        .serieDe(
                                dsl,
                                fila.codigo(),
                                dimension.name(),
                                dimensionId,
                                entrada.periodo(),
                                fila.definicionVersion(),
                                fila.unidad(),
                                entrada.periodosDeSerie(),
                                publico)
                        .stream()
                        // Cada punto tiene su decision: que el periodo pedido se vea no
                        // habilita a mostrar uno viejo que quedo oculto.
                        .filter(IndicadorRepositorio.PuntoDeSerie::visible)
                        .map(punto -> new PuntoDeSerie(punto.periodo(), punto.valor(), punto.definicionVersion()))
                        .toList();

        return new Indicador(
                fila.codigo(),
                fila.nombre(),
                suprimido ? Optional.empty() : Optional.of(fila.valor()),
                fila.unidad(),
                fila.meta(),
                suprimido ? Optional.empty() : cumpleMeta,
                variacion,
                serie,
                suprimido
                        ? Optional.of(PublicacionParaLasAreas.motivo(
                                entrada.periodo(),
                                fila.minimoCasos(),
                                fila.personas(),
                                fila.margen(),
                                margenMinimo.porcentaje(),
                                IndicadorRepositorio.esImporte(fila.unidad()),
                                fila.soloLibro(),
                                RegistroDeIndicadores.aTiempo(fila.codigo(), entrada.periodo(), fila.calculadoEn())))
                        : Optional.empty(),
                // En un conteo, los casos SON el valor: decirlos seria mostrar lo que se oculto.
                suprimido ? Optional.empty() : fila.casos(),
                fila.minimoCasos(),
                fila.provisorio(),
                fila.familia(),
                fila.duenoFamilia(),
                fila.definicionVersion(),
                // Que se corrigio se dice; el valor anterior, no: restando se veria la operacion que lo cambio.
                fila.cantidadCorrecciones() > 0,
                suprimido
                        ? Optional.empty()
                        : indicadores.primerPeriodo(
                                dsl,
                                fila.codigo(),
                                dimension.name(),
                                dimensionId,
                                fila.unidad(),
                                entrada.periodo().length(),
                                publico),
                fila.calculadoEn());
    }

    /**
     * La variacion contra el periodo inmediatamente anterior. La guardada manda; si el calculo no la dejo, se deriva.
     * Nunca se inventa un cero, y no hay comparacion si el anterior falta, si se calculo con otra version de la
     * definicion o si quedo oculto (restando se deduciria).
     */
    private Optional<BigDecimal> variacionDe(
            org.jooq.DSLContext dsl,
            IndicadorRepositorio.Fila fila,
            EntradaTablero entrada,
            Dimension dimension,
            UUID dimensionId,
            Publico publico) {
        var anterior = indicadores.anteriorA(
                dsl,
                fila.codigo(),
                dimension.name(),
                dimensionId,
                entrada.periodo(),
                fila.definicionVersion(),
                fila.unidad(),
                publico);
        String inmediato = PeriodoDeTablero.de(entrada.periodo()).anterior().codigo();
        boolean comparable = anterior.filter(a -> a.periodo().equals(inmediato))
                .filter(a -> a.definicionVersion().equals(fila.definicionVersion()))
                .filter(IndicadorRepositorio.PuntoDeSerie::visible)
                .isPresent();
        if (!comparable) {
            return Optional.empty();
        }
        return fila.variacion()
                .or(() -> Variacion.entre(fila.valor(), anterior.map(IndicadorRepositorio.PuntoDeSerie::valor)));
    }

    /** Las tres que admite {@code ck_indicador_kpi_dimension}. Manda la tabla. */
    public enum Dimension {
        GLOBAL,
        POR_GRUPO,
        POR_ORGANIZADOR;

        static Dimension de(String valor) {
            try {
                return Dimension.valueOf(valor);
            } catch (IllegalArgumentException noExiste) {
                throw new ErrorDeNegocio(
                        CodigoError.de(98, 2),
                        "La dimension '" + valor + "' no existe: son GLOBAL, POR_GRUPO y POR_ORGANIZADOR.");
            }
        }
    }

    /** Un punto de la serie, en el lenguaje del caso de uso y no en el de la consulta. */
    public record PuntoDeSerie(String periodo, BigDecimal valor, String definicionVersion) {}

    public record EntradaTablero(String periodo, String dimension, Optional<UUID> dimensionId, int periodosDeSerie) {}

    public record SalidaTablero(
            String periodo,
            String dimension,
            Optional<UUID> dimensionId,
            boolean provisorio,
            List<Indicador> indicadores,
            List<SinValor> sinValor) {}

    /** Un indicador sin valor en el periodo: el motivo, y nunca un cero. {@code corregido}: antes se publico un valor. */
    public record SinValor(String codigo, String motivo, OffsetDateTime calculadoEn, boolean corregido) {}

    public record Indicador(
            String codigo,
            String nombre,
            Optional<BigDecimal> valor,
            String unidad,
            Optional<BigDecimal> meta,
            Optional<Boolean> cumpleMeta,
            Optional<BigDecimal> variacionPeriodoAnterior,
            List<PuntoDeSerie> serie,
            Optional<MotivoOculto> oculto,
            Optional<Integer> casos,
            int minimoCasos,
            boolean provisorio,
            String familia,
            String duenoFamilia,
            String definicionVersion,
            boolean corregido,
            Optional<String> datosDesde,
            OffsetDateTime calculadoEn) {}
}
