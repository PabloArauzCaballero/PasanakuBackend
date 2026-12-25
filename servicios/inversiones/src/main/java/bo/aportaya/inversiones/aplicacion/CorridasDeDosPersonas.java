package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.infraestructura.CorridaRepositorio;
import bo.aportaya.inversiones.infraestructura.CorridaRepositorio.Corrida;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.TextoSinDatosPersonales;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * R-INV-20 · devengar o reintentar instrucciones a mano: una persona lo pide y otra lo aprueba; recien ahi corre. El reloj
 * no pasa por aca. La base lo exige tambien.
 *
 * <p>Aprobar deja la corrida EN_CURSO y suelta la transaccion antes de correr, como el resto de las corridas: si el proceso
 * se cae, la misma persona u otra —nunca quien la pidio— la vuelve a aprobar cuando vence y se retoma.
 */
@Service
public class CorridasDeDosPersonas {

    private final Datos datos;
    private final Transaccionar tx;
    private final CorridaRepositorio corridas;
    private final OperacionesProgramables operaciones;
    private final Reloj reloj;
    private final Duration caducidadEnCurso;

    public CorridasDeDosPersonas(
            Datos datos,
            Transaccionar tx,
            CorridaRepositorio corridas,
            OperacionesProgramables operaciones,
            Reloj reloj,
            @Value("${aportaya.inversiones.trabajos.en-curso-caduca:PT10M}") Duration caducidadEnCurso) {
        this.datos = datos;
        this.tx = tx;
        this.corridas = corridas;
        this.operaciones = operaciones;
        this.reloj = reloj;
        this.caducidadEnCurso = caducidadEnCurso;
    }

    public VistaCorrida pedirDevengo(LocalDate fecha, String motivo, String clave, ContextoSesion ctx) {
        return dejarPedida(OperacionesProgramables.DEVENGAR, 123, fecha.toString(), motivo, clave, ctx);
    }

    /** @param limite cuantas instrucciones como mucho; cero = las de una vuelta del reloj */
    public VistaCorrida pedirReintento(int limite, String motivo, String clave, ContextoSesion ctx) {
        return dejarPedida(OperacionesProgramables.REINTENTO, 122, Integer.toString(limite), motivo, clave, ctx);
    }

    private VistaCorrida dejarPedida(
            String operacion, int caso, String parametro, String motivo, String clave, ContextoSesion ctx) {
        String hash = EjecucionDeCorridas.hash(operacion + "|" + parametro);
        return tx.en(() -> datos.conContexto(ctx, dsl -> {
            corridas.guardarPedida(
                    dsl,
                    operacion,
                    clave,
                    hash,
                    parametro,
                    TextoSinDatosPersonales.de(motivo),
                    ctx.usuarioId(),
                    ahora());
            Corrida corrida = corridas.porClave(dsl, operacion, clave).orElseThrow();
            if (!corrida.hashSolicitud().equals(hash) || !ctx.usuarioId().equals(corrida.pedidaPor())) {
                throw Errores.de(caso, 3, "Esa clave de idempotencia ya se uso con otro contenido.");
            }
            return VistaCorrida.de(corrida);
        }));
    }

    public VistaCorrida aprobar(UUID corridaId, ContextoSesion ctx) {
        Corrida tomada = tx.en(() -> datos.conContexto(ctx, dsl -> {
            Corrida corrida = corridas.bloquear(dsl, corridaId)
                    .filter(c -> c.pedidaPor() != null)
                    .orElseThrow(CorridasDeDosPersonas::noEspera);
            if (corrida.pedidaPor().equals(ctx.usuarioId())) {
                throw Errores.de(123, 5, "La tiene que aprobar otra persona que quien la pidio.");
            }
            switch (corrida.estado()) {
                case "PEDIDA" -> corridas.aprobar(dsl, corridaId, ctx.usuarioId(), ahora());
                case "FALLIDA" -> corridas.retomar(dsl, corridaId, ahora());
                case "EN_CURSO" -> {
                    if (corrida.iniciadaEn().plus(caducidadEnCurso).isAfter(ahora())) {
                        throw Errores.de(123, 4, "Esa operacion ya esta en curso: espera a que termine.");
                    }
                    corridas.retomar(dsl, corridaId, ahora());
                }
                case "RECHAZADA" -> throw noEspera();
                default -> {
                    return corrida; // Ya termino: se devuelve lo que dejo.
                }
            }
            return null;
        }));
        if (tomada != null) {
            return VistaCorrida.de(tomada);
        }
        Corrida corrida = leer(corridaId, ctx);
        operaciones.correrAprobada(corrida.operacion(), corrida.parametro(), corrida.clave(), ctx);
        return VistaCorrida.de(leer(corridaId, ctx));
    }

    /** La segunda persona dice que no: no corre nada. Repetirlo la misma persona devuelve lo mismo. */
    public VistaCorrida rechazar(UUID corridaId, String motivo, ContextoSesion ctx) {
        return tx.en(() -> datos.conContexto(ctx, dsl -> {
            Corrida corrida = corridas.bloquear(dsl, corridaId)
                    .filter(c -> c.pedidaPor() != null)
                    .orElseThrow(CorridasDeDosPersonas::noEspera);
            if (corrida.pedidaPor().equals(ctx.usuarioId())) {
                throw Errores.de(123, 5, "La tiene que decidir otra persona que quien la pidio.");
            }
            if (ctx.usuarioId().equals(corrida.rechazadaPor())) {
                return VistaCorrida.de(corrida);
            }
            if (!"PEDIDA".equals(corrida.estado())) {
                throw noEspera();
            }
            corridas.rechazar(dsl, corridaId, ctx.usuarioId(), TextoSinDatosPersonales.de(motivo), ahora());
            return VistaCorrida.de(corridas.bloquear(dsl, corridaId).orElseThrow());
        }));
    }

    /** Una que espera, con cuanto alcanzaria hoy. */
    public record Pendiente(VistaCorrida corrida, String motivo, int alcance) {}

    public List<Pendiente> pendientes(OffsetDateTime despuesDe, UUID despuesDeId, int cuantas, ContextoSesion ctx) {
        return tx.en(
                () -> datos.conContexto(ctx, dsl -> corridas.pendientes(dsl, despuesDe, despuesDeId, cuantas).stream()
                        .map(c -> new Pendiente(
                                VistaCorrida.de(c), c.motivo(), operaciones.alcance(dsl, c.operacion(), c.parametro())))
                        .toList()));
    }

    private static ErrorDeNegocio noEspera() {
        return Errores.de(123, 6, "Esa corrida no espera la decision de nadie.");
    }

    private Corrida leer(UUID corridaId, ContextoSesion ctx) {
        return tx.en(() ->
                datos.conContexto(ctx, dsl -> corridas.bloquear(dsl, corridaId).orElseThrow()));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
