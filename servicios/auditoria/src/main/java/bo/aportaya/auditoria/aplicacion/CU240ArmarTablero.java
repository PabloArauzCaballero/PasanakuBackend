package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.AreaDeTablero;
import bo.aportaya.auditoria.dominio.IndicadorDisponible;
import bo.aportaya.auditoria.dominio.Tablero;
import bo.aportaya.auditoria.dominio.Tablero.Armado;
import bo.aportaya.auditoria.dominio.Tablero.Tarjeta;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.TableroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-240 · Armar un tablero propio. Guarda que indicadores, en que orden y con que grafico: los valores no pasan por aca. Salen de
 * CU-98, que decide en cada lectura que ve quien pregunta, asi que un tablero nunca muestra algo que su lector no podia ver.
 */
@Service
public class CU240ArmarTablero {

    static final CodigoError INEXISTENTE = CodigoError.de(240, 1);
    static final CodigoError NO_DISPONIBLE = CodigoError.de(240, 2);
    static final CodigoError VERSION_VIEJA = CodigoError.de(240, 3);
    static final CodigoError DEMASIADOS = CodigoError.de(240, 4);
    static final CodigoError AJENO = CodigoError.de(240, 5);

    private final Datos datos;
    private final TableroRepositorio tableros;
    private final BitacoraRepositorio bitacora;
    private final Reloj reloj;
    /** Cuantos puede guardar una persona. */
    private final int maximoPorPersona;

    public CU240ArmarTablero(
            Datos datos,
            TableroRepositorio tableros,
            BitacoraRepositorio bitacora,
            Reloj reloj,
            @Value("${aportaya.indicadores.tableros-por-persona}") int maximoPorPersona) {
        this.datos = datos;
        this.tableros = tableros;
        this.bitacora = bitacora;
        this.reloj = reloj;
        this.maximoPorPersona = maximoPorPersona;
    }

    /** Quien pregunta y que puede ver, resuelto en el servidor con su sesion. */
    public record Lector(ContextoSesion ctx, Set<String> familias, Set<AreaDeTablero> areas) {}

    /** Un tablero visto por alguien: si es suyo, y los indicadores que no puede ver. */
    public record Vista(Tablero tablero, boolean propio, Set<String> sinPermiso) {}

    public record Pagina(List<Vista> tableros, int total) {}

    @Transactional(readOnly = true)
    public List<IndicadorDisponible> disponibles(Lector lector) {
        return datos.conContexto(lector.ctx(), dsl -> tableros.catalogo(dsl, ahora()).stream()
                .filter(d -> lector.familias().contains(d.familia()))
                .toList());
    }

    @Transactional(readOnly = true)
    public Pagina listar(Lector lector, int pagina, int limite) {
        return datos.conContexto(lector.ctx(), dsl -> {
            var hallados = tableros.visibles(dsl, yo(lector), lector.areas(), pagina, limite);
            Set<String> puedeVer = puedeVer(dsl, lector.familias());
            return new Pagina(
                    hallados.tableros().stream()
                            .map(t -> vista(t, lector, puedeVer))
                            .toList(),
                    hallados.total());
        });
    }

    @Transactional(readOnly = true)
    public Vista ver(UUID id, Lector lector) {
        return datos.conContexto(lector.ctx(), dsl -> vista(dsl, id, lector));
    }

    @Transactional
    public Vista crear(UUID clave, Armado armado, Lector lector) {
        return datos.conContexto(lector.ctx(), dsl -> guardarNuevo(dsl, clave, () -> armado, lector));
    }

    /** De uno propio o compartido. Es de quien la pide, sin compartir, y sin lo que no puede ver. */
    @Transactional
    public Vista copiar(UUID id, UUID clave, Lector lector) {
        return datos.conContexto(
                lector.ctx(),
                dsl -> guardarNuevo(
                        dsl,
                        clave,
                        () -> vista(dsl, id, lector).tablero().armado().copia(puedeVer(dsl, lector.familias())),
                        lector));
    }

    @Transactional
    public Vista cambiar(UUID id, int version, Armado armado, Lector lector) {
        return datos.conContexto(lector.ctx(), dsl -> {
            Tablero actual = propio(dsl, id, lector);
            exigirDisponibles(dsl, armado, lector);
            CU241CompartirTablero.exigirQueLoVean(actual.areas(), armado, tableros.catalogo(dsl, ahora()));
            if (!tableros.cambiar(dsl, id, yo(lector), version, armado, ahora())) {
                throw cambio();
            }
            return vista(dsl, id, lector);
        });
    }

    /** Si estaba compartido, un area deja de verlo: queda quien lo borro y con que areas estaba. */
    @Transactional
    public void borrar(UUID id, int version, Lector lector) {
        datos.conContexto(lector.ctx(), dsl -> {
            Tablero actual = propio(dsl, id, lector);
            if (!tableros.borrar(dsl, id, yo(lector), version)) {
                throw cambio();
            }
            if (!actual.areas().isEmpty()) {
                rastro(dsl, id, lector, CU241CompartirTablero.json(actual.areas()), "{\"borrado\":true}", ahora());
            }
            return null;
        });
    }

    private Vista guardarNuevo(DSLContext dsl, UUID clave, Supplier<Armado> armado, Lector lector) {
        tableros.deAUno(dsl, yo(lector));
        var previo = tableros.porClave(dsl, yo(lector), clave);
        if (previo.isPresent()) {
            return vista(dsl, previo.get().id(), lector);
        }
        exigirLugar(dsl, lector);
        Armado nuevo = armado.get();
        exigirDisponibles(dsl, nuevo, lector);
        return vista(dsl, tableros.crear(dsl, yo(lector), clave, nuevo, ahora()), lector);
    }

    void rastro(DSLContext dsl, UUID id, Lector lector, String antes, String despues, OffsetDateTime ahora) {
        bitacora.registrarCambioDeConfiguracion(
                dsl,
                "tablero",
                id,
                yo(lector),
                lector.ctx().rol(),
                UUID.fromString(lector.ctx().traza().id()),
                antes,
                despues,
                ahora);
    }

    void exigirLugar(DSLContext dsl, Lector lector) {
        if (tableros.cuantosTiene(dsl, yo(lector)) >= maximoPorPersona) {
            throw new ErrorDeNegocio(
                    DEMASIADOS,
                    "Ya tenes " + maximoPorPersona + " tableros: borra alguno para guardar otro.",
                    Map.of("maximo", maximoPorPersona));
        }
    }

    /** El mismo mensaje para el que no existe y el de otra area: no se le confirma a nadie que hay. */
    private void exigirDisponibles(DSLContext dsl, Armado armado, Lector lector) {
        Set<String> puedeVer = puedeVer(dsl, lector.familias());
        List<String> codigos = armado.tarjetas().stream().map(Tarjeta::codigo).toList();
        List<String> no = codigos.stream().filter(c -> !puedeVer.contains(c)).toList();
        if (codigos.isEmpty() || !no.isEmpty()) {
            throw new ErrorDeNegocio(
                    NO_DISPONIBLE, "Hay indicadores que no existen o que no podes ver.", Map.of("codigos", no));
        }
        if (Set.copyOf(codigos).size() != codigos.size()) {
            throw new ErrorDeNegocio(NO_DISPONIBLE, "Un indicador va una sola vez en cada tablero.");
        }
    }

    Tablero propio(DSLContext dsl, UUID id, Lector lector) {
        Vista v = vista(dsl, id, lector);
        if (!v.propio()) {
            throw new ConEstado(403, AJENO, "Solo quien armo el tablero puede cambiarlo. Podes copiarlo.");
        }
        return v.tablero();
    }

    Vista vista(DSLContext dsl, UUID id, Lector lector) {
        Tablero tablero = tableros.visible(dsl, id, yo(lector), lector.areas())
                .orElseThrow(() -> new ConEstado(404, INEXISTENTE, "No existe ese tablero."));
        return vista(tablero, lector, puedeVer(dsl, lector.familias()));
    }

    private static Vista vista(Tablero t, Lector lector, Set<String> puedeVer) {
        return new Vista(
                t,
                t.duenoId().equals(yo(lector)),
                t.armado().tarjetas().stream()
                        .map(Tarjeta::codigo)
                        .filter(c -> !puedeVer.contains(c))
                        .collect(Collectors.toSet()));
    }

    private Set<String> puedeVer(DSLContext dsl, Set<String> familias) {
        return tableros.catalogo(dsl, ahora()).stream()
                .filter(d -> familias.contains(d.familia()))
                .map(IndicadorDisponible::codigo)
                .collect(Collectors.toSet());
    }

    static ConflictoDeEstado cambio() {
        return new ConflictoDeEstado(VERSION_VIEJA, "El tablero cambio despues de que lo abriste. Volve a abrirlo.");
    }

    private static UUID yo(Lector lector) {
        return lector.ctx().usuarioId();
    }

    private OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }

    private static final class ConEstado extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;
        private final int estado;

        ConEstado(int estado, CodigoError codigo, String mensaje) {
            super(codigo, mensaje);
            this.estado = estado;
        }

        @Override
        public int estadoHttp() {
            return estado;
        }
    }
}
