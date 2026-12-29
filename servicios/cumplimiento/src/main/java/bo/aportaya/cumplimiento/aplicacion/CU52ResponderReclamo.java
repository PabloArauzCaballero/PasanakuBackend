package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaRespuesta;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.SalidaReclamo;
import bo.aportaya.cumplimiento.dominio.DevolucionDelReclamo;
import bo.aportaya.cumplimiento.dominio.DevolucionQueCorresponde;
import bo.aportaya.cumplimiento.dominio.DevolucionQueCorresponde.Reclamado;
import bo.aportaya.cumplimiento.infraestructura.GobiernoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.ReclamoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-52, paso 5 · responder y cerrar. Un FAVORABLE sin plata de vuelta es darle la razon a alguien de mentira (R-CON-04), y con
 * la devolucion de otro caso tambien: se comprueba con {@code tarifas} que sea la de este reclamo (R-CON-10).
 */
@Service
public class CU52ResponderReclamo {

    private final Datos datos;
    private final ReclamoRepositorio reclamos;
    private final GobiernoRepositorio gobierno;
    private final DevolucionDelReclamo devoluciones;
    private final Outbox outbox;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;
    private final int diasHabilesDeRespuesta;

    public CU52ResponderReclamo(
            Datos datos,
            ReclamoRepositorio reclamos,
            GobiernoRepositorio gobierno,
            DevolucionDelReclamo devoluciones,
            Outbox outbox,
            Reloj reloj,
            PlatformTransactionManager transacciones,
            @Value("${aportaya.reclamos.dias-habiles-de-respuesta}") int diasHabilesDeRespuesta) {
        this.datos = datos;
        this.reclamos = reclamos;
        this.gobierno = gobierno;
        this.devoluciones = devoluciones;
        this.outbox = outbox;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
        this.diasHabilesDeRespuesta = diasHabilesDeRespuesta;
    }

    public SalidaReclamo responder(EntradaRespuesta entrada, ContextoSesion ctx) {
        // La pregunta a tarifas va fuera de la transaccion: es una llamada de red. Lo que se comprueba no cambia
        // despues, porque
        // una devolucion autorizada es final; y si otro cierra el reclamo mientras tanto, decide el UPDATE.
        if (entrada.devolucionId() != null) {
            exigirQueCorresponda(entrada, ctx);
        }
        return transaccion.execute(t -> cerrar(entrada, ctx));
    }

    private void exigirQueCorresponda(EntradaRespuesta entrada, ContextoSesion ctx) {
        var abierto = transaccion.execute(t -> datos.conContexto(
                ctx, dsl -> reclamos.porId(dsl, entrada.reclamoId()).filter(r -> !"CERRADO".equals(r.estado()))));
        if (abierto.isEmpty()) {
            return; // inexistente, reintento o cerrado con otra respuesta: lo dice cerrar(), sin depender de tarifas.
        }
        var r = abierto.get();
        var respuesta = devoluciones.ver(entrada.devolucionId());
        var impedimento =
                switch (respuesta.estado()) {
                    case NO_DISPONIBLE ->
                        throw new ErrorDeNegocio(
                                CodigoError.de(52, 11),
                                "No pudimos comprobar la devolucion. El reclamo sigue abierto: proba de nuevo.");
                    case INEXISTENTE -> Optional.of("Esa devolucion no es de este reclamo.");
                    case HALLADA ->
                        DevolucionQueCorresponde.impedimento(
                                new Reclamado(r.id(), r.usuarioId(), r.montoReclamado(), r.moneda()),
                                entrada.resultado(),
                                respuesta.devolucion());
                };
        if (impedimento.isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(52, 10), impedimento.get());
        }
    }

    private SalidaReclamo cerrar(EntradaRespuesta entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var reclamo = reclamos.porId(dsl, entrada.reclamoId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(52, 5), "Ese reclamo no existe."));

            // AP-CU52-03 · R-CON-04. Se comprueba antes de escribir para poder explicar
            // el rechazo, aunque ck_reclamo_reparacion tambien lo frenaria.
            if ("FAVORABLE".equals(entrada.resultado())
                    && reclamo.montoReclamado() != null
                    && entrada.devolucionId() == null) {
                throw new ErrorDeNegocio(
                        CodigoError.de(52, 3),
                        "Un reclamo favorable con monto exige la devolucion asociada (R-CON-04).");
            }

            OffsetDateTime limite =
                    reclamo.plazoProrrogadoHasta() != null ? reclamo.plazoProrrogadoHasta() : reclamo.plazoRespuesta();

            if (!reclamos.cerrar(
                    dsl,
                    entrada.reclamoId(),
                    entrada.resultado(),
                    entrada.respuesta(),
                    entrada.devolucionId(),
                    ctx.usuarioId(),
                    ahora)) {
                // AP-CU52-16: la escritura no toca el reclamo de quien responde.
                if (reclamo.usuarioId().equals(ctx.usuarioId())) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(52, 16), "No podes responder tu propio reclamo: lo atiende otra persona.");
                }
                // Reintento seguro: la misma respuesta del mismo responsable es el recibo de antes.
                if (ReintentoDeRespuesta.esLaMisma(dsl, entrada, ctx)) {
                    return new SalidaReclamo(entrada.reclamoId(), null, limite, diasHabilesDeRespuesta, "CERRADO");
                }
                throw new ErrorDeNegocio(CodigoError.de(52, 6), "Ese reclamo ya estaba cerrado con otra respuesta.");
            }
            boolean fueraDePlazo = ahora.isAfter(limite);
            if (fueraDePlazo) {
                // AP-CU52-04: se responde igual, y el incumplimiento queda visible.
                gobierno.abrirHallazgo(
                        dsl,
                        "REC-" + entrada.reclamoId().toString().substring(0, 8),
                        "AUTOEVALUACION",
                        "Reclamo respondido fuera del plazo comprometido (" + limite + ").",
                        "MEDIA",
                        "ATENCION_AL_CONSUMIDOR",
                        ahora.toLocalDate(),
                        ahora.toLocalDate().plusDays(30));
            }

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "cumplimiento.reclamo_respondido",
                            "reclamo_cliente",
                            entrada.reclamoId(),
                            Map.of(
                                    "resultado", entrada.resultado(),
                                    "fueraDePlazo", Boolean.toString(fueraDePlazo),
                                    "conDevolucion", Boolean.toString(entrada.devolucionId() != null)),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaReclamo(entrada.reclamoId(), null, limite, diasHabilesDeRespuesta, "CERRADO");
        });
    }
}
