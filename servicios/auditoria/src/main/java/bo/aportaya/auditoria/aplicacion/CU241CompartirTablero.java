package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero.Lector;
import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero.Vista;
import bo.aportaya.auditoria.dominio.AreaDeTablero;
import bo.aportaya.auditoria.dominio.IndicadorDisponible;
import bo.aportaya.auditoria.dominio.Tablero;
import bo.aportaya.auditoria.dominio.Tablero.Armado;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.TableroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-241 · Compartir un tablero propio con areas. Comparte el armado, no los datos: solo con areas que ya ven todos sus
 * indicadores, y cada lectura vuelve a mirar el permiso. Quien pierde el cargo deja de verlo en el momento.
 */
@Service
public class CU241CompartirTablero {

    static final CodigoError EL_AREA_NO_LO_VE = CodigoError.de(241, 1);

    private final Datos datos;
    private final CU240ArmarTablero armar;
    private final TableroRepositorio tableros;
    private final BitacoraRepositorio bitacora;
    private final Reloj reloj;

    public CU241CompartirTablero(
            Datos datos,
            CU240ArmarTablero armar,
            TableroRepositorio tableros,
            BitacoraRepositorio bitacora,
            Reloj reloj) {
        this.datos = datos;
        this.armar = armar;
        this.tableros = tableros;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    /** @param areas la lista completa; vacia, deja de compartirlo */
    @Transactional
    public Vista compartir(UUID id, int version, Set<AreaDeTablero> areas, Lector lector) {
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        return datos.conContexto(lector.ctx(), dsl -> {
            Tablero actual = armar.propio(dsl, id, lector);
            exigirQueLoVean(areas, actual.armado(), tableros.catalogo(dsl, ahora));
            if (!tableros.compartir(dsl, id, actual.duenoId(), version, areas, ahora)) {
                throw CU240ArmarTablero.cambio();
            }
            rastro(dsl, id, lector, json(actual.areas()), json(areas), ahora);
            return armar.vista(dsl, id, lector);
        });
    }

    /**
     * La jefatura del area se hace cargo de un tablero compartido con ella. No mira si la duena se fue: {@code auditoria} no lo sabe, y
     * por eso el cambio queda en la bitacora con las dos personas.
     */
    @Transactional
    public Vista tomar(UUID id, int version, Lector lector) {
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
        return datos.conContexto(lector.ctx(), dsl -> {
            tableros.deAUno(dsl, lector.ctx().usuarioId());
            Vista actual = armar.vista(dsl, id, lector);
            if (actual.propio()) {
                return actual;
            }
            armar.exigirLugar(dsl, lector);
            if (!tableros.pasarA(dsl, id, version, lector.ctx().usuarioId(), ahora)) {
                throw CU240ArmarTablero.cambio();
            }
            rastro(
                    dsl,
                    id,
                    lector,
                    duena(actual.tablero().duenoId()),
                    duena(lector.ctx().usuarioId()),
                    ahora);
            return armar.vista(dsl, id, lector);
        });
    }

    private void rastro(DSLContext dsl, UUID id, Lector lector, String antes, String despues, OffsetDateTime ahora) {
        bitacora.registrarCambioDeConfiguracion(
                dsl,
                "tablero",
                id,
                lector.ctx().usuarioId(),
                lector.ctx().rol(),
                UUID.fromString(lector.ctx().traza().id()),
                antes,
                despues,
                ahora);
    }

    private static String duena(UUID persona) {
        return "{\"duenoId\":\"" + persona + "\"}";
    }

    static void exigirQueLoVean(Set<AreaDeTablero> areas, Armado armado, List<IndicadorDisponible> catalogo) {
        Map<String, String> familia =
                catalogo.stream().collect(Collectors.toMap(IndicadorDisponible::codigo, IndicadorDisponible::familia));
        for (AreaDeTablero area : areas) {
            List<String> no = armado.tarjetas().stream()
                    .map(Tablero.Tarjeta::codigo)
                    .filter(c -> !area.familias().contains(familia.getOrDefault(c, "")))
                    .toList();
            if (!no.isEmpty()) {
                throw new ErrorDeNegocio(
                        EL_AREA_NO_LO_VE,
                        "Esa area no puede ver todos los indicadores del tablero.",
                        Map.of("area", area.name(), "codigos", no));
            }
        }
    }

    /** Son nombres de un enum: no hay nada que escapar. */
    private static String json(Collection<AreaDeTablero> areas) {
        return areas.stream()
                .sorted()
                .map(a -> "\"" + a.name() + "\"")
                .collect(Collectors.joining(",", "{\"areas\":[", "]}"));
    }
}
