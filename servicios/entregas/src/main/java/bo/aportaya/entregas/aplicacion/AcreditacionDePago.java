package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaIntento;
import bo.aportaya.entregas.dominio.AsientoDeEntrega;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.entregas.infraestructura.DevolucionRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.TurnosEntregadosRepositorio.Entregado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * CU-28 · el proveedor confirmo el pago: la orden queda ACREDITADA, la entrega ENTREGADA y sale
 * {@code entregas.desembolso_acreditado} con la propuesta de asiento que escribe nucleo en el mayor (invariante 12).
 *
 * <p>Es el UNICO camino a ACREDITADA. Lo usan la orden en vuelo y, desde R10-37, la orden RETENIDA por desenlace
 * desconocido cuyo pago confirma el proveedor tarde (lo mas probable tras un timeout) y, desde R10-40, la misma orden
 * con la anulacion pedida ({@code ANULACION_PENDIENTE}): misma transicion, mismo evento, nada paralelo. El {@code UPDATE} lleva la precondicion de origen; repetido no vuelve a acreditar (quien llama corta
 * antes sobre una orden ya ACREDITADA) y {@code referencia_proveedor} es UNIQUE en la base.
 */
final class AcreditacionDePago {

    private final DesembolsoRepositorio desembolsos;
    private final EntregaRepositorio entregas;
    private final Outbox outbox;
    private final DevolucionRepositorio devoluciones = new DevolucionRepositorio();

    AcreditacionDePago(DesembolsoRepositorio desembolsos, EntregaRepositorio entregas, Outbox outbox) {
        this.desembolsos = desembolsos;
        this.entregas = entregas;
        this.outbox = outbox;
    }

    SalidaIntento acreditar(
            DSLContext dsl,
            Orden orden,
            EntradaRespuesta entrada,
            ContextoSesion ctx,
            OffsetDateTime ahora,
            List<String> desde) {
        // Se CIERRA el intento en curso, no se agrega otro: un intento es una
        // fila. Agregar una al contestar convertiria un intento en dos, y el
        // conteo que decide si se reintenta dejaria de significar algo.
        int numero = desembolsos
                .cerrarIntentoPendiente(dsl, orden.id(), ahora, "EXITOSO", null, entrada.mensajeProveedor(), null)
                .orElseGet(() -> desembolsos.intentosDe(dsl, orden.id()));
        if (!desembolsos.acreditar(dsl, orden.id(), entrada.referenciaProveedor(), ahora, desde)) {
            // REV-10 Info (9.ª): la orden esta bloqueada, asi que no deberia pasar; si pasa, nada se mueve (rollback).
            throw new IllegalStateException(
                    "CU-28 · la orden " + orden.id() + " no estaba en " + desde + " al acreditar");
        }

        var entrega = entregas.bloquear(dsl, orden.entregaId()).orElseThrow();
        entregas.cambiarEstado(
                dsl,
                entrega.id(),
                entrega.estado(),
                List.of("AUTORIZADA", "EN_PROCESO_DESEMBOLSO"),
                "ENTREGADA",
                entrega.version(),
                "El proveedor acredito el desembolso: referencia " + entrada.referenciaProveedor(),
                RegistroDelFondeo.autorDe(ctx),
                ahora);
        if (!desembolsos.guardarPagoEnLaEntrega(dsl, orden.id())) {
            // Con la orden y la entrega bloqueadas no deberia pasar; si pasa, nada se mueve (rollback).
            throw new IllegalStateException(
                    "CU-28 · la entrega " + entrega.id() + " no quedo con la fecha y el monto de su pago");
        }

        Map<String, Object> carga = new LinkedHashMap<>(Map.of(
                "entregaId", orden.entregaId().toString(),
                // tanda2-l3l5 H1.S2.M14 (aditivo, convivencia): lo que `transparencia` necesita para
                // sellar
                // el grupo sin una persona. El grupo es de la entrega; el instante, el de la
                // acreditacion.
                "grupoId", entrega.grupoId().toString(),
                "acreditadoEn", ahora.toString(),
                "referenciaProveedor", entrada.referenciaProveedor(),
                "monto", orden.monto().toString(),
                "moneda", orden.monto().moneda().name(),
                // Distingue el pago nuevo, tras una devolucion, del mismo aviso repetido.
                "numeroDePago", devoluciones.numeroDePago(dsl, orden.entregaId(), orden.id()),
                // El mayor lo escribe nucleo-financiero: aca viaja la propuesta que cuadra.
                "asiento",
                        new AsientoDeEntrega(
                                        orden.entregaId(),
                                        orden.monto(),
                                        entregas.deduccionesVigentes(
                                                dsl,
                                                orden.entregaId(),
                                                orden.monto().moneda()))
                                .comoCarga()));
        // A quien avisarle que cobro. Si el turno que publico grupos no lo dice, el campo no va: no se avisa a nadie.
        entregas.usuarioBeneficiario(dsl, entrega.id())
                .ifPresent(usuario -> carga.put("usuarioId", usuario.toString()));
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "entregas.desembolso_acreditado",
                        "orden_desembolso",
                        orden.id(),
                        carga,
                        UUID.fromString(ctx.traza().id())));
        TurnoEntregado.emitir(
                dsl,
                outbox,
                new Entregado(
                        entrega.id(),
                        entrega.grupoId(),
                        entrega.periodoId(),
                        entrega.turnoId(),
                        entrega.beneficiarioId()),
                ahora,
                UUID.fromString(ctx.traza().id()));

        return new SalidaIntento(orden.id(), "ACREDITADA", numero, null, true);
    }
}
