package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import bo.aportaya.publicidad.dominio.SubastaDelEspacio;
import bo.aportaya.publicidad.dominio.anuncios.Anuncio;
import bo.aportaya.publicidad.dominio.anuncios.LugarConCupo;
import bo.aportaya.publicidad.dominio.anuncios.PublicoElegible;
import bo.aportaya.publicidad.infraestructura.AnunciosRepositorio;
import bo.aportaya.publicidad.infraestructura.CampanaRepositorio;
import bo.aportaya.publicidad.infraestructura.FichaDeAnuncianteRepositorio;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-183 · Armar un anuncio sin saber de sistemas: se eligen lugar y publico por su nombre, y campana, conjunto y anuncio
 * nacen juntos o no nace ninguno. Lo aprueba otra persona en CU-111; lo muestra CU-113.
 */
@Service
public class CU183GestionarAnuncio {

    /** El proceso con que se leen las vistas y los toques: su politica de fila solo deja ver los propios. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a19");

    private final Datos datos;
    private final AnunciosRepositorio anuncios;
    private final CampanaRepositorio campanas;
    private final FichaDeAnuncianteRepositorio fichas;
    private final CU111CrearCampana altaDeCampana;
    private final CU113EntregarAnuncio entrega;
    private final Outbox outbox;
    private final Reloj reloj;
    private final boolean publicosPorCompras;
    private final int personasMinimas;
    private final int diasDelTamano;

    public CU183GestionarAnuncio(
            Datos datos,
            AnunciosRepositorio anuncios,
            CampanaRepositorio campanas,
            FichaDeAnuncianteRepositorio fichas,
            CU111CrearCampana altaDeCampana,
            CU113EntregarAnuncio entrega,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.publicidad.publicos-por-compras:false}") boolean publicosPorCompras,
            @Value("${aportaya.publicidad.tamano-de-publico.personas-minimas}") int personasMinimas,
            @Value("${aportaya.publicidad.tamano-de-publico.dias}") int diasDelTamano) {
        this.datos = datos;
        this.anuncios = anuncios;
        this.campanas = campanas;
        this.fichas = fichas;
        this.altaDeCampana = altaDeCampana;
        this.entrega = entrega;
        this.outbox = outbox;
        this.reloj = reloj;
        this.publicosPorCompras = publicosPorCompras;
        this.personasMinimas = personasMinimas;
        this.diasDelTamano = diasDelTamano;
    }

    @Transactional(readOnly = true)
    public List<LugarConCupo> lugares(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> Arrays.stream(LugarDeAnuncio.values())
                .flatMap(l -> anuncios.lugar(dsl, l, ahora()).stream())
                .toList());
    }

    /** Los publicos con su tamano, para quien los elige. Los que no se miden (por telefono) van sin el. */
    @Transactional(readOnly = true)
    public List<PublicoElegible> publicosConTamano(ContextoSesion ctx) {
        // Como proceso del sistema: la politica de fila deja ver cada vista solo a su espectador. Sale una suma.
        var tamanos = datos.conContexto(
                ContextoSesion.deSistema(PROCESO, ctx.traza()),
                dsl -> anuncios.personasPorPublico(dsl, ahora().minusDays(diasDelTamano)));
        return publicos(ctx).stream()
                .map(p -> p.con(tamanos.getOrDefault(p.publico(), 0), personasMinimas))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PublicoElegible> publicos(ContextoSesion ctx) {
        return datos.conContexto(ctx, anuncios::publicos).stream()
                .filter(p -> publicosPorCompras || !p.publico().usaElHistorialDeCompras())
                .toList();
    }

    @Transactional
    public Anuncio crear(Nuevo n, UUID clave, ContextoSesion ctx) {
        UUID campanaId = ImagenesDeAnuncio.identificador("anuncio", clave, ctx);
        datos.conContexto(ctx, dsl -> {
            // Dos pedidos con la misma clave a la vez: el segundo espera y encuentra lo que creo el primero.
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "anuncio|" + campanaId);
            return null;
        });
        var previo = buscar(campanaId, ctx);
        if (previo.isPresent()) {
            if (!n.esElMismoQue(previo.get())) {
                throw new ConflictoDeEstado(CodigoError.de(183, 6), "Esa clave ya se uso para otro anuncio.");
            }
            return previo.get();
        }
        exigirDatos(n);
        exigirImagenYCuenta(n, ctx);
        UUID espacioId = datos.conContexto(ctx, dsl -> anuncios.lugar(dsl, n.lugar(), ahora()))
                .orElseThrow(() -> invalido("Ese lugar no esta disponible por ahora."))
                .espacioId();
        UUID segmentoId = publicos(ctx).stream()
                .filter(p -> p.publico() == n.publico())
                .findFirst()
                .orElseThrow(() -> invalido("Ese publico no esta disponible por ahora."))
                .segmentoId();

        altaDeCampana.crear(
                campanaId,
                new CU111CrearCampana.Entrada(
                        n.cuentaPublicitariaId(),
                        n.nombre(),
                        "VISIBILIDAD_MARCA",
                        n.presupuestoTotal(),
                        n.moneda(),
                        n.fechaInicio(),
                        n.fechaFin(),
                        List.of(new CU111CrearCampana.Conjunto(
                                segmentoId,
                                espacioId,
                                n.nombre(),
                                n.presupuestoDiario(),
                                n.precio(),
                                n.modeloPuja(),
                                n.topePorPersonaDia()))),
                ctx);
        UUID conjuntoId = datos.conContexto(ctx, dsl -> campanas.conjuntosDe(dsl, campanaId))
                .get(0);
        entrega.programar(conjuntoId, n.piezaCreativaId(), ctx);
        return ver(campanaId, ctx);
    }

    @Transactional(readOnly = true)
    public Anuncio ver(UUID campanaId, ContextoSesion ctx) {
        return buscar(campanaId, ctx).orElseThrow(() -> new AnuncioNoEncontrado("Ese anuncio no existe."));
    }

    @Transactional(readOnly = true)
    public List<Anuncio> listar(OffsetDateTime antesDe, UUID antesDeId, int limite, ContextoSesion ctx) {
        if ((antesDe == null) != (antesDeId == null)) {
            throw invalido("Falta la mitad del cursor.");
        }
        return datos.conContexto(comoProceso(ctx), dsl -> anuncios.pagina(dsl, antesDe, antesDeId, limite, ahora()));
    }

    /** @param laPlataforma si quien pide opera la publicidad de cualquiera, y no solo la suya */
    @Transactional
    public Anuncio pausar(UUID campanaId, boolean laPlataforma, ContextoSesion ctx) {
        var actual = ver(campanaId, ctx);
        // Repetir el boton no es un error. Pero si la pauso quien anuncia y ahora la pausa la plataforma, cambia de
        // duenio.
        if ("PAUSADA".equals(actual.estado()) && (!laPlataforma || actual.pausadoPorLaPlataforma())) {
            return actual;
        }
        return cambiar(
                campanaId,
                "publicidad.campana_pausada",
                dsl -> campanas.pausar(dsl, campanaId, ctx.usuarioId(), laPlataforma),
                ctx);
    }

    @Transactional
    public Anuncio reanudar(UUID campanaId, boolean laPlataforma, ContextoSesion ctx) {
        var actual = ver(campanaId, ctx);
        if ("ACTIVA".equals(actual.estado())) {
            return actual;
        }
        if (!laPlataforma && actual.pausadoPorLaPlataforma()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(183, 8), "Lo puso en pausa la plataforma: solo la plataforma lo vuelve a mostrar.");
        }
        return cambiar(
                campanaId,
                "publicidad.campana_reanudada",
                dsl -> {
                    campanas.bloqueada(dsl, campanaId).ifPresent(CU111CrearCampana::exigirAutor);
                    return campanas.reanudar(dsl, campanaId, ctx.usuarioId(), laPlataforma);
                },
                ctx);
    }

    private Anuncio cambiar(UUID campanaId, String evento, Predicate<DSLContext> cambio, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            if (!cambio.test(dsl)) {
                throw new ConflictoDeEstado(
                        CodigoError.de(183, 5),
                        "El anuncio cambio de estado: actualiza la pantalla y mira como quedo.");
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            evento,
                            "campana_publicitaria",
                            campanaId,
                            Map.of("por", ctx.usuarioId().toString()),
                            UUID.fromString(ctx.traza().id())));
            return null;
        });
        return ver(campanaId, ctx);
    }

    private void exigirDatos(Nuevo n) {
        if (!n.fechaFin().isAfter(n.fechaInicio()) || !n.fechaFin().isAfter(ahora())) {
            throw invalido("La fecha de fin tiene que ser posterior al inicio y no puede haber pasado.");
        }
        if (n.presupuestoTotal().signum() <= 0 || n.presupuestoDiario().signum() <= 0) {
            throw invalido("Los presupuestos tienen que ser mayores a cero.");
        }
        if (n.presupuestoDiario().compareTo(n.presupuestoTotal()) > 0) {
            throw invalido("Lo que se gasta por dia no puede ser mas que el total.");
        }
        if (n.precio().signum() <= 0 || (!n.porToque() && !SubastaDelEspacio.cabeExactoPorVista(n.precio()))) {
            throw invalido("El precio por mil vistas va de a 10 centavos y es mayor a cero.");
        }
        if (n.porToque() && n.precio().compareTo(n.presupuestoDiario()) > 0) {
            throw invalido("Un toque cuesta mas que lo que se gasta por dia: el anuncio no saldria nunca.");
        }
    }

    private void exigirImagenYCuenta(Nuevo n, ContextoSesion ctx) {
        var ficha = datos.conContexto(ctx, dsl -> fichas.de(dsl, n.cuentaPublicitariaId(), n.piezaCreativaId()))
                .orElseThrow(() -> invalido("Esa cuenta no existe."));
        // AP-CU175-06 · la base tambien lo rechaza, pero sin decirle a nadie que hacer.
        if (ficha.paqueteSinPublicidad()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(175, 6), "El paquete de ese negocio no incluye publicidad (R-PUB-32).");
        }
        if (!ficha.moneda().equals(n.moneda())) {
            throw invalido("La cuenta de ese anunciante es en " + ficha.moneda() + ".");
        }
        if (!ficha.imagenAprobada()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(183, 2), "Elegi una imagen de ese anunciante que ya este aprobada.");
        }
        if (n.porToque() && !ficha.tienePaginaEnLaTienda()) {
            throw invalido("Ese anunciante no tiene pagina en la tienda, asi que el anuncio no se puede tocar: elegi"
                    + " cobrar por vistas.");
        }
    }

    private java.util.Optional<Anuncio> buscar(UUID campanaId, ContextoSesion ctx) {
        return datos.conContexto(comoProceso(ctx), dsl -> anuncios.uno(dsl, campanaId, ahora()));
    }

    private static ContextoSesion comoProceso(ContextoSesion ctx) {
        return ContextoSesion.deSistema(PROCESO, ctx.traza());
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private static ErrorDeNegocio invalido(String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(183, 3), mensaje);
    }

    public record Nuevo(
            UUID cuentaPublicitariaId,
            UUID piezaCreativaId,
            String nombre,
            LugarDeAnuncio lugar,
            PublicoDeAnuncio publico,
            OffsetDateTime fechaInicio,
            OffsetDateTime fechaFin,
            String moneda,
            BigDecimal presupuestoTotal,
            BigDecimal presupuestoDiario,
            boolean porToque,
            BigDecimal precio,
            int topePorPersonaDia) {

        String modeloPuja() {
            return porToque ? SubastaDelEspacio.CPC : SubastaDelEspacio.CPM;
        }

        /** Todo lo que se pidio: con la misma clave y algo distinto, no es un reintento. */
        boolean esElMismoQue(Anuncio a) {
            return cuentaPublicitariaId.equals(a.cuentaPublicitariaId())
                    && nombre.equals(a.nombre())
                    && piezaCreativaId.equals(a.piezaId())
                    && lugar == a.lugar()
                    && a.codigoDePublico().filter(publico::equals).isPresent()
                    && mismoInstante(fechaInicio, a.fechaInicio())
                    && a.fechaFin().filter(f -> mismoInstante(fechaFin, f)).isPresent()
                    && moneda.equals(a.moneda())
                    && presupuestoTotal.compareTo(a.presupuestoTotal()) == 0
                    && presupuestoDiario.compareTo(a.presupuestoDiario()) == 0
                    && modeloPuja().equals(a.modeloPuja())
                    && precio.compareTo(a.precio()) == 0
                    && a.topePorPersonaDia().filter(t -> t == topePorPersonaDia).isPresent();
        }

        /** La base guarda microsegundos y redondea: lo que se pidio con mas detalle sigue siendo lo mismo. */
        private static boolean mismoInstante(OffsetDateTime pedido, OffsetDateTime guardado) {
            return Duration.between(pedido, guardado).abs().compareTo(Duration.ofNanos(1_000)) <= 0;
        }
    }
}
