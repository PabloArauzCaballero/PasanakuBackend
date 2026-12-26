package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.ResultadoDeRevocacion;
import bo.aportaya.identidad.web.generado.modelo.EntradaActualizarUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoDetalle;
import java.util.UUID;

/** Condicion 268 · superusuarios sinteticos y los actos que los tocan. */
abstract class BaseDeSuperusuarios extends BaseDeDosPersonas {

    protected static final String MOTIVO_LARGO = "Dejo el area de sistemas";

    /** Un operador con SUPER_ADMIN y su TOTP confirmado: puede entrar. */
    protected static UUID superusuario() {
        UUID persona = invitadoComoSuperusuario();
        fixtura.factor(persona, "TOTP", true, true);
        return persona;
    }

    /** Tiene el rol y la cuenta activa, pero nunca activo su segundo factor: no puede entrar. */
    protected static UUID invitadoComoSuperusuario() {
        UUID persona = operador();
        fixtura.asignarRol(persona, rolDeSuperusuario(), operador());
        return persona;
    }

    /** Como el del catalogo: otras pruebas de la misma base lo encuentran creado. */
    private static UUID rolDeSuperusuario() {
        semilla.execute(
                """
                INSERT INTO identidad.rol (id, codigo, nombre, ambito, departamento, es_sistema)
                VALUES (gen_random_uuid(), 'SUPER_ADMIN', 'Superusuario', 'GLOBAL', 'SISTEMAS', true)
                ON CONFLICT (codigo) DO NOTHING
                """);
        return rolLlamado("SUPER_ADMIN");
    }

    protected static UUID asignacionDe(UUID persona) {
        return (UUID) columna("SELECT id FROM identidad.asignacion_rol WHERE usuario_id = ?", persona);
    }

    protected static ResultadoDeRevocacion quitar(UUID quien, UUID aQuien) {
        return gobierno.revocar(asignacionDe(aQuien), MOTIVO_LARGO, true, EVIDENCIA, como(quien));
    }

    protected static UsuarioInternoDetalle cambiarEstado(
            UUID quien, UUID aQuien, EntradaActualizarUsuarioInterno.EstadoEnum estado) {
        return gestion.actualizar(
                aQuien,
                new EntradaActualizarUsuarioInterno()
                        .estado(estado)
                        .motivo("Creemos que tomaron su cuenta")
                        .evidenciaMfa(EVIDENCIA),
                como(quien));
    }

    protected static String estadoDe(UUID persona) {
        return (String) columna("SELECT estado FROM identidad.usuario WHERE id = ?", persona);
    }

    protected static void sigueSiendoSuperusuario(UUID persona) {
        assertThat(asignaciones(persona)).isEqualTo(1);
    }
}
