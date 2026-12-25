package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.dominio.ObligacionAPagar;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-39 · el LISTADO de las obligaciones abiertas de quien paga (paginado por cursor), con el ROL REAL de la base ({@code svc_aportes}): cada conexion
 * de este caso de uso hace {@code SET ROLE svc_aportes}, como en produccion (el resto de la suite conecta como dueno).
 *
 * <p>La pertenencia participante -> usuario es de {@code grupos}: aca la contesta un DOBLE declarado de
 * {@link HechosDeGrupos} (regla 65), ejercitado en sus tres niveles: es del usuario, no es del usuario, y
 * {@code grupos} no contesta (falla cerrado con AP-CU21-07). Pendiente de verificar contra {@code grupos} real.
 */
class CU21ObligacionesAbiertasDelParticipanteTest extends BaseDeObligacionesDelParticipante {

    @Test
    @DisplayName("rls: las abiertas de la participacion propia, la que vence primero adelante, sin las pagadas ni"
            + " las anuladas (B-39)")
    void abiertasOrdenadas() {
        Caso c = caso();
        UUID vencida = otra(c, "VENCIDO", -3);
        UUID tardia = otra(c, "PROGRAMADO", 40);
        otra(c, "PAGADO", 5);
        otra(c, "ANULADO", 6);

        var pagina = consulta.abiertas(
                        c.primera().participanteId(), 20, Optional.empty(), Optional.empty(), como(c.usuario()))
                .orElseThrow();

        assertThat(pagina.items())
                .extracting(ObligacionAPagar::id)
                .containsExactly(vencida, c.primera().id(), tardia);
        assertThat(pagina.proximoDespuesDe()).isEmpty();
        assertThat(pagina.items())
                .allSatisfy(o -> assertThat(o.pendiente().monto()).isPositive());
    }

    @Test
    @DisplayName("rls: paginacion por cursor (vencimiento, id): dos paginas de 2 y 1 sin repetir ni saltear (B-39)")
    void paginacion() {
        Caso c = caso();
        otra(c, "PENDIENTE", 20);
        otra(c, "PENDIENTE", 30);
        ContextoSesion suyo = como(c.usuario());

        var primera = consulta.abiertas(c.primera().participanteId(), 2, Optional.empty(), Optional.empty(), suyo)
                .orElseThrow();
        var segunda = consulta.abiertas(
                        c.primera().participanteId(), 2, primera.proximoDespuesDe(), primera.proximoDespuesDeId(), suyo)
                .orElseThrow();

        assertThat(primera.items()).hasSize(2);
        assertThat(primera.proximoDespuesDeId()).contains(primera.items().get(1).id());
        assertThat(segunda.items()).hasSize(1);
        assertThat(segunda.proximoDespuesDe()).isEmpty();
        List<UUID> todas = new java.util.ArrayList<>(
                primera.items().stream().map(ObligacionAPagar::id).toList());
        todas.addAll(segunda.items().stream().map(ObligacionAPagar::id).toList());
        assertThat(todas).doesNotHaveDuplicates().hasSize(3);
    }

    @Test
    @DisplayName(
            "rechaza listar las obligaciones de la participacion de otra persona: vacio, la web contesta 404 (B-39)")
    void noListaLaAjena() {
        Caso c = caso();
        UUID otraPersona = fixtura.usuario();

        assertThat(consulta.abiertas(
                        c.primera().participanteId(), 20, Optional.empty(), Optional.empty(), como(otraPersona)))
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza listar una participacion inexistente con la misma respuesta que una ajena: vacio, 404"
            + " (REV1-R3-02, falla cerrado)")
    void rechazaListarLaInexistente() {
        caso();
        UUID cualquiera = fixtura.usuario();

        assertThat(consulta.abiertas(UUID.randomUUID(), 20, Optional.empty(), Optional.empty(), como(cualquiera)))
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza listar una participacion ajena SIN obligaciones: vacio, 404; antes respondia 200 con lista"
            + " vacia y servia de oraculo de existencia (REV1-R3-02)")
    void rechazaListarLaAjenaSinObligaciones() {
        UUID dueno = fixtura.usuario();
        UUID participacionSinObligaciones = UUID.randomUUID();
        grupos.duenoDe.put(participacionSinObligaciones, dueno);
        UUID otraPersona = fixtura.usuario();

        assertThat(consulta.abiertas(
                        participacionSinObligaciones, 20, Optional.empty(), Optional.empty(), como(otraPersona)))
                .isEmpty();
        // sin un periodo del cual preguntar no hay prueba de titularidad: ni el propio dueno la obtiene (declarado)
        assertThat(consulta.abiertas(participacionSinObligaciones, 20, Optional.empty(), Optional.empty(), como(dueno)))
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza listar una participacion ajena CON obligaciones abiertas: vacio, 404 (REV1-R3-02)")
    void rechazaListarLaAjenaConObligaciones() {
        Caso c = caso();
        otra(c, "PENDIENTE", 20);
        UUID otraPersona = fixtura.usuario();

        assertThat(consulta.abiertas(
                        c.primera().participanteId(), 20, Optional.empty(), Optional.empty(), como(otraPersona)))
                .isEmpty();
        assertThat(consulta.abiertas(
                        c.primera().participanteId(), 20, Optional.empty(), Optional.empty(), como(c.usuario())))
                .hasValueSatisfying(pagina -> assertThat(pagina.items()).hasSize(2));
    }
}
