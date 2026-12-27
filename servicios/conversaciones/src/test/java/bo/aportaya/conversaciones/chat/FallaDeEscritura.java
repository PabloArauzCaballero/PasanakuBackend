package bo.aportaya.conversaciones.chat;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** La base rechaza escribir la fila de una persona con un error que esperar no arregla; la de las demas entra. */
final class FallaDeEscritura implements AutoCloseable {

    private static final String TABLA = "conversaciones.miembro_socio_chat";
    private final JdbcTemplate dueno;

    private FallaDeEscritura(JdbcTemplate dueno) {
        this.dueno = dueno;
    }

    static FallaDeEscritura de(String operaciones, UUID usuario) {
        var dueno = new JdbcTemplate(ComoElServicio.dueno());
        dueno.execute("CREATE OR REPLACE FUNCTION public.falla_de_ensayo() RETURNS trigger LANGUAGE plpgsql AS "
                + "$$ BEGIN RAISE EXCEPTION 'falla de ensayo' USING ERRCODE = '42501'; END $$");
        dueno.execute("CREATE TRIGGER falla_de_ensayo BEFORE " + operaciones + " ON " + TABLA
                + " FOR EACH ROW WHEN (NEW.usuario_id = '" + usuario + "') EXECUTE FUNCTION public.falla_de_ensayo()");
        return new FallaDeEscritura(dueno);
    }

    @Override
    public void close() {
        dueno.execute("DROP TRIGGER falla_de_ensayo ON " + TABLA);
    }
}
