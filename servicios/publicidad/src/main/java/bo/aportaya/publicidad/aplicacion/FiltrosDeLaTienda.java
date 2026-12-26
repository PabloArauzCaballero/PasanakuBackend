package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Consulta;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.FiltroInvalido;
import bo.aportaya.publicidad.dominio.CursorDelCatalogo;
import bo.aportaya.publicidad.dominio.OrdenDelCatalogo;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio.Cercania;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio.Filtros;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** CU-140 · la consulta de la tienda validada ANTES de tocar la base (AP-CU140-01, 02, 04, 05 y 06). Sin estado. */
final class FiltrosDeLaTienda {

    private static final CodigoError PRECIO_INVALIDO = CodigoError.de(140, 2);
    private static final CodigoError BUSQUEDA_FUERA_DE_RANGO = CodigoError.de(140, 4);
    private static final CodigoError UBICACION_INCOMPLETA = CodigoError.de(140, 6);
    private static final Pattern PRECIO = Pattern.compile("^\\d{1,12}\\.\\d{2}$");
    private static final Pattern MARCAS = Pattern.compile("\\p{M}+");

    private FiltrosDeLaTienda() {}

    record Validada(OrdenDelCatalogo orden, Filtros filtros, String huella, Optional<List<Object>> posicion) {}

    /**
     * Las reglas que no necesitan la base, en el orden del CU: orden (01), precios (02), busqueda (04) y cursor
     * (05). Un pedido invalido no llega a abrir la consulta.
     */
    static Validada validar(Consulta c) {
        OrdenDelCatalogo orden = traducir(() -> OrdenDelCatalogo.de(c.orden().orElse(null)));
        Optional<BigDecimal> min = c.precioMin().map(FiltrosDeLaTienda::precio);
        Optional<BigDecimal> max = c.precioMax().map(FiltrosDeLaTienda::precio);
        if (min.isPresent() && max.isPresent() && min.get().compareTo(max.get()) > 0) {
            throw new FiltroInvalido(PRECIO_INVALIDO, "El precio minimo no puede ser mayor que el maximo.");
        }
        Optional<String> normalizada = c.q().map(FiltrosDeLaTienda::normalizar);
        normalizada.ifPresent(n -> {
            int largo = n.codePointCount(0, n.length());
            // El caracter nulo no entra en un texto de PostgreSQL: se rechaza aca, no con un error de la base.
            if (largo < 2 || largo > 80 || n.indexOf('\0') >= 0) {
                throw new FiltroInvalido(BUSQUEDA_FUERA_DE_RANGO, "Escribi entre 2 y 80 letras para buscar.");
            }
        });
        Optional<Cercania> cercania = cercania(c, orden);
        var filtros = new Filtros(
                c.q().map(q -> Filtros.escaparComodines(q.strip())),
                Optional.empty(),
                c.socio(),
                min,
                max,
                c.entregaMaxDias(),
                c.calificacionMin(),
                cercania);
        // La categoria entra a la huella por su CODIGO: el id se resuelve despues, contra la base.
        String huella = CursorDelCatalogo.huellaDe(
                normalizada, c.categoria(), c.socio(), min, max, c.entregaMaxDias(), c.calificacionMin());
        if (cercania.isPresent()) {
            // Se suma solo con ubicacion: la huella sin ella sigue siendo la de 1.3.0 y los cursores en uso valen.
            huella = CursorDelCatalogo.huellaDe(
                    Optional.of(huella),
                    c.latitud(),
                    c.longitud(),
                    cercania.get().radioKm());
        }
        return posicionar(c, orden, filtros, huella);
    }

    /** {@code lat} y {@code lon} van juntas; el radio y el orden por cercania las necesitan (AP-CU140-06). */
    private static Optional<Cercania> cercania(Consulta c, OrdenDelCatalogo orden) {
        boolean completa = c.latitud().isPresent() && c.longitud().isPresent();
        boolean pedida = c.latitud().isPresent()
                || c.longitud().isPresent()
                || c.radioKm().isPresent()
                || orden == OrdenDelCatalogo.CERCANIA;
        if (pedida && !completa) {
            throw new FiltroInvalido(UBICACION_INCOMPLETA, "Para ver lo que esta cerca hace falta tu ubicacion.");
        }
        return completa
                ? Optional.of(new Cercania(
                        new BigDecimal(c.latitud().get()),
                        new BigDecimal(c.longitud().get()),
                        c.radioKm()))
                : Optional.empty();
    }

    private static Validada posicionar(Consulta c, OrdenDelCatalogo orden, Filtros filtros, String huella) {
        boolean cursorViejo = c.despuesDeFecha().isPresent() || c.despuesDeId().isPresent();
        Optional<List<Object>> posicion;
        if (c.cursor().isPresent()) {
            if (cursorViejo) {
                throw cursorInvalido();
            }
            posicion =
                    Optional.of(traducir(() -> CursorDelCatalogo.leer(c.cursor().get(), orden, huella))
                            .claves());
        } else if (cursorViejo) {
            if (orden != OrdenDelCatalogo.RECIENTES
                    || c.despuesDeFecha().isEmpty()
                    || c.despuesDeId().isEmpty()) {
                throw cursorInvalido();
            }
            posicion = Optional.of(
                    List.of(c.despuesDeFecha().get(), c.despuesDeId().get()));
        } else {
            posicion = Optional.empty();
        }
        return new Validada(orden, filtros, huella, posicion);
    }

    /** Sin acentos, sin mayusculas y sin espacios en los bordes: para medir {@code q} (R-PUB-09). */
    static String normalizar(String texto) {
        return MARCAS.matcher(Normalizer.normalize(texto.strip(), Normalizer.Form.NFD))
                .replaceAll("")
                .toLowerCase(Locale.ROOT);
    }

    private static BigDecimal precio(String texto) {
        if (!PRECIO.matcher(texto).matches()) {
            throw new FiltroInvalido(PRECIO_INVALIDO, "El precio va con dos decimales, por ejemplo 120.50.");
        }
        return new BigDecimal(texto);
    }

    /** Los atomos de dominio rechazan con ErrorDeNegocio (422 en el resto del servicio); aca es un 400 del filtro. */
    private static <T> T traducir(Supplier<T> paso) {
        try {
            return paso.get();
        } catch (FiltroInvalido e) {
            throw e;
        } catch (ErrorDeNegocio e) {
            throw new FiltroInvalido(e.codigo(), e.getMessage());
        }
    }

    private static FiltroInvalido cursorInvalido() {
        return new FiltroInvalido(
                CursorDelCatalogo.INVALIDO, "Esa pagina ya no corresponde a lo que estas viendo. Volve al principio.");
    }
}
