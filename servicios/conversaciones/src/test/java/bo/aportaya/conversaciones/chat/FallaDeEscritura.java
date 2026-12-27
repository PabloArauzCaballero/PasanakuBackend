package bo.aportaya.conversaciones.chat;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** La base rechaza escribir la fila de una persona con un error que esperar no arregla; la de las demas entra. */
final class FallaDeEscritura implements AutoCloseable {

    private static final String TABLA = "conversaciones.miembro_socio_chat";
    private final JdbcTemplate dueno;
    private final String nombre;

    private FallaDeEscritura(JdbcTemplate dueno, String nombre) {
        this.dueno = dueno;
        this.nombre = nombre;
    }

    static FallaDeEscritura de(String operaciones, UUID usuario) {
        return de(operaciones, usuario, "");
    }

    /** @param ademas condicion extra sobre la fila, por ejemplo {@code " AND NEW.activo"}. */
    static FallaDeEscritura de(String operaciones, UUID usuario, String ademas) {
        var dueno = new JdbcTemplate(ComoElServicio.dueno());
        dueno.execute("CREATE OR REPLACE FUNCTION public.falla_de_ensayo() RETURNS trigger LANGUAGE plpgsql AS "
                + "$$ BEGIN RAISE EXCEPTION 'falla de ensayo' USING ERRCODE = '42501'; END $$");
        String nombre = "falla_de_ensayo_" + usuario.toString().replace("-", "");
        dueno.execute("CREATE TRIGGER " + nombre + " BEFORE " + operaciones + " ON " + TABLA
                + " FOR EACH ROW WHEN (NEW.usuario_id = '" + usuario + "'" + ademas
                + ") EXECUTE FUNCTION public.falla_de_ensayo()");
        return new FallaDeEscritura(dueno, nombre);
    }

    @Override
    public void close() {
        dueno.execute("DROP TRIGGER " + nombre + " ON " + TABLA);
    }
}
