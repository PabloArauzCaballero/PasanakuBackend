package bo.aportaya.publicidad.socios;

import static bo.aportaya.publicidad.socios.CU145UsuariosDelSocioTest.vinculo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Invitado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-145 · quien es o fue parte del negocio, que nucleo pregunta antes de una firma. PostgreSQL real, con el rol real. */
class CU145VinculoConElNegocioTest extends BaseDeSocios {

    private boolean vinculado(UUID socio, UUID persona) {
        return vinculos.vinculado(socio, persona, 12, "127.0.0.1", sesionDe(usuario()));
    }

    private void revocar(UUID socio, UUID persona, UUID admin) {
        cambios.revocar(socio, vinculo(socio, persona), UUID.randomUUID().toString(), portal(admin), false);
    }

    private OffsetDateTime baja(UUID socio, UUID persona) {
        return fixtura.fetchOne(
                        "SELECT revocado_en FROM publicidad.representante_socio_comercial WHERE id = ?",
                        vinculo(socio, persona))
                .get(0, OffsetDateTime.class);
    }

    private void bajaHace(UUID socio, UUID persona, String cuanto) {
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET revocado_en = now() - ?::interval WHERE id = ?::uuid",
                cuanto,
                vinculo(socio, persona));
    }

    @Test
    @DisplayName(
            "rechaza decir que no a quien es parte hoy: cualquier rol, un vínculo sin rol y el representante legal")
    void parteHoy() {
        UUID socio = socioActivoConProducto();
        UUID atencion = vinculado(socio, "ATENCION");
        UUID sinRol = vinculado(socio, "VENTAS");
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET rol = NULL WHERE id = ?::uuid",
                vinculo(socio, sinRol));
        UUID legal = UUID.fromString(
                uno("SELECT representante_legal_id::text FROM publicidad.socio_comercial WHERE id = ?", socio));

        assertThat(vinculado(socio, atencion)).isTrue();
        assertThat(vinculado(socio, sinRol)).isTrue();
        assertThat(vinculado(socio, legal)).isTrue();
        assertThat(vinculado(socio, usuario())).as("nunca fue parte").isFalse();
        assertThat(vinculado(socioActivoConProducto(), atencion))
                .as("de otro negocio")
                .isFalse();
    }

    @Test
    @DisplayName("reintento de la baja: guarda su fecha una vez, y a esa persona se la sigue contando 12 meses")
    void parteHastaHacePoco() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID persona = vinculado(socio, "VENTAS");
        assertThat(baja(socio, persona)).isNull();

        revocar(socio, persona, admin);
        OffsetDateTime fecha = baja(socio, persona);
        assertThat(fecha)
                .isBetween(
                        OffsetDateTime.now().minusMinutes(1),
                        OffsetDateTime.now().plusSeconds(1));
        revocar(socio, persona, admin);
        assertThat(baja(socio, persona)).isEqualTo(fecha);
        assertThat(vinculado(socio, persona)).isTrue();

        bajaHace(socio, persona, "11 months 27 days");
        assertThat(vinculado(socio, persona)).isTrue();
        bajaHace(socio, persona, "12 months");
        assertThat(vinculado(socio, persona)).as("a los 12 meses justos").isFalse();
        assertThat(vinculos.vinculado(socio, persona, 13, "127.0.0.1", sesionDe(usuario())))
                .as("con un plazo más largo")
                .isTrue();
    }

    @Test
    @DisplayName("rechaza decir que no si la baja no tiene fecha, o si el negocio no existe (404)")
    void anteLaDuda() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID persona = vinculado(socio, "VENTAS");
        revocar(socio, persona, admin);
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET revocado_en = NULL WHERE id = ?::uuid",
                vinculo(socio, persona));

        assertThat(vinculado(socio, persona)).isTrue();
        assertThatThrownBy(() -> vinculado(UUID.randomUUID(), persona))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
    }

    @Test
    @DisplayName("reintento de acceso: quien vuelve al negocio es parte, y su baja anterior queda guardada")
    void vuelve() {
        UUID socio = socioActivoConProducto();
        var operador = sesionDe(usuario());
        var admin = cu145.invitar(
                socio,
                new Invitado("admin@ejemplo.bo", "Persona Prueba", null, null),
                rol("ADMIN"),
                UUID.randomUUID().toString(),
                operador,
                true);
        var invitado = new Invitado("vuelve@ejemplo.bo", "Persona Vuelve", null, null);
        UUID persona = cu145.invitar(
                        socio, invitado, rol("VENTAS"), UUID.randomUUID().toString(), operador, true)
                .vinculo()
                .usuarioId();
        revocar(socio, persona, admin.vinculo().usuarioId());
        bajaHace(socio, persona, "2 years");
        OffsetDateTime fecha = baja(socio, persona);
        assertThat(vinculado(socio, persona)).isFalse();

        cu145.invitar(socio, invitado, rol("VENTAS"), UUID.randomUUID().toString(), operador, true);

        assertThat(vinculado(socio, persona)).isTrue();
        assertThat(baja(socio, persona)).isEqualTo(fecha);
    }

    @Test
    @DisplayName(
            "rechaza decir que no a quien dejó de ser representante legal, sin importar cuándo, y conserva los otros vínculos")
    void representanteLegalReemplazado() {
        UUID operador = usuario();
        UUID socio = expedienteCompleto(operador);
        UUID primero = UUID.fromString(
                uno("SELECT representante_legal_id::text FROM publicidad.socio_comercial WHERE id = ?", socio));
        UUID segundo = usuario();
        UUID tercero = usuario();
        for (UUID persona : java.util.List.of(segundo, tercero)) {
            identidad.niveles.put(persona, "INTERMEDIO");
        }
        designar(socio, primero, sesionDe(operador));
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.representante_socio_comercial WHERE socio_comercial_id = ?",
                        socio))
                .as("designar a la misma persona no la da de baja")
                .isZero();

        designar(socio, segundo, sesionDe(operador));
        assertThat(vinculado(socio, primero)).isTrue();
        assertThat(vinculado(socio, segundo)).isTrue();
        bajaHace(socio, primero, "11 months 27 days");
        assertThat(vinculado(socio, primero)).isTrue();
        bajaHace(socio, primero, "12 months");
        assertThat(vinculado(socio, primero))
                .as("haber sido representante legal cuenta siempre (condición 190)")
                .isTrue();
        bajaHace(socio, primero, "5 years");
        assertThat(vinculado(socio, primero)).isTrue();

        designar(socio, primero, sesionDe(operador));
        designar(socio, tercero, sesionDe(operador));
        assertThat(vinculado(socio, primero))
                .as("volvió a serlo: cuenta desde la última baja")
                .isTrue();
        assertThat(vinculado(socio, segundo)).isTrue();
        assertThat(cu145.listar(socio, sesionDe(operador), true, null))
                .as("no aparece como usuario")
                .isEmpty();
    }
}
