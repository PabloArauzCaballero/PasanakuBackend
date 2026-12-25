package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.NombreDePersona;
import bo.aportaya.publicidad.socios.infraestructura.PartesDelNegocioRepositorio;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * R-PUB-35 (E7, CU-143) · si quien va a decidir es dueno, representante o administra el negocio. A un dueno se lo declara con
 * nombre y documento, no con su usuario, y del personal no hay documento: se compara el nombre. Lo que se descubre queda
 * escrito, y desde ahi la base lo impide sola. Sin respuesta de identidad no se decide (falla cerrado).
 */
@Service
public class PartesDelNegocio {

    private final TransaccionDeSocios tx;
    private final PartesDelNegocioRepositorio partes;
    private final AccesosDeIdentidad identidad;

    public PartesDelNegocio(TransaccionDeSocios tx, PartesDelNegocioRepositorio partes, AccesosDeIdentidad identidad) {
        this.tx = tx;
        this.partes = partes;
        this.identidad = identidad;
    }

    private record Sabido(boolean esParte, List<PartesDelNegocioRepositorio.DuenoSinIdentificar> duenos) {}

    public boolean es(UUID socioId, UUID usuarioId, ContextoSesion ctx) {
        Sabido s = tx.comoSistema(
                ctx,
                dsl -> new Sabido(partes.esParte(dsl, socioId, usuarioId), partes.duenosSinIdentificar(dsl, socioId)));
        if (s.esParte() || s.duenos().isEmpty()) {
            return s.esParte();
        }
        var persona =
                identidad.consultar(List.of(usuarioId)).orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida).stream()
                        .filter(p -> p.usuarioId().equals(usuarioId))
                        .findFirst();
        var suyos = s.duenos().stream()
                .filter(d -> persona.filter(p -> NombreDePersona.puedeSerLaMisma(p.nombreCompleto(), d.nombre()))
                        .isPresent())
                .toList();
        if (suyos.isEmpty()) {
            return false;
        }
        return tx.comoSistema(ctx, dsl -> {
            suyos.forEach(d -> partes.identificar(dsl, d.id(), usuarioId));
            return true;
        });
    }
}
