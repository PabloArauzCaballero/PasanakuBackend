package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.Corregida;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.DiaSinCotizacion;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.Formulario;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.FueraDeReporte;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.MedidoDeNuevo;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.SinFormulario;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.SinMedir;
import bo.aportaya.cumplimiento.infraestructura.FormulariosDeOperacionesRepositorio;
import bo.aportaya.cumplimiento.infraestructura.FormulariosDeOperacionesRepositorio.Filtro;
import bo.aportaya.cumplimiento.infraestructura.MedicionCorregidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-41 y CU-42 · lo que ve Cumplimiento: los formularios generados y el control de los que faltan. El permiso
 * ({@code OPERACIONES_RELEVANTES_VER}) lo exige la pagina y la politica de fila lo respalda.
 *
 * <p>Leer un formulario es leer datos financieros de una persona: cada pagina deja una fila de rastro por persona vista, en
 * la misma transaccion (regla 90.2.7). El control no nombra personas; de lo vuelto a medir trae importes, y por eso esa parte
 * tambien lo deja.
 */
@Service
public class ConsultarFormulariosDeOperaciones {

    static final CodigoError FILTRO_INVALIDO = CodigoError.de(41, 5);
    private static final Set<String> FORMULARIOS = Set.of("PCC-01", "ROG-01", "ROG-02", "ROG-03", "ROG-04");
    private static final Pattern PERIODO = Pattern.compile("\\d{4}-(0[1-9]|1[0-2])");
    private static final int DETALLE_DEL_CONTROL = 50;

    private final Datos datos;
    private final FormulariosDeOperacionesRepositorio operaciones;
    private final MedicionCorregidaRepositorio correcciones;
    private final Reloj reloj;
    private final int diasRevisados;
    private final int vigenciaEnDias;

    public ConsultarFormulariosDeOperaciones(
            Datos datos,
            FormulariosDeOperacionesRepositorio operaciones,
            MedicionCorregidaRepositorio correcciones,
            Reloj reloj,
            @Value("${cumplimiento.umbrales-uif.dias-de-control}") int diasRevisados,
            @Value("${cumplimiento.umbrales-uif.cotizacion.vigencia-dias}") int vigenciaEnDias) {
        this.datos = datos;
        this.operaciones = operaciones;
        this.correcciones = correcciones;
        this.reloj = reloj;
        this.diasRevisados = diasRevisados;
        this.vigenciaEnDias = vigenciaEnDias;
    }

    @Transactional
    public Pagina formularios(Pedido p, ContextoSesion ctx, String ipOrigen) {
        List<String> formularios =
                p.formularios() == null || p.formularios().isEmpty() ? List.copyOf(FORMULARIOS) : p.formularios();
        if (!FORMULARIOS.containsAll(formularios)
                || p.periodo().filter(x -> !PERIODO.matcher(x).matches()).isPresent()
                || p.antesDe().isPresent() != p.antesDeId().isPresent()) {
            throw new ErrorDeNegocio(
                    FILTRO_INVALIDO, "Filtro invalido: periodo o formulario desconocidos, o cursor a medias.");
        }
        var filtro = new Filtro(
                p.periodo().orElse(null),
                formularios,
                p.soloSinDeclaracion(),
                p.antesDe().orElse(null),
                p.antesDeId().orElse(null),
                p.limite());
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), Reloj.ZONA);
        List<Formulario> items = datos.conContexto(ctx, dsl -> {
            var leidos = operaciones.formularios(dsl, filtro);
            dejarRastro(dsl, leidos.stream().map(Formulario::titularId), ctx, ipOrigen, ahora);
            return leidos;
        });
        Optional<Formulario> ultimo = items.size() == p.limite() ? Optional.of(items.getLast()) : Optional.empty();
        return new Pagina(items, ultimo.map(Formulario::registradaEn), ultimo.map(Formulario::id));
    }

    private static void dejarRastro(
            DSLContext dsl, Stream<UUID> titulares, ContextoSesion ctx, String ipOrigen, OffsetDateTime ahora) {
        titulares
                .distinct()
                .forEach(titular -> RastroDeLectura.registrar(
                        dsl,
                        ctx.usuarioId(),
                        titular,
                        "HISTORIAL_PAGOS",
                        "CU-41: control de cumplimiento (deber de reserva: sin contenido)",
                        ipOrigen,
                        ahora));
    }

    /**
     * Lo que Tesoreria necesita para saber si hace falta cargar una cotizacion: cuantas esperan y de que dias. Se cuenta con rol
     * de sistema porque quien pregunta no ve las operaciones; solo salen numeros por dia.
     */
    @Transactional(readOnly = true)
    public List<DiaSinCotizacion> sinCotizacion(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> operaciones.sinCotizacion(dsl)));
    }

    @Transactional
    public Control control(ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), Reloj.ZONA);
        LocalDate hasta = ahora.toLocalDate();
        LocalDate desde = hasta.minusDays(diasRevisados);
        return datos.conContexto(ctx, dsl -> {
            var sinFormulario = operaciones.sinFormulario(dsl, desde, hasta, DETALLE_DEL_CONTROL);
            Optional<LocalDate> vigencia = operaciones.vigenciaDesde(dsl);
            // Sin ningun umbral activo no hay «antes»: todo lo que no se midio cuenta como falla.
            LocalDate corte = vigencia.orElse(LocalDate.EPOCH);
            var sinMedir = operaciones.sinMedir(dsl, corte, DETALLE_DEL_CONTROL);
            var fueraDeReporte = operaciones.fueraDeReporte(dsl, DETALLE_DEL_CONTROL);
            var corregidas = correcciones.corregidas(dsl, DETALLE_DEL_CONTROL);
            var medidos = correcciones.medidosDeNuevo(dsl, DETALLE_DEL_CONTROL);
            dejarRastro(
                    dsl,
                    Stream.concat(
                            corregidas.stream().map(Corregida::titularId),
                            medidos.stream().map(MedidoDeNuevo::titularId)),
                    ctx,
                    ipOrigen,
                    ahora);
            return new Control(
                    desde,
                    hasta,
                    vigencia,
                    operaciones.anterioresALaVigencia(dsl, corte),
                    sinFormulario.isEmpty() ? 0 : sinFormulario.getFirst().total(),
                    sinMedir.isEmpty() ? 0 : sinMedir.getFirst().total(),
                    sinFormulario,
                    sinMedir,
                    fueraDeReporte.isEmpty() ? 0 : fueraDeReporte.getFirst().total(),
                    fueraDeReporte,
                    correcciones.porVolverAMedir(dsl, vigenciaEnDias),
                    corregidas.isEmpty() ? 0 : corregidas.getFirst().total(),
                    corregidas,
                    medidos.isEmpty() ? 0 : medidos.getFirst().total(),
                    medidos);
        });
    }

    public record Pedido(
            Optional<String> periodo,
            List<String> formularios,
            boolean soloSinDeclaracion,
            Optional<OffsetDateTime> antesDe,
            Optional<UUID> antesDeId,
            int limite) {}

    public record Pagina(
            List<Formulario> items, Optional<OffsetDateTime> proximoAntesDe, Optional<UUID> proximoAntesDeId) {}

    /** Los totales son de todo lo revisado; las listas traen como mucho {@value #DETALLE_DEL_CONTROL}. */
    public record Control(
            LocalDate desde,
            LocalDate hasta,
            Optional<LocalDate> vigenciaDesde,
            int totalAnteriores,
            int totalSinFormulario,
            int totalSinMedir,
            List<SinFormulario> sinFormulario,
            List<SinMedir> sinMedir,
            int totalFueraDeReporte,
            List<FueraDeReporte> fueraDeReporte,
            int porVolverAMedir,
            int totalCorregidas,
            List<Corregida> corregidas,
            int totalMedidosDeNuevo,
            List<MedidoDeNuevo> medidosDeNuevo) {}
}
