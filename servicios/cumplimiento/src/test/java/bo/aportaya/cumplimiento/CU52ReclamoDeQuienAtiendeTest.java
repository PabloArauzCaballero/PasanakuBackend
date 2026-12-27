package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaRespuesta;
import bo.aportaya.cumplimiento.aplicacion.CU53ElevarReclamo.EntradaInstancia;
import bo.aportaya.cumplimiento.aplicacion.CU53ElevarReclamo.EntradaResolucion;
import bo.aportaya.cumplimiento.infraestructura.ReclamoRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-52 y CU-53 · quien atiende reclamos no responde ni resuelve el suyo. Datos SINTETICOS. */
class CU52ReclamoDeQuienAtiendeTest extends BaseDeCumplimiento {

    private UUID quienReclama;
    private ContextoSesion suSesion;
    private UUID reclamo;

    @BeforeEach
    void escenario() {
        quienReclama = fixtura.usuario();
        String punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
        suSesion = ContextoSesion.de(
                quienReclama, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        reclamo = transaccion
                .execute(t -> reclamoCU.ingresar(
                        new EntradaReclamo(
                                quienReclama, punto, "SERVICIO", "REPUTACION", null, "Texto sintetico.", "APP"),
                        suSesion))
                .reclamoId();
    }

    private void responder(ContextoSesion quien) {
        transaccion.execute(t -> respuestaCU.responder(
                new EntradaRespuesta(reclamo, "DESFAVORABLE", "Se reviso el caso.", null), quien));
    }

    private static String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    private int enEstado(String tabla, UUID id, String estado) {
        return contar("SELECT count(*)::int FROM cumplimiento." + tabla + " WHERE id = ? AND estado = ?", id, estado);
    }

    @Test
    @DisplayName("responder el propio se rechaza con AP-CU52-16 y el reclamo sigue abierto; otra persona si puede")
    void noRespondeElPropio() {
        assertThatThrownBy(() -> responder(suSesion))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU52-16"));
        assertThat(enEstado("reclamo_cliente", reclamo, "INGRESADO")).isEqualTo(1);

        responder(quienAtiende());
        assertThat(enEstado("reclamo_cliente", reclamo, "CERRADO")).isEqualTo(1);
    }

    @Test
    @DisplayName("la condicion esta en la escritura: cerrar el propio no toca ninguna fila")
    void laEscrituraNoCierraElPropio() {
        boolean cerrado = transaccion.execute(t -> new ReclamoRepositorio()
                .cerrar(dslFixtura, reclamo, "DESFAVORABLE", "x", null, quienReclama, OffsetDateTime.now()));

        assertThat(cerrado).isFalse();
        assertThat(enEstado("reclamo_cliente", reclamo, "INGRESADO")).isEqualTo(1);
    }

    @Test
    @DisplayName("resolver la instancia del propio se rechaza con AP-CU53-04; otra persona si puede")
    void noResuelveElPropio() {
        responder(quienAtiende());
        UUID instancia = transaccion
                .execute(t -> instanciaCU.elevar(new EntradaInstancia(reclamo, "REGULADOR", "EXP-P-1", true), suSesion))
                .instanciaId();
        var resolucion = new EntradaResolucion(instancia, "Se confirma lo actuado", null, null);

        assertThatThrownBy(() -> transaccion.execute(t -> instanciaCU.resolver(resolucion, suSesion)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU53-04"));
        assertThat(enEstado("instancia_reclamo", instancia, "PRESENTADA")).isEqualTo(1);

        transaccion.execute(t -> instanciaCU.resolver(resolucion, quienAtiende()));
        assertThat(enEstado("instancia_reclamo", instancia, "RESUELTA")).isEqualTo(1);
    }
}
