package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R-UIF-15 · la respuesta a una autoridad la prepara una persona y la aprueba otra. Con el rol real del servicio
 * ({@code svc_cumplimiento}, RLS forzada); los ataques directos a la base tambien van con ese rol.
 */
class CU45DosPersonasRolRealTest extends BaseDeRespuestaAAutoridad {

    @Test
    @DisplayName(
            "Dada una respuesta preparada · Cuando la aprueba otra persona · Entonces sale, y queda quien registro, quien preparo y quien aprobo")
    void dosFirmas() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));
        assertThat(estado()).isEqualTo("EN_PROCESO");
        assertThat(eventos("cumplimiento.requerimiento_respondido"))
                .as("todavia no salio")
                .isZero();

        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba));

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.requerimiento_autoridad
                         WHERE id = ? AND estado = 'RESPONDIDO' AND registrado_por = ? AND preparada_por = ? AND respondido_por = ?
                        """,
                        oficio,
                        prepara.usuarioId(),
                        prepara.usuarioId(),
                        aprueba.usuarioId()))
                .isEqualTo(1);
        assertThat(eventos("cumplimiento.requerimiento_respondido")).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una respuesta · Cuando la aprueba quien la preparo · Entonces AP-CU45-06 y no sale")
    void quienPreparaNoAprueba() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));

        rechazaCon("AP-CU45-06", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, prepara)));
        assertThat(estado()).isEqualTo("EN_PROCESO");
    }

    @Test
    @DisplayName("Dado un oficio sin respuesta · Cuando se aprueba o se consulta · Entonces AP-CU45-07")
    void sinRespuestaNoHayQueAprobar() {
        rechazaCon("AP-CU45-07", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba)));
        rechazaCon("AP-CU45-07", () -> comoServicio(() -> acciones().respuestaPreparada(oficio, aprueba)));
    }

    @Test
    @DisplayName(
            "Dada una respuesta vista · Cuando la reemplazan antes de aprobarla · Entonces AP-CU45-08, y quien la reemplazo no aprueba la suya")
    void seApruebaLoQueSeVio() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));
        String otra = "https://oficios.example/r/2";
        comoServicio(() -> acciones().prepararRespuesta(oficio, otra, HUELLA, prepara));
        rechazaCon("AP-CU45-08", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba)));

        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, aprueba));
        rechazaCon("AP-CU45-06", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba)));
        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, prepara));
        assertThat(estado()).isEqualTo("RESPONDIDO");
    }

    @Test
    @DisplayName(
            "Dado el mismo enlace con otro archivo · Cuando se aprueba con la huella de lo revisado · Entonces AP-CU45-08 y no sale")
    void cambiarElArchivoSeNota() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));

        rechazaCon(
                "AP-CU45-08", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, OTRA_HUELLA, aprueba)));

        assertThat(estado()).isEqualTo("EN_PROCESO");
        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba));
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.requerimiento_autoridad WHERE id = ? AND hash_respuesta = ?",
                        oficio,
                        HUELLA))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una respuesta aprobada · Cuando se quiere preparar o aprobar otra · Entonces AP-CU45-01")
    void loRespondidoNoSeReabre() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));
        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba));

        rechazaCon(
                "AP-CU45-01",
                () -> comoServicio(() -> acciones().prepararRespuesta(oficio, URL + "0", HUELLA, aprueba)));
        rechazaCon(
                "AP-CU45-01",
                () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL + "0", HUELLA, aprueba)));
        comoServicio(() -> {
            oficioCU.anotarBloqueo(oficio, null, aprueba);
            return null;
        });
        assertThat(estado())
                .as("anotar el bloqueo no reabre un oficio respondido")
                .isEqualTo("RESPONDIDO");
    }

    @Test
    @DisplayName(
            "Dado un oficio de antes de la regla, sin quien lo registro · Cuando se responde · Entonces tambien necesita dos personas")
    void elOficioViejoTambien() {
        dslFixtura.transaction(antes -> {
            antes.dsl().execute("SET LOCAL session_replication_role = replica");
            antes.dsl()
                    .execute(
                            "UPDATE cumplimiento.requerimiento_autoridad SET registrado_por = NULL, estado = 'EN_PROCESO' WHERE id = ?",
                            oficio);
        });

        rechazaCon("AP-CU45-07", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba)));
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));
        rechazaCon("AP-CU45-06", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, prepara)));
        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba));
        assertThat(estado()).isEqualTo("RESPONDIDO");
    }

    @Test
    @DisplayName("Dada una respuesta preparada · Cuando se la consulta · Entonces queda en la bitacora quien la abrio")
    void laLecturaDejaRastro() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));

        var vista = comoServicio(() -> acciones().respuestaPreparada(oficio, aprueba));

        assertThat(vista.respuestaUrl()).isEqualTo(URL);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM comun.bitacora_evento
                         WHERE entidad = 'requerimiento_autoridad' AND entidad_id = ? AND accion = 'ACCESO_DATOS' AND actor_usuario_id = ?
                        """,
                        oficio,
                        aprueba.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado el rol del servicio · Cuando escribe directo en la base salteando el caso de uso · Entonces R-UIF-15 lo rechaza")
    void laBaseTambienLoImpide() {
        String responde =
                "UPDATE cumplimiento.requerimiento_autoridad SET estado = 'RESPONDIDO', respondido_en = now(), respondido_por = ? WHERE id = ?";
        rechazaLaBase(prepara, responde, prepara.usuarioId(), oficio);
        // Sin responder no se archiva ni se corre el plazo: las dos cosas apagarian la alarma.
        rechazaLaBase(
                prepara, "UPDATE cumplimiento.requerimiento_autoridad SET estado = 'ARCHIVADO' WHERE id = ?", oficio);
        rechazaLaBase(
                prepara,
                "UPDATE cumplimiento.requerimiento_autoridad SET plazo_respuesta = plazo_respuesta + interval '30 days' WHERE id = ?",
                oficio);

        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));
        rechazaLaBase(prepara, responde, prepara.usuarioId(), oficio);
        // Firmar con el nombre de otra persona tampoco.
        rechazaLaBase(prepara, responde, aprueba.usuarioId(), oficio);
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET preparada_por = ?, respuesta_url = 'x' WHERE id = ?",
                prepara.usuarioId(),
                oficio);
        // Cambiar la respuesta en la misma escritura que la aprueba.
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET estado = 'RESPONDIDO', respuesta_url = 'x', respondido_en = now(), respondido_por = ? WHERE id = ?",
                aprueba.usuarioId(),
                oficio);
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET registrado_por = ? WHERE id = ?",
                aprueba.usuarioId(),
                oficio);

        // Cambiar solo la huella en la escritura que aprueba, o dejar una respuesta preparada sin huella.
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET estado = 'RESPONDIDO', hash_respuesta = ?, respondido_en = now(), respondido_por = ? WHERE id = ?",
                OTRA_HUELLA,
                aprueba.usuarioId(),
                oficio);
        rechazaLaBase(
                prepara, "UPDATE cumplimiento.requerimiento_autoridad SET hash_respuesta = NULL WHERE id = ?", oficio);
        rechazaLaBase(
                prepara,
                "UPDATE cumplimiento.requerimiento_autoridad SET hash_respuesta = 'no-es-una-huella' WHERE id = ?",
                oficio);

        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba));
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET hash_respuesta = ? WHERE id = ?",
                OTRA_HUELLA,
                oficio);
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET respondido_por = ?, respuesta_url = 'x' WHERE id = ?",
                aprueba.usuarioId(),
                oficio);
    }
}
