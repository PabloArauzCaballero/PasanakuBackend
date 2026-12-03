package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.infraestructura.LecturaDeEntregasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-22 / CU-28 · lo que el operador lee para decidir (EJEC10): la entrega por id y la bandeja.
 *
 * <p>El permiso lo exige la pagina (ENTREGA_AUTORIZAR, ENTREGA_EJECUTAR o AUDITORIA_LEER); aca se validan los filtros
 * por lista blanca (AP-CU22-15) y se calcula {@code puedoAutorizar}/{@code puedoEmitir} para no ofrecer un boton
 * muerto. Esa ayuda NO es la regla: autorizar y emitir la vuelven a decidir en su transaccion.
 */
@Service
public class ConsultarEntregas {

    static final Set<String> ESTADOS = Set.of(
            "ANULADA",
            "AUTORIZADA",
            "BLOQUEADA_POR_FONDO_INCOMPLETO",
            "BLOQUEADA_POR_VALIDACION",
            "CONFIRMADA",
            "ENTREGADA",
            "EN_PROCESO_DESEMBOLSO",
            "LISTA_PARA_ENTREGA",
            "PROGRAMADA",
            "RECHAZADA_POR_BENEFICIARIO",
            "REVERSADA");
    private static final List<String> POR_AUTORIZAR = List.of("PROGRAMADA", "LISTA_PARA_ENTREGA");

    private final Datos datos;
    private final LecturaDeEntregasRepositorio lecturas;
    private final Reloj reloj;

    public ConsultarEntregas(Datos datos, LecturaDeEntregasRepositorio lecturas, Reloj reloj) {
        this.datos = datos;
        this.lecturas = lecturas;
        this.reloj = reloj;
    }

    public record Vista(
            bo.aportaya.entregas.dominio.LecturaDeEntrega.Detalle detalle,
            List<bo.aportaya.entregas.dominio.LecturaDeEntrega.Deduccion> deducciones,
            boolean puedoAutorizar,
            boolean puedoEmitir) {}

    /** {@code omitidasSinTitular} (R10-06): del mismo filtro, cuantas no se muestran por no poder registrar a quien. */
    public record Pagina(
            List<bo.aportaya.entregas.dominio.LecturaDeEntrega.Fila> items,
            Optional<LocalDate> proximoFecha,
            Optional<UUID> proximoId,
            int omitidasSinTitular) {}

    /**
     * @param puedeAutorizar si la sesion tiene ENTREGA_AUTORIZAR
     * @param puedeEmitir si la sesion tiene ENTREGA_EJECUTAR
     */
    @Transactional
    public Vista ver(UUID entregaId, boolean puedeAutorizar, boolean puedeEmitir, String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var d = lecturas.detalle(dsl, entregaId).orElseThrow(() -> new EntregaNoEncontrada(entregaId));
            // R10-06 · regla 90.2.7: toda lectura de datos de cobro de una persona deja rastro con la persona. Si no se
            // sabe quien es, no se puede registrar: no se muestra (falla cerrado).
            if (d.afectado() == null) {
                throw new TitularNoConfirmado();
            }
            lecturas.registrarLectura(
                    dsl,
                    ctx.usuarioId(),
                    d.afectado(),
                    "Detalle de la entrega " + entregaId + " (CU-22)",
                    1,
                    ip,
                    ahora());
            boolean autorizable = puedeAutorizar && POR_AUTORIZAR.contains(d.estado());
            boolean emitible = puedeEmitir
                    && "AUTORIZADA".equals(d.estado())
                    && d.ordenId() == null
                    && !ctx.usuarioId().equals(d.autorizadaPor())
                    && "FONDEADO".equals(d.fondeoEstado());
            return new Vista(d, lecturas.deducciones(dsl, entregaId), autorizable, emitible);
        });
    }

    @Transactional
    public Pagina listar(
            Optional<String> bandeja,
            List<String> estados,
            Optional<LocalDate> despuesDeFecha,
            Optional<UUID> despuesDeId,
            int limite,
            String ip,
            ContextoSesion ctx) {
        List<String> filtro = estados == null ? List.of() : estados;
        if (despuesDeFecha.isPresent() != despuesDeId.isPresent()
                || (bandeja.isPresent() && !filtro.isEmpty())
                || !ESTADOS.containsAll(filtro)
                || bandeja.filter(b -> !b.equals("POR_AUTORIZAR") && !b.equals("POR_EMITIR"))
                        .isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(22, 15),
                    "Filtro de la bandeja invalido: bandeja y estados no van juntos, el estado tiene que existir y el"
                            + " cursor va completo (despuesDeFecha y despuesDeId).");
        }
        List<String> efectivos = bandeja.map(b -> b.equals("POR_AUTORIZAR") ? POR_AUTORIZAR : List.of("AUTORIZADA"))
                .orElse(filtro);
        boolean sinOrden = bandeja.filter("POR_EMITIR"::equals).isPresent();
        int[] omitidas = {0};
        var items = datos.conContexto(ctx, dsl -> {
            var filas = lecturas.listar(dsl, efectivos, sinOrden, despuesDeFecha, despuesDeId, limite);
            // R10-06: una fila del rastro por persona afectada en esta pagina, con cuantas de sus entregas se vieron.
            filas.stream()
                    .collect(java.util.stream.Collectors.groupingBy(
                            bo.aportaya.entregas.dominio.LecturaDeEntrega.Fila::afectado,
                            java.util.LinkedHashMap::new,
                            java.util.stream.Collectors.counting()))
                    .forEach((afectado, cuantas) -> lecturas.registrarLectura(
                            dsl,
                            ctx.usuarioId(),
                            afectado,
                            "Bandeja de entregas (CU-22)",
                            cuantas.intValue(),
                            ip,
                            ahora()));
            omitidas[0] = lecturas.omitidasSinTitular(dsl, efectivos, sinOrden);
            return filas;
        });
        // Pagina llena => puede haber mas: el cursor es la ultima fila. Pagina corta => se termino.
        var ultima = items.size() == limite
                ? Optional.of(items.get(items.size() - 1))
                : Optional.<bo.aportaya.entregas.dominio.LecturaDeEntrega.Fila>empty();
        return new Pagina(
                items,
                ultima.map(bo.aportaya.entregas.dominio.LecturaDeEntrega.Fila::fechaProgramada),
                ultima.map(bo.aportaya.entregas.dominio.LecturaDeEntrega.Fila::id),
                omitidas[0]);
    }

    private java.time.OffsetDateTime ahora() {
        return reloj.ahora().atOffset(java.time.ZoneOffset.UTC);
    }

    /** AP-CU22-20 · 503: no se puede registrar a quien afecta la lectura (sin titular confirmado); no se muestra. */
    public static class TitularNoConfirmado extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public TitularNoConfirmado() {
            super(
                    CodigoError.de(22, 20),
                    "Todavia no se puede confirmar de quien es el cobro de esta entrega: no se muestra hasta poder"
                            + " registrar la lectura.");
        }
    }

    /** AP-CU22-16 · 404: la entrega no existe. */
    public static class EntregaNoEncontrada extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public EntregaNoEncontrada(UUID entregaId) {
            super(CodigoError.de(22, 16), "Esa entrega no existe.");
        }
    }
}
