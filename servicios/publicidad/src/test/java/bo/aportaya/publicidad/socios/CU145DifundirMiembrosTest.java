package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.socios.aplicacion.DifundirMiembros;
import bo.aportaya.publicidad.socios.infraestructura.DifusionDeMiembrosRepositorio;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-145 · el aviso de miembros contra PostgreSQL real con el rol del servicio: lo que el chat necesita (ADR-070). */
class CU145DifundirMiembrosTest extends BaseDeSocios {

    private DifundirMiembros difundir;

    @BeforeEach
    void armar() {
        difundir = new DifundirMiembros(tx, new DifusionDeMiembrosRepositorio(), new Outbox("publicidad"));
        todos();
    }

    private void todos() {
        while (difundir.correr(200) > 0) {
            // otras pruebas dejan vinculos pendientes
        }
    }

    private static String avisos(UUID usuario) {
        return uno(
                """
                SELECT coalesce(string_agg(payload->>'rol' || ':' || (payload->>'activo') || ':' || (payload->>'version'), ',' ORDER BY (payload->>'version')::bigint), '')
                  FROM publicidad.evento_dominio
                 WHERE tipo = 'publicidad.miembro_de_socio_actualizado' AND payload->>'usuarioId' = ?
                """,
                usuario.toString());
    }

    @Test
    @DisplayName(
            "Dado un vínculo que cambió de rol y después se revocó · Cuando corre la difusión, aunque corra dos veces · Entonces sale un solo aviso con el estado vigente y su versión")
    void unSoloAvisoConLoVigente() {
        UUID socio = socioActivoConProducto();
        UUID u = vinculado(socio, "VENTAS");
        todos();
        assertThat(avisos(u)).isEqualTo("VENTAS:true:1");
        fixtura.execute("UPDATE publicidad.representante_socio_comercial SET rol = 'ATENCION' WHERE usuario_id = ?", u);
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET estado = 'REVOCADO' WHERE usuario_id = ?", u);
        todos();
        todos();
        assertThat(avisos(u)).isEqualTo("VENTAS:true:1,ATENCION:false:3");
    }

    @Test
    @DisplayName("rechaza la base cambiar la versión de un vínculo sin cambiar su rol ni su acceso (R-PUB-22)")
    void laVersionNoSeToca() {
        UUID u = vinculado(socioActivoConProducto(), "ADMIN");
        assertThatThrownBy(() -> fixtura.execute(
                        "UPDATE publicidad.representante_socio_comercial SET version = 9 WHERE usuario_id = ?", u))
                .hasMessageContaining("R-PUB-22");
    }
}
