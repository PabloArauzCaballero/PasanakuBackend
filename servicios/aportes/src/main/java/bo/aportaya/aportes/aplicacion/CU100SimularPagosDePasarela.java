package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.dominio.PasarelaDePagos;
import bo.aportaya.aportes.infraestructura.PagosSimuladosRepositorio;
import bo.aportaya.aportes.infraestructura.PagosSimuladosRepositorio.PagoConOrden;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * EJEC-18 · los botones «Simular pago recibido» (app) y «Cargar pagos simulados» (backoffice) de la pasarela SIMULADA.
 * No es una pasarela paralela: cada aviso sale por {@link CU100EmitirAvisoDePagoSimulado} (el doble firma, CU-100
 * verifica firma y ventana, deduplica y concilia). Aca solo se decide QUE pago se avisa y si quien pide puede.
 *
 * <ul>
 *   <li>La persona: solo su pago ({@link PertenenciaDelParticipante#pagoEsDelUsuario}, la pertenencia la afirma
 *       {@code grupos} y falla cerrado). Lo ajeno o inexistente sale vacio y la web lo contesta 404.
 *   <li>El operador ({@code ADMIN_PLATAFORMA}, lo exige la web): los pagos del grupo y periodo pedidos. Un id que no
 *       es de ese grupo y periodo se informa {@code NO_ES_DEL_PERIODO} y no se avisa (chequeo a nivel de objeto).
 * </ul>
 *
 * <p>Idempotente por orden: el {@code idEvento} del aviso sale de la referencia de la orden, asi que dos clics devuelven
 * DUPLICADO y {@code uq_webhook_idem} impide la segunda fila. Cada aviso es su propia transaccion (la de
 * {@link CU100EmitirAvisoDePagoSimulado#emitir}) y deja su bitacora: un lote cortado a la mitad se reintenta sin
 * duplicar. Solo existe con la pasarela simulada en {@code local}/{@code test}.
 */
@Service
@Profile({"local", "test"})
@ConditionalOnProperty(name = "aportaya.aportes.pasarela.modo", havingValue = "simulada", matchIfMissing = true)
public class CU100SimularPagosDePasarela {

    private final Datos datos;
    private final PagosSimuladosRepositorio pagos;
    private final PasarelaDePagos pasarela;
    private final CU100EmitirAvisoDePagoSimulado avisos;
    private final PertenenciaDelParticipante pertenencia;

    public CU100SimularPagosDePasarela(
            Datos datos,
            PagosSimuladosRepositorio pagos,
            PasarelaDePagos pasarela,
            CU100EmitirAvisoDePagoSimulado avisos,
            PertenenciaDelParticipante pertenencia) {
        this.datos = datos;
        this.pagos = pagos;
        this.pasarela = pasarela;
        this.avisos = avisos;
        this.pertenencia = pertenencia;
    }

    /** El pago de la persona de la sesion, si su orden la emitio el doble. Vacio = 404 (ajeno, inexistente o sin orden). */
    public Optional<PagoSimulado> consultarMio(UUID pagoId, ContextoSesion ctx) {
        return mio(pagoId, ctx).map(PagoSimulado::de);
    }

    /** Avisa la orden del pago propio. Vacio = 404, como la consulta. */
    public Optional<Resultado> avisarMio(UUID pagoId, ContextoSesion ctx) {
        return mio(pagoId, ctx).map(p -> avisos.emitir(p.referenciaProveedor(), ctx));
    }

    /** Los pagos del grupo (y periodo) con orden simulada, para el backoffice. */
    public List<PagoSimulado> delGrupo(UUID grupoId, Optional<UUID> periodoId, ContextoSesion ctx) {
        return conOrden(grupoId, periodoId, ctx).stream().map(PagoSimulado::de).toList();
    }

    private Optional<PagoConOrden> mio(UUID pagoId, ContextoSesion ctx) {
        if (!pertenencia.pagoEsDelUsuario(pagoId, ctx)) {
            return Optional.empty();
        }
        return pertenencia
                .enLectura(() -> datos.conContexto(ctx, dsl -> pagos.uno(dsl, pagoId)))
                .filter(this::tieneOrdenSimulada);
    }

    private List<PagoConOrden> conOrden(UUID grupoId, Optional<UUID> periodoId, ContextoSesion ctx) {
        return pertenencia
                .enLectura(() -> datos.conContexto(ctx, dsl -> pagos.delGrupo(dsl, grupoId, periodoId)))
                .stream()
                .filter(this::tieneOrdenSimulada)
                .toList();
    }

    /**
     * El lote del backoffice. Sin {@code pagoIds}: todos los del periodo que no tienen aviso PROCESADO. Con ids: esos,
     * en el orden pedido; los que no son del grupo y periodo salen {@code NO_ES_DEL_PERIODO} sin avisarse.
     */
    public List<ResultadoDelLote> avisarLote(
            UUID grupoId, UUID periodoId, Optional<Set<UUID>> pagoIds, ContextoSesion ctx) {
        Map<UUID, PagoConOrden> delPeriodo = new LinkedHashMap<>();
        for (PagoConOrden p : conOrden(grupoId, Optional.of(periodoId), ctx)) {
            delPeriodo.put(p.pagoId(), p);
        }
        List<UUID> pedidos = pagoIds.<List<UUID>>map(List::copyOf).orElseGet(() -> delPeriodo.values().stream()
                .filter(p -> p.estadoAviso() != PagosSimuladosRepositorio.EstadoAviso.PROCESADO)
                .map(PagoConOrden::pagoId)
                .toList());
        List<ResultadoDelLote> resultados = new ArrayList<>(pedidos.size());
        for (UUID pagoId : pedidos) {
            PagoConOrden pago = delPeriodo.get(pagoId);
            if (pago == null) {
                resultados.add(new ResultadoDelLote(pagoId, EstadoDelLote.NO_ES_DEL_PERIODO, null));
                continue;
            }
            Resultado r = avisos.emitir(pago.referenciaProveedor(), ctx);
            resultados.add(new ResultadoDelLote(
                    pagoId, EstadoDelLote.valueOf(r.estado().name()), r.motivo()));
        }
        return resultados;
    }

    private boolean tieneOrdenSimulada(PagoConOrden pago) {
        return pasarela.consultarEstado(pago.referenciaProveedor()).isPresent();
    }

    /** {@code FIRMA_INVALIDA} no aparece: {@link CU100EmitirAvisoDePagoSimulado} la convierte en AP-CU100-12 (422). */
    public enum EstadoDelLote {
        PROCESADO,
        DUPLICADO,
        DESCARTADO,
        SIN_APLICAR,
        NO_ES_DEL_PERIODO
    }

    public record ResultadoDelLote(UUID pagoId, EstadoDelLote estado, String motivo) {}

    /** Lo que sale hacia la web: sin la referencia tecnica de la orden (no hace falta para pintar el boton). */
    public record PagoSimulado(UUID pagoId, UUID obligacionId, UUID periodoId, Dinero monto, EstadoAviso estadoAviso) {
        static PagoSimulado de(PagoConOrden p) {
            return new PagoSimulado(
                    p.pagoId(),
                    p.obligacionId(),
                    p.periodoId(),
                    p.monto(),
                    EstadoAviso.valueOf(p.estadoAviso().name()));
        }
    }

    /** El estado del aviso de la orden, tal como lo expone el contrato. */
    public enum EstadoAviso {
        SIN_AVISO,
        PROCESADO,
        DESCARTADO
    }
}
