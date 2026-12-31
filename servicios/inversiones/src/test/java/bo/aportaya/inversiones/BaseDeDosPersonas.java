package bo.aportaya.inversiones;

import bo.aportaya.inversiones.aplicacion.VistaCorrida;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Lo comun de las pruebas de R-INV-11: un devengo que se puede pedir, y dos personas del equipo. */
abstract class BaseDeDosPersonas extends BaseDeAnalisis {

    protected static final LocalDate FECHA = LocalDate.of(2026, 10, 22);

    protected static final String MOTIVO = "El reloj no corrió ese día";

    protected UUID posicion;
    protected ContextoSesion quien;
    protected ContextoSesion otra;

    @BeforeEach
    void personas() {
        conSaldo("20000.00");
        posicion = posicionConfirmada(PRODUCTO_DPF, "10000.00");
        quien = comoPersonal(persona());
        otra = comoPersonal(persona());
    }

    /** Como lo emite identidad para el personal: sin ese rol, las politicas de fila no dejan ver las posiciones ajenas. */
    private static ContextoSesion comoPersonal(UUID id) {
        return ContextoSesion.de(id, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    protected UUID persona() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                                               estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Persona', 'De prueba', ?, DATE '1990-01-01', 'ACTIVO', 'BASICO', 'es', 'America/La_Paz', now())
                """,
                id,
                id.toString().substring(0, 12),
                "+5917" + String.format("%07d", Math.floorMod(id.getLeastSignificantBits(), 10_000_000)));
        return id;
    }

    protected int devengos() {
        return contar("select count(*)::int from inversiones.devengo_dpf where posicion_inversion_id = ?", posicion);
    }

    protected VistaCorrida pedida() {
        return aMano.pedirDevengo(FECHA, MOTIVO, clave(), quien);
    }
}
