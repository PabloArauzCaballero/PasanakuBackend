package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.transparencia.infraestructura.LogroPendienteRepositorio;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H3.S7.M3 · el consumidor de {@code grupos.ciclo_cerrado} (pacto {@code grupos-transparencia-ciclo-cerrado}): al
 * cerrarse el ciclo de un grupo evalua «Grupo perfecto» con {@link OtorgarGrupoPerfecto#alCerrarElCiclo}.
 *
 * <p><b>Idempotente en dos capas (regla 98.3.4).</b> La marca ({@code evento_consumido}) se toma con el id del mensaje
 * ({@code event_id}) y, ademas, el logro es UNICO por (grupo, ciclo) por {@code clave_idempotencia}: un reenvio del mismo
 * mensaje no hace nada y un mensaje distinto del mismo ciclo no otorga dos veces.
 *
 * <p>La marca y el logro van en la MISMA transaccion: si los dueños de los periodos no responden ({@code AP-CU74-90}) la
 * excepcion sube, no queda marca y el evento se reintenta. Con expedientes todavia en proceso no sirve reintentar: duran
 * dias y los reintentos, un minuto. El grupo queda anotado como pendiente en esa misma transaccion y lo vuelve a evaluar
 * {@link RevisarGruposPerfectosPendientes}. Un ciclo que no corresponde (atraso firme, menos del minimo) SI se marca consumido: no hay nada que
 * reintentar.
 */
@Service
public class OtorgarGrupoPerfectoAlCerrarseElCiclo {

    static final String CONSUMIDOR = "transparencia.grupo-perfecto-al-cerrarse-el-ciclo";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000c1c1");

    private final Datos datos;
    private final OtorgarGrupoPerfecto otorgar;
    private final LogroPendienteRepositorio pendientes;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("transparencia");

    public OtorgarGrupoPerfectoAlCerrarseElCiclo(
            Datos datos, OtorgarGrupoPerfecto otorgar, LogroPendienteRepositorio pendientes, Reloj reloj) {
        this.datos = datos;
        this.otorgar = otorgar;
        this.pendientes = pendientes;
        this.reloj = reloj;
    }

    @Transactional
    public Salida procesar(CicloCerrado e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        boolean nuevo = datos.conContexto(ctx, dsl -> consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR));
        if (!nuevo) {
            return Salida.DUPLICADO;
        }
        var resultado = otorgar.alCerrarElCiclo(e.grupoId(), e.ciclo(), ctx);
        if (resultado == OtorgarGrupoPerfecto.Resultado.PENDIENTE_DE_EXPEDIENTES) {
            datos.conContexto(
                    ctx,
                    dsl -> pendientes.anotar(
                            dsl,
                            e.grupoId(),
                            e.ciclo(),
                            OtorgarGrupoPerfecto.CODIGO,
                            e.correlationId(),
                            reloj.ahora().atOffset(ZoneOffset.UTC)));
            return Salida.PENDIENTE;
        }
        return switch (resultado) {
            case OTORGADO -> Salida.OTORGADO;
            case YA_OTORGADO -> Salida.YA_OTORGADO;
            default -> Salida.NO_CORRESPONDE;
        };
    }

    /** Lo que dice el pacto {@code grupos-transparencia-ciclo-cerrado}: identificadores y numero de ciclo, sin cifras. */
    public record CicloCerrado(UUID eventoId, UUID correlationId, UUID grupoId, int ciclo) {}

    public enum Salida {
        OTORGADO,
        YA_OTORGADO,
        NO_CORRESPONDE,
        /** Un atraso con su expediente abierto: anotado, y se vuelve a evaluar solo. */
        PENDIENTE,
        DUPLICADO
    }
}
