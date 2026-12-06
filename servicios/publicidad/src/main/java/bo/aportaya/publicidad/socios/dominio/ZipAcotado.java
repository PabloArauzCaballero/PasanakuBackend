package bo.aportaya.publicidad.socios.dominio;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * CU-144 · recorrer un ZIP (el de imagenes o un XLSX) sin bomba ZIP: CADA entrada se infla aca, tambien las que no
 * interesan o pasan su tope, contra un tope GLOBAL de bytes descomprimidos y un tope de cantidad de entradas. Asi
 * {@code ZipInputStream.closeEntry()} nunca infla a ciegas el resto de una entrada descartada (R0-641 #2).
 */
final class ZipAcotado {

    private ZipAcotado() {}

    /** Los topes: total descomprimido, por entrada guardada y cantidad de entradas. */
    record Topes(long totalMaximo, long entradaMaxima, int entradasMaximas) {}

    /**
     * Entrega a {@code tomar} cada entrada que {@code quiere} acepta, con su contenido, o {@code null} si paso el tope
     * por entrada (el llamador decide si eso es un error o una celda marcada). Pasar el total o la cantidad de entradas,
     * o un ZIP ilegible, es {@link PlanillaDeCatalogo.PlanillaInvalida}.
     */
    static void recorrer(byte[] zip, Topes topes, Predicate<ZipEntry> quiere, BiConsumer<ZipEntry, byte[]> tomar) {
        long total = 0;
        int entradas = 0;
        byte[] buffer = new byte[8192];
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                if (++entradas > topes.entradasMaximas()) {
                    throw new PlanillaDeCatalogo.PlanillaInvalida("El ZIP tiene demasiados archivos.");
                }
                boolean guardar = !e.isDirectory() && quiere.test(e);
                ByteArrayOutputStream contenido = guardar ? new ByteArrayOutputStream() : null;
                for (int n = in.read(buffer); n != -1; n = in.read(buffer)) {
                    total += n;
                    if (total > topes.totalMaximo()) {
                        throw new PlanillaDeCatalogo.PlanillaInvalida("El archivo descomprimido es demasiado grande.");
                    }
                    if (contenido != null && contenido.size() + (long) n > topes.entradaMaxima()) {
                        contenido = null; // paso su tope: se sigue inflando SOLO para contarlo, sin guardarlo
                    } else if (contenido != null) {
                        contenido.write(buffer, 0, n);
                    }
                }
                if (guardar) {
                    tomar.accept(e, contenido == null ? null : contenido.toByteArray());
                }
            }
        } catch (IOException ilegible) {
            throw new PlanillaDeCatalogo.PlanillaInvalida("El ZIP no se puede leer.");
        }
    }
}
