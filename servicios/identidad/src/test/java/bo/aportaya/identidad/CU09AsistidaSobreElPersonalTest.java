package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §4b · las cuentas del personal no se recuperan por esta via, y quien pide ve lo mismo que con una inexistente. */
class CU09AsistidaSobreElPersonalTest extends BaseDeRecuperacionAsistida {

    @Test
    @DisplayName(
            "Dada una cuenta del personal · Cuando alguien pide recuperarla con ayuda · Entonces ve lo mismo que con una inexistente · Y el equipo no recibe nada")
    void laDelPersonalSigueElRecorridoDeUnaInexistente() {
        Persona interna = persona();
        siembra.execute(
                """
                INSERT INTO identidad.usuario_interno (id, usuario_id, departamento, cargo, debe_cambiar_contrasena)
                VALUES (gen_random_uuid(), ?, 'Sistemas', 'Analista de prueba', false)
                """,
                interna.id());

        Pedido delPersonal = enRevision(interna.telefono());
        Pedido porCorreo = enRevision(interna.correo());
        Pedido inexistente = enRevision(TelefonosDePrueba.unico());

        assertThat(ayuda.consultar(delPersonal.id(), delPersonal.credencial(), origen()))
                .isEqualTo(ayuda.consultar(inexistente.id(), inexistente.credencial(), origen()));
        assertThat(ids()).doesNotContain(delPersonal.id(), porCorreo.id(), inexistente.id());
        rechaza("AP-CU09-11", () -> verificar(delPersonal.id(), ana));
        assertThat(siembra.fetchValue(
                        "SELECT count(*)::int FROM identidad.recuperacion_asistida WHERE usuario_id = ?", interna.id()))
                .isEqualTo(0);
    }
}
