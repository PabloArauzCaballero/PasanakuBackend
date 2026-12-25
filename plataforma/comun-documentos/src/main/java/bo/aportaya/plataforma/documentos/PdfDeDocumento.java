package bo.aportaya.plataforma.documentos;

import bo.aportaya.plataforma.documentos.Documento.Columna;
import bo.aportaya.plataforma.documentos.Documento.Dato;
import bo.aportaya.plataforma.documentos.Documento.Tipo;
import bo.aportaya.plataforma.documentos.Documento.Verificacion;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureElement;
import org.apache.pdfbox.pdmodel.documentinterchange.taggedpdf.PDTableAttributeObject;
import org.apache.pdfbox.pdmodel.documentinterchange.taggedpdf.StandardStructureTypes;

/**
 * El documento como PDF: los datos arriba, la tabla con su encabezado en cada pagina, los totales, el codigo de verificacion
 * con su QR y el numero de pagina. Texto de verdad y etiquetado, no una imagen (ver {@link LienzoPdf}).
 *
 * <p>Las paginas ya escritas salen a un temporal, pero la estructura queda en memoria hasta guardar: por eso hay un tope de
 * paginas, y pasarlo es un error y no un corte.
 */
public final class PdfDeDocumento implements EscritorDeDocumento {

    /** Con media CPU, 98 paginas tardan 17 segundos, y 30 si hay dos a la vez. Se mira en cada fila: una consulta trabada la corta su propio tope. */
    public static final Duration TIEMPO_MAXIMO = Duration.ofSeconds(60);

    private static final int COLUMNAS_A_LO_ANCHO = 6;
    private static final float TITULO = 14f;
    private static final float LETRA = 8f;
    private static final float LETRA_MINIMA = 5f;
    private static final float INTERLINEA = 10f;
    private static final float AIRE = 3f;
    private static final float SEPARACION = 12f;
    private static final float LADO_DEL_QR = 72f;

    private final TurnosDePdf turnos;
    private final UUID solicitante;
    private final int maximoDePaginas;
    private final LongSupplier reloj;

    PdfDeDocumento(TurnosDePdf turnos, UUID solicitante, int maximoDePaginas, LongSupplier reloj) {
        if (maximoDePaginas <= 0) {
            throw new IllegalArgumentException("El PDF necesita un tope de paginas mayor que cero: " + maximoDePaginas);
        }
        this.turnos = turnos;
        this.solicitante = solicitante;
        this.maximoDePaginas = maximoDePaginas;
        this.reloj = reloj;
    }

    /**
     * @param solicitante quien lo pide: cada persona tiene uno a la vez, hasta que termina de bajarlo o pasan 20 segundos bajando
     * @param maximoDePaginas de la configuracion del servicio, sin valor por omision. Medido con la imagen de produccion: la
     *     estructura pide unos 0,2 MB por pagina hasta guardar, y con 512 MB el ADR-098 pone 100 paginas (unas 3.700 filas).
     *     Lo que sea mas largo va en CSV, que no junta nada en memoria
     * @throws IllegalArgumentException si el tope no es mayor que cero
     */
    public static PdfDeDocumento para(UUID solicitante, int maximoDePaginas) {
        return new PdfDeDocumento(
                TurnosDePdf.DEL_SERVICIO,
                Objects.requireNonNull(solicitante, "solicitante"),
                maximoDePaginas,
                System::nanoTime);
    }

    /**
     * Genera primero, entero y en memoria (100 paginas son menos de 1 MB), y recien despues escribe en {@code salida}. El
     * turno se ocupa solo mientras se genera: si no, una descarga con mala señal dejaria sin PDF a los demas. Y si algo
     * falla, a la salida no llego ni un byte.
     *
     * @throws DocumentoDemasiadoLargo si no entra en el tope de paginas
     * @throws GeneracionDemasiadoLenta si no termina en {@link #TIEMPO_MAXIMO}
     * @throws DemasiadosDocumentosALaVez si no hay turno, o si quien lo pide tiene otro sin terminar de bajar; no espera
     */
    @Override
    public Resumen escribir(Documento documento, Filas filas, OutputStream salida) {
        return turnos.unoPorPersona(solicitante, empiezaLaEntrega -> {
            var listo = new ByteArrayOutputStream();
            Resumen resumen = turnos.generando(() -> generar(documento, filas, listo));
            empiezaLaEntrega.run();
            try {
                listo.writeTo(salida);
                salida.flush();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return resumen;
        });
    }

    private Resumen generar(Documento documento, Filas filas, OutputStream salida) {
        var medida = new SalidaMedida(salida);
        try (var lienzo =
                new LienzoPdf(documento.titulo(), documento.columnas().size() > COLUMNAS_A_LO_ANCHO, maximoDePaginas)) {
            parrafo(lienzo, StandardStructureTypes.H1, documento.titulo(), TITULO);
            lienzo.bajar(AIRE * 2);
            renglones(lienzo, documento.datos());
            lienzo.bajar(SEPARACION);

            var tabla = new Tabla(lienzo, documento.columnas());
            long limite = reloj.getAsLong() + TIEMPO_MAXIMO.toNanos();
            filas.recorrer(fila -> {
                // Resta y no comparacion directa: nanoTime puede dar la vuelta.
                if (reloj.getAsLong() - limite > 0) {
                    throw new GeneracionDemasiadoLenta(TIEMPO_MAXIMO);
                }
                tabla.fila(fila);
            });

            lienzo.bajar(SEPARACION);
            renglones(lienzo, documento.totales());
            if (documento.verificacion().isPresent()) {
                verificacion(lienzo, documento.verificacion().get());
            }
            String leyenda = documento
                    .verificacion()
                    .map(v -> "Código de verificación: " + v.codigo())
                    .orElse(documento.titulo());
            lienzo.terminar(lienzo.fuente().limpiar(leyenda), medida);
            return new Resumen(tabla.escritas, medida.bytes(), medida.huella());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void renglones(LienzoPdf lienzo, List<Dato> datos) throws IOException {
        for (Dato d : datos) {
            parrafo(lienzo, StandardStructureTypes.P, d.etiqueta() + ": " + Celdas.paraPersonas(d.valor()), LETRA);
        }
    }

    private static void parrafo(LienzoPdf lienzo, String tipo, String texto, float letra) throws IOException {
        float interlinea = letra + INTERLINEA - LETRA;
        // De a una linea: un parrafo largo puede cruzar de pagina, y sigue siendo el mismo elemento.
        var elemento = lienzo.hijo(lienzo.cuerpo(), tipo);
        for (String linea : lienzo.fuente().lineas(texto, letra, lienzo.ancho())) {
            if (!lienzo.entra(interlinea)) {
                lienzo.nuevaPagina();
                elemento = lienzo.hijo(lienzo.cuerpo(), tipo);
            }
            lienzo.texto(elemento, List.of(linea), 0, 0, letra, interlinea);
            lienzo.bajar(interlinea);
        }
    }

    private static void verificacion(LienzoPdf lienzo, Verificacion v) throws IOException {
        lienzo.bajar(SEPARACION);
        if (!lienzo.entra(LADO_DEL_QR + INTERLINEA + AIRE * 2)) {
            lienzo.nuevaPagina();
        }
        parrafo(lienzo, StandardStructureTypes.P, "Código de verificación: " + v.codigo(), LETRA);
        lienzo.bajar(AIRE * 2);
        var figura = lienzo.hijo(lienzo.cuerpo(), StandardStructureTypes.Figure);
        figura.setAlternateDescription("Código QR para comprobar este documento. Código: " + v.codigo());
        lienzo.imagen(figura, v.qrPng(), "verificacion", LADO_DEL_QR);
        lienzo.bajar(LADO_DEL_QR);
    }

    /** La tabla, que se va escribiendo fila por fila y repite su encabezado al cambiar de pagina. */
    private static final class Tabla {

        private final LienzoPdf lienzo;
        private final List<Columna> columnas;
        private final float[] anchos;
        private final PDStructureElement tabla;
        private final PDStructureElement cuerpo;
        private long escritas;

        Tabla(LienzoPdf lienzo, List<Columna> columnas) throws IOException {
            this.lienzo = lienzo;
            this.columnas = columnas;
            float pesos = columnas.stream().mapToInt(Columna::peso).sum();
            this.anchos = new float[columnas.size()];
            for (int i = 0; i < anchos.length; i++) {
                anchos[i] = lienzo.ancho() * columnas.get(i).peso() / pesos;
            }
            this.tabla = lienzo.hijo(lienzo.cuerpo(), StandardStructureTypes.TABLE);
            encabezado(lienzo.hijo(tabla, StandardStructureTypes.T_HEAD));
            this.cuerpo = lienzo.hijo(tabla, StandardStructureTypes.T_BODY);
        }

        /** El primero se lee; los repetidos ({@code grupo} nulo) son adorno. */
        private void encabezado(PDStructureElement grupo) throws IOException {
            var titulos = new ArrayList<List<String>>();
            for (int i = 0; i < anchos.length; i++) {
                titulos.add(lienzo.fuente().lineas(columnas.get(i).titulo(), LETRA, util(i)));
            }
            float alto = alto(titulos);
            if (!lienzo.entra(alto)) {
                lienzo.nuevaPagina();
            }
            lienzo.fondo(alto);
            var renglon = grupo == null ? null : lienzo.hijo(grupo, StandardStructureTypes.TR);
            for (int i = 0; i < anchos.length; i++) {
                PDStructureElement celda = null;
                if (renglon != null) {
                    celda = lienzo.hijo(renglon, StandardStructureTypes.TH);
                    var alcance = new PDTableAttributeObject();
                    alcance.setScope(PDTableAttributeObject.SCOPE_COLUMN);
                    celda.addAttribute(alcance);
                }
                escribir(celda, i, titulos.get(i), LETRA);
            }
            lienzo.bajar(alto);
        }

        void fila(List<String> fila) {
            escritas++;
            Celdas.exigir(columnas, fila, escritas);
            try {
                var letras = new float[anchos.length];
                var textos = new ArrayList<List<String>>();
                for (int i = 0; i < anchos.length; i++) {
                    boolean numero = columnas.get(i).tipo() == Tipo.NUMERO;
                    letras[i] = numero ? letraParaElNumero(fila.get(i), i) : LETRA;
                    textos.add(
                            numero
                                    ? List.of(Celdas.paraPersonas(fila.get(i)))
                                    : lienzo.fuente().lineas(fila.get(i), LETRA, util(i)));
                }
                if (!lienzo.entra(alto(textos))) {
                    lienzo.nuevaPagina();
                    encabezado(null);
                }
                renglon(textos, letras);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        /** Un renglon mas alto que la pagina sigue en la proxima: un texto larguisimo no puede impedir bajar el resto. */
        private void renglon(List<List<String>> textos, float[] letras) throws IOException {
            List<List<String>> falta = textos;
            while (!lienzo.entra(alto(falta))) {
                int entran = (int) ((lienzo.libre() - 2 * AIRE) / INTERLINEA);
                escribir(tramo(falta, 0, entran), letras);
                falta = tramo(falta, entran, Integer.MAX_VALUE);
                lienzo.nuevaPagina();
                encabezado(null);
            }
            escribir(falta, letras);
        }

        private void escribir(List<List<String>> textos, float[] letras) throws IOException {
            var renglon = lienzo.hijo(cuerpo, StandardStructureTypes.TR);
            for (int i = 0; i < anchos.length; i++) {
                escribir(lienzo.hijo(renglon, StandardStructureTypes.TD), i, textos.get(i), letras[i]);
            }
            lienzo.bajar(alto(textos));
        }

        private static List<List<String>> tramo(List<List<String>> celdas, int desde, int hasta) {
            return celdas.stream()
                    .map(c -> c.subList(Math.min(desde, c.size()), Math.min(hasta, c.size())))
                    .toList();
        }

        private void escribir(PDStructureElement celda, int i, List<String> lineas, float letra) throws IOException {
            float x = AIRE;
            for (int k = 0; k < i; k++) {
                x += anchos[k];
            }
            if (columnas.get(i).tipo() == Tipo.NUMERO && lineas.size() == 1) {
                x += util(i) - lienzo.fuente().ancho(lineas.get(0), letra);
            }
            lienzo.texto(celda, lineas, x, AIRE, letra, INTERLINEA);
        }

        /** Un importe no se parte ni se corta: si no entra, se achica, y si ni asi, es un error de quien armo las columnas. */
        private float letraParaElNumero(String numero, int i) throws IOException {
            float ancho = lienzo.fuente().ancho(numero, LETRA);
            float letra = ancho <= util(i) ? LETRA : LETRA * util(i) / ancho;
            if (letra < LETRA_MINIMA) {
                throw new IllegalArgumentException(
                        "El numero de la celda " + (i + 1) + " de la fila " + escritas + " no entra en su columna.");
            }
            return letra;
        }

        private float util(int i) {
            return anchos[i] - 2 * AIRE;
        }

        private static float alto(List<List<String>> celdas) {
            return celdas.stream().mapToInt(List::size).max().orElse(1) * INTERLINEA + 2 * AIRE;
        }
    }
}
