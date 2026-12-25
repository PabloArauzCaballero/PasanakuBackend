package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.NombreDePersona;
import bo.aportaya.publicidad.socios.dominio.NombreDePersona.Parecido;
import bo.aportaya.publicidad.socios.infraestructura.PartesDelNegocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.PartesDelNegocioRepositorio.DuenoSinComparar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * R-PUB-35 (E7, CU-143) · si quien va a decidir es dueno, representante o administra el negocio. A un dueno se lo declara con
 * nombre y documento, no con su usuario, y del personal no hay documento: se compara el nombre y, si se parece, se abre un
 * caso que resuelve otra persona. Cada persona se compara contra todos los duenos, haya o no casos de otras: un homonimo que
 * consulta primero no ocupa el lugar de la duena. Sin respuesta de identidad no se decide (falla cerrado).
 */
@Service
public class PartesDelNegocio {

    private final TransaccionDeSocios tx;
    private final PartesDelNegocioRepositorio partes;
    private final AccesosDeIdentidad identidad;
    private final Reloj reloj;

    public PartesDelNegocio(
            TransaccionDeSocios tx, PartesDelNegocioRepositorio partes, AccesosDeIdentidad identidad, Reloj reloj) {
        this.tx = tx;
        this.partes = partes;
        this.identidad = identidad;
        this.reloj = reloj;
    }

    private record Sabido(boolean esParte, List<DuenoSinComparar> duenos) {}

    private record Caso(UUID beneficiarioId, Parecido parecido) {}

    public boolean es(UUID socioId, UUID usuarioId, ContextoSesion ctx) {
        Sabido s = tx.comoSistema(
                ctx,
                dsl -> new Sabido(
                        partes.esParte(dsl, socioId, usuarioId), partes.duenosSinComparar(dsl, socioId, usuarioId)));
        if (s.duenos().isEmpty()) {
            return s.esParte();
        }
        Map<String, Caso> casos =
                new HashMap<>(); // uno por documento: declarar dos veces al mismo dueno no son dos casos
        identidad.consultar(List.of(usuarioId)).orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida).stream()
                .filter(p -> p.usuarioId().equals(usuarioId))
                .forEach(p -> s.duenos().forEach(d -> NombreDePersona.comparar(p.nombres(), p.apellidos(), d.nombre())
                        .ifPresent(parecido -> casos.merge(
                                d.documento(),
                                new Caso(d.id(), parecido),
                                (a, b) -> a.parecido() == Parecido.IGUAL ? a : b))));
        if (casos.isEmpty()) {
            return s.esParte();
        }
        var ahora = reloj.ahora().atZone(Reloj.ZONA).toOffsetDateTime();
        return tx.comoSistema(ctx, dsl -> {
            casos.values()
                    .forEach(c -> partes.abrirCaso(
                            dsl,
                            socioId,
                            c.beneficiarioId(),
                            usuarioId,
                            c.parecido().name(),
                            ahora));
            return partes.esParte(dsl, socioId, usuarioId);
        });
    }
}
