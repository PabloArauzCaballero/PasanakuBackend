package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio;
import bo.aportaya.plataforma.dominio.Reloj;

/** El rastro de lectura real, para las pruebas que arman casos de uso desde otro paquete. */
public final class RastrosDePrueba {

    private RastrosDePrueba() {}

    public static RastroDelLibro delLibro() {
        return new RastroDelLibro(new LibroDeAsientosRepositorio(), Reloj.delSistema());
    }
}
