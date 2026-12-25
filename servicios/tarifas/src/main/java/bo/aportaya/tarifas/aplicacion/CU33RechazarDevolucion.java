package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.infraestructura.DevengoRepositorio;
import bo.aportaya.tarifas.infraestructura.DevolucionRepositorio;
import bo.aportaya.tarifas.infraestructura.RechazoDeDevolucionRepositorio;
import java.time.ZoneOffset;
import java.util.UUID;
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
    private final Reloj reloj;

    public CU33RechazarDevolucion(
            Datos datos,
            DevengoRepositorio devengos,
            DevolucionRepositorio devoluciones,
            RechazoDeDevolucionRepositorio rechazos,
            Reloj reloj) {
        this.datos = datos;
        this.devoluciones = devoluciones;
        this.rechazos = rechazos;
        this.reglas = new ReglasDeDevolucion(devengos, devoluciones);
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
            return null;
        });
    }
}
