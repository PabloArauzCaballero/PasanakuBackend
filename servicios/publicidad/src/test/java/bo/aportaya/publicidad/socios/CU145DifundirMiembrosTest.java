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
    @DisplayName(
            "cuadre de la puesta al día: los vínculos que ya existían, de un negocio aprobado antes, se avisan una vez con su estado, también el revocado")
    void losQueYaExistian() {
        UUID socio = socioActivoConProducto();
        UUID antiguo = vinculado(socio, "ADMIN");
        UUID exIntegrante = vinculado(socio, "ATENCION");
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET estado = 'REVOCADO' WHERE usuario_id = ?",
                exIntegrante);
        // Como quedaron antes de este cambio: sin version y sin marca de avisado.
        for (UUID u : java.util.List.of(antiguo, exIntegrante)) {
            fixtura.transaction(t -> {
                t.dsl().execute("SET LOCAL session_replication_role = replica");
                t.dsl()
                        .execute(
                                "UPDATE publicidad.representante_socio_comercial SET version = NULL, version_difundida = NULL WHERE usuario_id = ?",
                                u);
            });
        }
        todos();
        todos();
        assertThat(avisos(antiguo)).isEqualTo("ADMIN:true:0");
        assertThat(avisos(exIntegrante)).isEqualTo("ATENCION:false:0");
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET estado = 'REVOCADO' WHERE usuario_id = ?",
                antiguo);
        todos();
        assertThat(avisos(antiguo)).isEqualTo("ADMIN:true:0,ADMIN:false:1");
    }

    @Test
    @DisplayName("cuadre con el pacto: publica exactamente los campos que el chat va a leer")
    void pacto() throws Exception {
        java.nio.file.Path p = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var pacto = json.readTree(java.nio.file.Files.readString(
                p.resolve("contratos/pactos/publicidad-conversaciones-miembro-de-socio.json")));
        UUID u = vinculado(socioActivoConProducto(), "ATENCION");
        todos();
        var publicado = json.readTree(uno(
                "SELECT payload FROM publicidad.evento_dominio WHERE tipo = '%s' AND payload->>'usuarioId' = ?"
                        .formatted(pacto.path("tipo").asText()),
                u.toString()));
        assertThat(publicado.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> pacto.path("campos")
                .fieldNames());
    }

    @Test
    @DisplayName(
            "rechaza que alguien atienda el chat si el paquete no lo incluye, y a medida solo atiende con el permiso")
    void chatPorPaqueteYPermiso() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID aMedida = vinculado(socio, "A_MEDIDA");
        todos();
        assertThat(avisos(admin)).isEqualTo("ADMIN:true:1");
        assertThat(avisos(aMedida)).isEqualTo("VENTAS:true:1");
        fixtura.execute(
                """
                INSERT INTO publicidad.permiso_usuario_socio (representante_socio_comercial_id, permiso, otorgado_por, otorgado_en)
                SELECT id, 'CHAT_ATENDER', usuario_id, now() FROM publicidad.representante_socio_comercial WHERE usuario_id = ?
                """,
                aMedida);
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET version = version + 1 WHERE usuario_id = ?",
                aMedida);
        todos();
        assertThat(avisos(aMedida)).isEqualTo("VENTAS:true:1,ATENCION:true:2");
        UUID paquete = UUID.randomUUID();
        fixtura.execute(
                """
                INSERT INTO publicidad.paquete_socio (id, codigo, nombre, descripcion, incluye_chat, incluye_publicidad, incluye_importacion, todas_las_categorias, estado, creado_en, actualizado_en)
                VALUES (?, ?, 'Sin chat', 'Sintetico', FALSE, TRUE, TRUE, TRUE, 'ACTIVO', now(), now())
                """,
                paquete,
                "SIN_CHAT_" + SECUENCIA.incrementAndGet());
        cu175.habilitar(socio, paquete, "Prueba", UUID.randomUUID().toString(), sesionDe(usuario()));
        todos();
        assertThat(avisos(admin)).isEqualTo("ADMIN:true:1,VENTAS:true:2");
        assertThat(avisos(aMedida)).isEqualTo("VENTAS:true:1,ATENCION:true:2,VENTAS:true:3");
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
