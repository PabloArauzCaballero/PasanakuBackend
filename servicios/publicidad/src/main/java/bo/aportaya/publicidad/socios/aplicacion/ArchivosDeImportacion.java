package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Fila;
import bo.aportaya.publicidad.socios.dominio.PlanillaDeCatalogo;
import bo.aportaya.publicidad.socios.dominio.TipoRealDeArchivo;
import bo.aportaya.publicidad.socios.dominio.VistaPreviaDeCatalogo.Preparada;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** CU-144 · lo que una importacion deja en el almacen privado, antes de su transaccion: planilla, ZIP limpio e imagenes. */
record ArchivosDeImportacion(String planilla, String zip, List<Fila> filas) {

    static ArchivosDeImportacion guardar(
            AlmacenDelSocio almacen, UUID socioId, byte[] planilla, Preparada vista, boolean confirmable) {
        String carpeta = "socios/" + socioId + "/catalogo";
        try {
            String clavePlanilla = almacen.guardar(
                    carpeta,
                    planilla,
                    "XLSX".equals(vista.formato()) ? PlanillaDeCatalogo.TIPO_XLSX : TipoRealDeArchivo.CSV);
            String claveZip =
                    vista.hayImagenes() ? almacen.guardar(carpeta, vista.zipSinRastro(), TipoRealDeArchivo.ZIP) : null;
            // Solo una importacion confirmable guarda cada imagen por separado (una vez por nombre).
            return new ArchivosDeImportacion(
                    clavePlanilla, claveZip, confirmable ? conImagen(almacen, socioId, vista) : vista.filas());
        } catch (AlmacenDelSocio.AlmacenNoDisponible caido) {
            throw CU143AltaDeSocioConKyb.dependenciaCaida();
        }
    }

    private static List<Fila> conImagen(AlmacenDelSocio almacen, UUID socioId, Preparada vista) {
        Map<String, String> guardadas = new HashMap<>();
        List<Fila> filas = new ArrayList<>();
        for (Fila f : vista.filas()) {
            String clave = guardadas.computeIfAbsent(
                    f.datos().get("imagen"),
                    n -> almacen.guardar(
                            "socios/" + socioId + "/productos",
                            vista.imagenes().get(n),
                            vista.tipos().get(n)));
            filas.add(new Fila(f.numero(), f.estado(), f.datos(), clave, f.errores(), null));
        }
        return filas;
    }
}
