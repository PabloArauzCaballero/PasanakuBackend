package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.tarifas.infraestructura.DevengoRepositorio;
import bo.aportaya.tarifas.infraestructura.DevolucionRepositorio;
import bo.aportaya.tarifas.infraestructura.RechazoDeDevolucionRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-33 · una devolucion de comision pedida que no se va a hacer (condicion 160). La rechaza otra persona del cargo sin parte en
 * ella, o la retira quien la pidio; no devuelve plata ni emite documento. Es final: se puede pedir otra.
 */
@Service
public class CU33RechazarDevolucion {

    static final int MOTIVO_MINIMO = 20;

    private final Datos datos;
    private final DevolucionRepositorio devoluciones;
    private final RechazoDeDevolucionRepositorio rechazos;
    private final ReglasDeDevolucion reglas;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU33RechazarDevolucion(
            Datos datos,
            DevengoRepositorio devengos,
            DevolucionRepositorio devoluciones,
            RechazoDeDevolucionRepositorio rechazos,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.devoluciones = devoluciones;
        this.rechazos = rechazos;
        this.reglas = new ReglasDeDevolucion(devengos, devoluciones);
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public void rechazar(UUID devolucionId, String motivo, ContextoSesion ctx) {
        String limpio = motivo == null ? "" : motivo.strip();
        if (limpio.length() < MOTIVO_MINIMO) {
            throw new ErrorDeNegocio(
                    CodigoError.de(33, 7), "El motivo del rechazo tiene que explicar que paso, no resumirlo.");
        }
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        datos.conContexto(ctx, dsl -> {
            var devolucion = devoluciones
                    .porId(dsl, devolucionId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(33, 5), "Esa devolucion no existe."));
            // En fila con quien la autoriza: el mismo candado que toma CU-33 en sus dos actos.
            devoluciones.bloquearDevengo(dsl, devolucion.devengoId());
            if (rechazos.laRechazo(dsl, devolucionId, ctx.usuarioId())) {
                return null; // el mismo pedido otra vez
            }
            if (!ctx.usuarioId().equals(devolucion.solicitadaPor())) {
                reglas.exigirAjena(dsl, devolucion.devengoId(), ctx.usuarioId());
            }
            if (!rechazos.rechazar(dsl, devolucionId, ctx.usuarioId(), limpio, ahora)) {
                throw new ErrorDeNegocio(CodigoError.de(33, 5), "Esa devolucion ya fue resuelta.");
            }
            devolucion.reclamoId().ifPresent(reclamo -> avisar(dsl, devolucion, reclamo, ahora, ctx));
            return null;
        });
    }

    /** A quien atiende el reclamo. Identificadores y motivo codificado: ni importe ni el texto del rechazo. */
    private void avisar(
            DSLContext dsl,
            DevolucionRepositorio.Devolucion devolucion,
            UUID reclamo,
            OffsetDateTime ahora,
            ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "tarifas.devolucion_rechazada",
                        "devolucion_comision",
                        devolucion.id(),
                        Map.of(
                                "devolucionId", devolucion.id().toString(),
                                "reclamoId", reclamo.toString(),
                                "motivo", devolucion.motivo(),
                                "retirada", Boolean.toString(ctx.usuarioId().equals(devolucion.solicitadaPor())),
                                "rechazadaPor", ctx.usuarioId().toString(),
                                "rechazadaEn", ahora.toString()),
                        UUID.fromString(ctx.traza().id())));
    }
}
