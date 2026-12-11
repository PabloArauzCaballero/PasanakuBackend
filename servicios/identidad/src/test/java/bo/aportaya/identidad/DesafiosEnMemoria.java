package bo.aportaya.identidad;

import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Doble DECLARADO de {@link DesafiosDeStepUpRepositorio} para las pruebas unitarias con {@code Datos} simulado (sin base):
 * guarda en un mapa lo que en produccion vive en {@code identidad.desafio_step_up}, con la misma regla de un solo uso por
 * su dueno. La prueba contra PostgreSQL real, con dos instancias, es {@code CU04DesafiosEntreReplicasTest}.
 */
public final class DesafiosEnMemoria extends DesafiosDeStepUpRepositorio {

    private final Map<UUID, Abierto> abiertos = new HashMap<>();

    @Override
    public void abrir(
            DSLContext dsl,
            UUID id,
            UUID usuarioId,
            String proposito,
            String tipoDeFactor,
            Instant ahora,
            Instant expiraEn,
            AtaduraDeEvidencia atadura,
            String huellaDeLigadura) {
        abiertos.put(id, new Abierto(id, usuarioId, proposito, tipoDeFactor, expiraEn, atadura, huellaDeLigadura));
    }

    @Override
    public Optional<Abierto> consumir(DSLContext dsl, UUID id, UUID usuarioId, Instant ahora) {
        Abierto a = abiertos.get(id);
        if (a == null || !a.usuarioId().equals(usuarioId) || !ahora.isBefore(a.expiraEn())) {
            return Optional.empty();
        }
        return Optional.ofNullable(abiertos.remove(id));
    }

    /** El {@code CU04StepUp} de las pruebas unitarias sin base: este doble, el reloj real y el correo simulado. */
    public static bo.aportaya.identidad.aplicacion.CU04StepUp stepUp(
            bo.aportaya.plataforma.datos.Datos datos,
            bo.aportaya.identidad.infraestructura.AccesoRepositorio accesos,
            bo.aportaya.identidad.dominio.puertos.DesafioDeFactor factor,
            bo.aportaya.identidad.infraestructura.EmisorDeAcceso emisor,
            java.time.Duration vigencia) {
        return new bo.aportaya.identidad.aplicacion.CU04StepUp(
                datos,
                accesos,
                factor,
                emisor,
                org.mockito.Mockito.mock(bo.aportaya.plataforma.mensajeria.Outbox.class),
                vigencia,
                "aportaya-nucleo-financiero",
                java.time.Duration.ofHours(24),
                new DesafiosEnMemoria(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema(),
                org.mockito.Mockito.mock(bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio.class));
    }
}
