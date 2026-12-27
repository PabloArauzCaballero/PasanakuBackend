package bo.aportaya.publicidad;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante.EntradaAnunciante;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU183GestionarAnuncio;
import bo.aportaya.publicidad.aplicacion.ImagenesDeAnuncio;
import bo.aportaya.publicidad.aplicacion.MostrarAnuncioEnLaApp;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import bo.aportaya.publicidad.dominio.VersionDePieza;
import bo.aportaya.publicidad.infraestructura.AnunciosRepositorio;
import bo.aportaya.publicidad.infraestructura.CampanaRepositorio;
import bo.aportaya.publicidad.infraestructura.FichaDeAnuncianteRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** Un socio que anuncia, con el rol real {@code svc_publicidad} y el almacen de archivos como doble declarado. */
abstract class EscenarioDeAnuncios extends BaseDePublicidad {

    protected final AlmacenDeEnsayo almacen = new AlmacenDeEnsayo();
    protected CU183GestionarAnuncio gestion;
    protected ImagenesDeAnuncio imagenes;
    protected MostrarAnuncioEnLaApp app;
    protected ContextoSesion operadora;
    protected ContextoSesion revisora;
    protected UUID socioId;
    protected UUID anuncianteId;
    protected UUID cuentaId;
    protected ContextoSesion duena;
    private List<UUID> apagados;

    @BeforeEach
    void escenarioDeAnuncios() {
        gestion = gestion(false);
        operadora = contextoDe(fixtura.usuario());
        revisora = contextoDe(fixtura.usuario());
        cambiarDeSocio();
        // El lugar toma el primer espacio activo de su tipo: se deja uno solo, el de esta prueba.
        apagados = dslFixtura
                .fetch(
                        "UPDATE publicidad.espacio_publicitario SET activo = false WHERE tipo = 'BANNER_INICIO' AND activo RETURNING id")
                .map(f -> f.get("id", UUID.class));
        fixtura.espacio("INI-" + SufijoUnico.nuevo(), "BANNER_INICIO", 2, true);
        String[][] publicos = {{"TODAS", "Todas las personas"}, {"ANDROID", "Android"}, {"SIN_COMPRAS", "Sin compras"}};
        for (String[] p : publicos) {
            dslFixtura.execute(
                    """
                    INSERT INTO publicidad.segmento_audiencia (nombre, criterios, reutilizable)
                    SELECT ?, jsonb_build_object('publico', ?::text), true
                     WHERE NOT EXISTS (SELECT 1 FROM publicidad.segmento_audiencia
                                        WHERE reutilizable AND criterios->>'publico' = ?)
                    """,
                    p[1],
                    p[0],
                    p[0]);
        }
    }

    /** De aca en mas, los pedidos son de un socio nuevo, con su propia cuenta. */
    protected void cambiarDeSocio() {
        socioId = fixtura.socio("ACTIVO");
        duena = contextoDe(fixtura.usuario());
        var alta = transaccion.execute(t -> anuncianteCU.darDeAlta(
                new EntradaAnunciante(
                        "SOCIO_COMERCIAL",
                        null,
                        socioId,
                        duena.usuarioId(),
                        "Socio que anuncia SRL",
                        new BigDecimal("9000.00"),
                        "BOB"),
                operadora));
        anuncianteId = alta.anuncianteId();
        cuentaId = alta.cuentaPublicitariaId();
    }

    @AfterEach
    void devolverLosEspacios() {
        dslFixtura.execute("UPDATE publicidad.espacio_publicitario SET activo = false WHERE codigo LIKE 'INI-%'");
        apagados.forEach(
                id -> dslFixtura.execute("UPDATE publicidad.espacio_publicitario SET activo = true WHERE id = ?", id));
    }

    protected CU183GestionarAnuncio gestion(boolean publicosPorCompras) {
        return gestion(publicosPorCompras, Reloj.delSistema());
    }

    protected CU183GestionarAnuncio gestion(boolean publicosPorCompras, Reloj reloj) {
        var datos = new Datos(dsl);
        var anuncios = new AnunciosRepositorio();
        var enTransaccion = new TransaccionDeSocios(datos, transaccion.getTransactionManager());
        imagenes = new ImagenesDeAnuncio(enTransaccion, anuncios, moderacionCU, almacen);
        app = new MostrarAnuncioEnLaApp(datos, enTransaccion, anuncios, entregaCU, imagenes, Reloj.delSistema());
        return new CU183GestionarAnuncio(
                datos,
                anuncios,
                new CampanaRepositorio(),
                new FichaDeAnuncianteRepositorio(),
                campanaCU,
                entregaCU,
                new Outbox("publicidad"),
                reloj,
                publicosPorCompras,
                20,
                30);
    }

    protected <T> T comoServicio(Supplier<T> accion) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_publicidad");
            return accion.get();
        });
    }

    protected UUID imagenSubida() {
        return comoServicio(() -> imagenes.subir(
                        new ImagenesDeAnuncio.Subida(
                                anuncianteId, "Llevate dos", "Solo esta semana", ArchivoPorLeer.de(png(1200, 600))),
                        UUID.randomUUID(),
                        operadora))
                .id();
    }

    protected UUID imagenAprobada() {
        UUID id = imagenSubida();
        var leida = dslFixtura.fetchOne(
                "SELECT titulo, texto, url_recurso, tipo_recurso FROM publicidad.pieza_creativa WHERE id = ?", id);
        String version = VersionDePieza.de(
                leida.get(0, String.class),
                leida.get(1, String.class),
                leida.get(2, String.class),
                leida.get(3, String.class));
        comoServicio(() ->
                moderacionCU.moderar(new CU112ModerarPieza.EntradaRevision(id, version, "APROBADA", null), revisora));
        return id;
    }

    protected Pedido pedido() {
        return new Pedido(imagenAprobada());
    }

    /** Creado y aprobado por otra persona: ya se puede mostrar. */
    protected UUID enElAire(Pedido pedido) {
        UUID id = comoServicio(() -> gestion.crear(pedido.armar(), UUID.randomUUID(), operadora))
                .campanaId();
        comoServicio(() -> campanaCU.aprobar(id, revisora));
        return id;
    }

    static byte[] png(int ancho, int alto) {
        try (var salida = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB), "png", salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Un pedido valido; cada prueba cambia lo que le importa. */
    protected final class Pedido {
        final UUID imagen;
        PublicoDeAnuncio publico = PublicoDeAnuncio.TODAS;
        OffsetDateTime inicio = OffsetDateTime.now().minusHours(1);
        OffsetDateTime fin = OffsetDateTime.now().plusDays(10);
        String moneda = "BOB";
        String total = "500.00";
        String diario = "50.00";
        boolean porToque;
        String precio = "20.00";
        int tope = 3;
        UUID cuenta = cuentaId;

        Pedido(UUID imagen) {
            this.imagen = imagen;
        }

        CU183GestionarAnuncio.Nuevo armar() {
            return new CU183GestionarAnuncio.Nuevo(
                    cuenta,
                    imagen,
                    "Semana del dos por uno",
                    LugarDeAnuncio.INICIO,
                    publico,
                    inicio,
                    fin,
                    moneda,
                    new BigDecimal(total),
                    new BigDecimal(diario),
                    porToque,
                    new BigDecimal(precio),
                    tope);
        }
    }

    /** Doble declarado del almacen (regla 65): guarda en memoria y se puede dar por caido. */
    static final class AlmacenDeEnsayo implements AlmacenDelSocio {
        final Map<String, byte[]> objetos = new ConcurrentHashMap<>();
        boolean caido;

        @Override
        public String guardar(String carpeta, byte[] datos, String tipoMime) {
            if (caido) {
                throw new AlmacenNoDisponible("caido", null);
            }
            String clave = carpeta + "/" + UUID.randomUUID();
            objetos.put(clave, datos.clone());
            return clave;
        }

        @Override
        public String guardarEscribiendo(String carpeta, Escritura contenido, String tipoMime) {
            var salida = new java.io.ByteArrayOutputStream();
            try {
                contenido.en(salida);
            } catch (java.io.IOException imposible) {
                throw new java.io.UncheckedIOException(imposible);
            }
            return guardar(carpeta, salida.toByteArray(), tipoMime);
        }

        @Override
        public byte[] leer(String claveObjeto) {
            if (caido || !objetos.containsKey(claveObjeto)) {
                throw new AlmacenNoDisponible("caido o sin el objeto", null);
            }
            return objetos.get(claveObjeto).clone();
        }
    }
}
