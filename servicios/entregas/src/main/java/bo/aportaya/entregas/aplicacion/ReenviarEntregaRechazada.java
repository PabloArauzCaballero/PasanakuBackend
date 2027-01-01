package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.LecturaDelReenvio.Mirada;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.ConstanciaPedida;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Impedimento;
import bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.LecturaDelBeneficiarioRepositorio;
import bo.aportaya.entregas.infraestructura.ReenvioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * CU-28 · R-DES-11 · volver a enviar una entrega cuya orden rechazo el banco, entre DOS personas: una carga la constancia
 * del banco de que no se pago y lo pide; otra lo aprueba con su segundo factor. Aprobar emite la orden nueva por el
 * mismo camino y con las mismas barreras de dinero que {@link CU28EmitirDesembolso}.
 */
@Service
public class ReenviarEntregaRechazada {

    private static final Logger BITACORA = LoggerFactory.getLogger(ReenviarEntregaRechazada.class);
    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");
    private static final CodigoError SOLO_OPERADOR = CodigoError.de(28, 14);

    private final Datos datos;
    private final TransactionOperations transaccion;
    private final ReenvioRepositorio reenvios;
    private final EntregaRepositorio entregas;
    private final LecturaDelReenvio lectura;
    private final LecturaDelBeneficiarioRepositorio rastro = new LecturaDelBeneficiarioRepositorio();
    private final MedidaDeCuenta medidas;
    private final CU28EmitirDesembolso emision;
    private final Reloj reloj;
    private final boolean habilitado;

    public ReenviarEntregaRechazada(
            Datos datos,
            TransactionOperations transaccion,
            ReenvioRepositorio reenvios,
            EntregaRepositorio entregas,
            CuentaDestinoRepositorio cuentas,
            MedidaDeCuenta medidas,
            CU28EmitirDesembolso emision,
            Reloj reloj,
            @Value("${aportaya.entrega-reenvio.habilitado:false}") boolean habilitado) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.reenvios = reenvios;
        this.entregas = entregas;
        this.lectura = new LecturaDelReenvio(reenvios, entregas, cuentas);
        this.medidas = medidas;
        this.emision = emision;
        this.reloj = reloj;
        this.habilitado = habilitado;
    }

    /** Lo que ve la pantalla. {@code impedimento} nulo: se puede. */
    public record Estado(
            UUID ordenId,
            UUID entregaId,
            Dinero monto,
            Impedimento impedimento,
            List<ReenvioDeEntrega.Orden> porDocumentar,
            ReenvioDeEntrega.Pedido pedido,
            UUID ordenNueva,
            Destino destino) {}

    /** La cuenta a la que saldria la plata, solo enmascarada. {@code yaRechazo}: el banco ya rechazo un envio a ella. */
    public record Destino(UUID cuentaId, String banco, String numeroEnmascarado, boolean yaRechazo) {}

    public record Aprobado(UUID ordenId, UUID entregaId, String estado, boolean esNueva) {}

    public Estado consultar(UUID ordenId, String ip, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, SOLO_OPERADOR);
        return enTransaccion(ctx, dsl -> mostrar(dsl, ordenId, ip, ctx));
    }

    public Estado pedir(UUID ordenId, List<ConstanciaPedida> constancias, String ip, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, SOLO_OPERADOR);
        exigirEncendido();
        var porOrden = ExigenciasDelReenvio.porOrden(constancias);
        return enTransaccion(ctx, dsl -> {
            var antes = mirar(dsl, ordenId);
            var reenvio =
                    lectura.bloqueando(dsl, ordenId, antes.entregaId(), ahora()).reenvio();
            ExigenciasDelReenvio.exigirSinImpedimento(reenvio, ordenId);
            var hoy = LocalDate.ofInstant(reloj.ahora(), LA_PAZ);
            if (!reenvio.cubren(porOrden, hoy, LA_PAZ)) {
                throw new ReenvioRechazado.ConstanciaInvalida();
            }
            if (reenvio.yaPedidoAsi(ordenId, porOrden, ctx.usuarioId())) {
                return mostrar(dsl, ordenId, ip, ctx);
            }
            var ahora = ahora();
            for (var o : reenvio.porDocumentar()) {
                var c = porOrden.get(o.id());
                ExigenciasDelReenvio.exigirEscrita(
                        reenvios.documentar(dsl, o.id(), c.referencia().strip(), c.fecha(), ctx.usuarioId(), ahora));
            }
            ExigenciasDelReenvio.exigirEscrita(reenvios.pedir(dsl, ordenId, UUID.randomUUID(), ctx.usuarioId(), ahora));
            anotar(dsl, ordenId, "ACTUALIZACION", "Pide volver a enviar con la constancia del banco", ctx);
            BITACORA.info("reenvio de la orden {}: pedido por {}", ordenId, ctx.usuarioId());
            return mostrar(dsl, ordenId, ip, ctx);
        });
    }

    /** Idempotente: el doble toque o el reintento devuelven la orden que ya salio. */
    public Aprobado aprobar(
            UUID ordenId, UUID pedidoId, UUID cuentaDestinoId, String evidenciaMfa, ContextoSesion ctx) {
        ActoDeOperador.exigir(ctx, SOLO_OPERADOR);
        var mirada = enTransaccion(ctx, dsl -> mirar(dsl, ordenId));
        var previa = yaAprobada(mirada, ordenId, pedidoId, ctx);
        if (previa != null) {
            return previa;
        }
        exigirEncendido();
        ExigenciasDelReenvio.exigirAprobable(mirada.reenvio(), ordenId, pedidoId, ctx.usuarioId());
        // Sin convivencia: es una operacion nueva, no hay clientes que todavia no manden la evidencia.
        if (evidenciaMfa == null || evidenciaMfa.isBlank()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(28, 10), "Confirmá el reenvío con tu segundo factor y volvé a intentarlo.");
        }
        try {
            return emitir(mirada, ordenId, pedidoId, cuentaDestinoId, evidenciaMfa, ctx);
        } catch (ErrorDeNegocio perdio) {
            // Otro pedido identico gano la carrera (el mismo boton dos veces): se devuelve su orden.
            var ganadora = yaAprobada(enTransaccion(ctx, dsl -> mirar(dsl, ordenId)), ordenId, pedidoId, ctx);
            if (ganadora != null) {
                return ganadora;
            }
            throw perdio;
        }
    }

    private Aprobado emitir(
            Mirada mirada, UUID ordenId, UUID pedidoId, UUID cuentaDestinoId, String evidenciaMfa, ContextoSesion ctx) {
        var entrega = mirada.entrega();
        var cuenta = mirada.destino()
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(28, 2),
                        "La persona que cobra no tiene una cuenta verificada a la que enviarle."));
        ExigenciasDelReenvio.exigirLaCuentaMirada(mirada, cuentaDestinoId);
        // La medida vive en identidad: se pregunta fuera de la transaccion; sin respuesta, se retiene.
        boolean retenida = medidas.consultar(cuenta.usuarioId()) != MedidaDeCuenta.Respuesta.LIBRE;
        var anterior = mirada.reenvio().orden(ordenId).orElseThrow();
        var entrada = new CU28EmitirDesembolso.EntradaOrden(
                entrega.id(),
                anterior.proveedorId(),
                cuenta.id(),
                "Reenvio de la entrega del pozo",
                "reenvio-" + ordenId,
                retenida,
                evidenciaMfa);
        var salida = emision.emitirConfirmando(entrada, ctx, new AlrededorDeLaEmision() {
            @Override
            public void antes(DSLContext dsl) {
                var ahoraMismo = lectura.bloqueando(dsl, ordenId, entrega.id(), ahora());
                ExigenciasDelReenvio.exigirAprobable(ahoraMismo.reenvio(), ordenId, pedidoId, ctx.usuarioId());
                ExigenciasDelReenvio.exigirLaCuentaMirada(ahoraMismo, cuentaDestinoId);
            }

            @Override
            public void despues(DSLContext dsl, UUID ordenNueva) {
                if (!reenvios.aprobar(dsl, ordenId, pedidoId, ctx.usuarioId(), ordenNueva, ahora())) {
                    throw new ReenvioRechazado.PedidoCambiado();
                }
                anotar(dsl, ordenId, "APROBACION", "Aprueba volver a enviar: sale otra orden", ctx);
            }
        });
        BITACORA.info(
                "reenvio de la orden {}: aprobado por {}, sale la orden {}",
                ordenId,
                ctx.usuarioId(),
                salida.ordenId());
        return new Aprobado(salida.ordenId(), entrega.id(), salida.estado(), salida.esNueva());
    }

    private Aprobado yaAprobada(Mirada mirada, UUID ordenId, UUID pedidoId, ContextoSesion ctx) {
        var orden = mirada.reenvio().orden(ordenId).orElseThrow();
        if (!ctx.usuarioId().equals(orden.aprobadoPor())
                || !pedidoId.equals(orden.pedido().id())) {
            return null;
        }
        var nueva = mirada.reenvio().orden(orden.ordenNueva()).orElseThrow();
        return new Aprobado(nueva.id(), mirada.entregaId(), nueva.estado(), false);
    }

    private void exigirEncendido() {
        if (!habilitado) {
            throw new ReenvioRechazado.Apagado();
        }
    }

    private Mirada mirar(DSLContext dsl, UUID ordenId) {
        return lectura.mirar(dsl, ordenId, ahora());
    }

    /** El estado trae la cuenta de quien cobra: queda quien la miro, tambien con el interruptor apagado (regla 90.2.7). */
    private Estado mostrar(DSLContext dsl, UUID ordenId, String ip, ContextoSesion ctx) {
        var mirada = mirar(dsl, ordenId);
        mirada.destino()
                .ifPresent(c -> rastro.registrarRevisionParaReenvio(dsl, ctx.usuarioId(), c.usuarioId(), ip, ahora()));
        return estado(mirada, ordenId);
    }

    private Estado estado(Mirada m, UUID ordenId) {
        var orden = m.reenvio().orden(ordenId).orElseThrow();
        // Lo definitivo se dice antes que el interruptor: una ya enviada no cambia por encenderlo.
        var impedimento = m.reenvio()
                .impedimento(ordenId)
                .filter(i -> habilitado || i == Impedimento.YA_ENVIADA || i == Impedimento.NO_RECHAZADA)
                .orElse(habilitado ? null : Impedimento.REENVIO_APAGADO);
        return new Estado(
                ordenId,
                m.entregaId(),
                m.entrega().neto(),
                impedimento,
                m.reenvio().porDocumentar(),
                orden.pedido(),
                orden.ordenNueva(),
                m.destino()
                        .map(c -> new Destino(c.id(), c.entidad(), c.enmascarado(), m.yaRechazo()))
                        .orElse(null));
    }

    private void anotar(DSLContext dsl, UUID ordenId, String accion, String motivo, ContextoSesion ctx) {
        reenvios.bitacora(
                dsl,
                ordenId,
                accion,
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()),
                motivo,
                ahora());
    }

    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return transaccion.execute(t -> datos.conContexto(ctx, trabajo::apply));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
