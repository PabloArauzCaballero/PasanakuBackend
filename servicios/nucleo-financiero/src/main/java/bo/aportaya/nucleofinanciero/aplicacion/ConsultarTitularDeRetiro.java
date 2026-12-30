package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.LecturaDeRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-149 · sobre que negocio se declara al firmar una liberacion. En un negocio unipersonal el titular puede ser el nombre
 * de una persona: por eso no va en la lista, se pide de a uno, lo exige TESORERIA_OPERAR y queda rastro (regla 90.2.7) en la
 * misma transaccion: si no se puede escribir, no se muestra.
 */
@Service
public class ConsultarTitularDeRetiro {

    private final Datos datos;
    private final RetirosPendientesRepositorio pendientes;
    private final LecturaDeRetiroRepositorio lecturas;
    private final Reloj reloj;

    public ConsultarTitularDeRetiro(
            Datos datos, RetirosPendientesRepositorio pendientes, LecturaDeRetiroRepositorio lecturas, Reloj reloj) {
        this.datos = datos;
        this.pendientes = pendientes;
        this.lecturas = lecturas;
        this.reloj = reloj;
    }

    /** {@code negocio}: para declarar que no se tiene relacion con el. */
    public record Sobre(String nombre, UUID negocio) {}

    @Transactional
    public Sobre ver(UUID ordenId, String ip, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    var titular = pendientes
                            .titularPorFirmar(dsl, ordenId)
                            .orElseThrow(() -> new ConsultarRetiro.RetiroNoEncontrado(ordenId));
                    lecturas.registrarLectura(
                            dsl,
                            ctx.usuarioId(),
                            new LecturaDeRetiroRepositorio.Afectado(null, titular.negocio()),
                            "Liberacion del retiro " + ordenId + " (CU-149)",
                            ip,
                            reloj.ahora().atOffset(ZoneOffset.UTC));
                    return new Sobre(titular.nombre(), titular.negocio());
                }));
    }
}
