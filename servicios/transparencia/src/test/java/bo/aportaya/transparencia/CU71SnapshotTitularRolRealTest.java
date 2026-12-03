package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.transparencia.infraestructura.SnapshotRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * ATQ-7 · la foto del puntaje ({@code snapshot_reputacion}) bajo la politica de fila, con el rol de produccion.
 *
 * <p>La tabla esta en {@code lectura_por_titular} (R-SEG-03, {@code docs/Restricciones.md}): el titular LEE su foto
 * —es lo que su certificado muestra— y no la escribe; otro participante no la ve. Antes estaba en «denegar por
 * omision» y el propio titular veia cero filas. Las demas pruebas corren como el dueño de la base, que ignora RLS.
 */
class CU71SnapshotTitularRolRealTest extends BaseDeTransparencia {

    private final SnapshotRepositorio snapshots = new SnapshotRepositorio();

    private UUID fotoDe(UUID titular) {
        return transaccion.execute(t -> snapshots.tomarSnapshot(
                dsl,
                titular,
                new BigDecimal("71.50"),
                "MEDIO",
                "{\"puntualidad\": \"0.90\"}",
                "AUDITORIA",
                OffsetDateTime.now(ZoneOffset.UTC)));
    }

    /** Una transaccion con el rol del servicio y una sesion de participante; se deshace al final. */
    private <T> T comoParticipante(UUID usuario, Supplier<T> cuerpo) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_transparencia");
            dsl.execute("SELECT set_config('app.rol', 'PARTICIPANTE', true)");
            dsl.execute("SELECT set_config('app.usuario_id', ?, true)", usuario.toString());
            T resultado = cuerpo.get();
            t.setRollbackOnly();
            return resultado;
        });
    }

    @Test
    @DisplayName(
            "rls: Dada una foto del puntaje de un participante · Cuando él la lee con el rol real · Entonces la ve, con"
                    + " puntaje y factores")
    void elTitularVeSuFoto() {
        UUID titular = fixtura.usuario();
        UUID foto = fotoDe(titular);

        Optional<Map<String, String>> visto = comoParticipante(
                titular,
                () -> snapshots.disponiblesDelTitular(
                        dsl,
                        foto,
                        // REV-6 R6-02: el repositorio recibe la SESION del titular, no un identificador suelto.
                        ContextoSesion.de(
                                titular,
                                "PARTICIPANTE",
                                new Traza(UUID.randomUUID().toString()))));

        assertThat(visto).isPresent();
        assertThat(visto.get()).containsEntry("puntualidad", "0.90");
    }

    @Test
    @DisplayName(
            "rls: Dada la foto de un participante · Cuando otro participante la busca con el rol real · Entonces no ve"
                    + " ninguna fila")
    void otroUsuarioNoLaVe() {
        UUID titular = fixtura.usuario();
        UUID otro = fixtura.usuario();
        UUID foto = fotoDe(titular);

        Integer filas = comoParticipante(otro, () -> (Integer)
                dsl.fetchValue("SELECT count(*)::int FROM transparencia.snapshot_reputacion WHERE id = ?", foto));

        assertThat(filas).isZero();
    }

    @Test
    @DisplayName("rls: El titular no puede fabricarse una foto: la escritura sigue siendo del sistema y de soporte")
    void elTitularNoEscribeSuFoto() {
        UUID titular = fixtura.usuario();

        String error;
        try {
            comoParticipante(titular, () -> fotoDeEnLaMismaTransaccion(titular));
            error = "";
        } catch (RuntimeException e) {
            error = raizDe(e);
        }

        assertThat(error).contains("row-level security policy for table \"snapshot_reputacion\"");
    }

    @Test
    @DisplayName(
            "rls: R9-04 · Dada una foto congelada · Cuando el sistema o soporte intentan retocarla con el rol real ·"
                    + " Entonces la base lo rechaza y la foto queda igual (append-only)")
    void nadieRetocaUnaFotoCongelada() {
        UUID titular = fixtura.usuario();
        UUID foto = fotoDe(titular);

        for (String rol : new String[] {"sistema", "BACKOFFICE"}) {
            String error;
            try {
                transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_transparencia");
                    dsl.execute("SELECT set_config('app.rol', ?, true)", rol);
                    dsl.execute("UPDATE transparencia.snapshot_reputacion SET puntaje = 999.00 WHERE id = ?", foto);
                    t.setRollbackOnly();
                    return null;
                });
                error = "";
            } catch (RuntimeException e) {
                error = raizDe(e);
            }
            assertThat(error).as(rol).contains("permission denied for table snapshot_reputacion");
        }
        assertThat(dsl.fetchValue("SELECT puntaje::text FROM transparencia.snapshot_reputacion WHERE id = ?", foto))
                .isEqualTo("71.50");
    }

    private UUID fotoDeEnLaMismaTransaccion(UUID titular) {
        return snapshots.tomarSnapshot(
                dsl, titular, new BigDecimal("99.00"), "ALTO", "{}", "AUDITORIA", OffsetDateTime.now(ZoneOffset.UTC));
    }
}
