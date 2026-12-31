package bo.aportaya.inversiones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.inversiones.aplicacion.VistaCorrida;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;

/** R-INV-11 · el contrato HTTP de correr un trabajo a mano: pedirlo, ver lo que espera, aprobarlo y rechazarlo. */
@PruebaWeb(InversionesController.class)
@Import({OperacionesDeLaInversion.class, AnalisisDeLaInversion.class})
class CorridasAManoWebTest extends BaseWebInversiones {

    private static VistaCorrida corrida(String operacion, String parametro, String estado) {
        return new VistaCorrida(
                POSICION,
                operacion,
                CLAVE,
                "API",
                estado,
                Map.of(),
                null,
                OffsetDateTime.of(2026, 10, 12, 4, 30, 0, 0, ZoneOffset.UTC),
                null,
                parametro,
                ORDEN);
    }

    private org.springframework.test.web.servlet.ResultActions pedir(String ruta, String cuerpo, String... quien)
            throws Exception {
        return mvc.perform(post(ruta)
                .with(Sesiones.como(quien[0], quien[1]))
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Test
    @DisplayName(
            "CU-123 · pedir el devengo exige INVERSIONES_PROCESAR y una fecha del contrato: 202, y la corrida espera")
    void devengo() throws Exception {
        when(aMano.pedirDevengo(any(), any(), any(), any())).thenReturn(corrida("DEVENGAR", "2026-10-12", "PEDIDA"));

        pedir(
                        "/inversiones/devengos",
                        "{\"fecha\":\"2026-10-12\",\"motivo\":\"El reloj no corrio\"}",
                        "OPERACIONES",
                        "INVERSIONES_PROCESAR")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.estado").value("PEDIDA"))
                .andExpect(jsonPath("$.parametro").value("2026-10-12"));
        // La clave que el contrato exige llega a la reserva de la corrida.
        verify(aMano).pedirDevengo(eq(LocalDate.of(2026, 10, 12)), eq("El reloj no corrio"), eq(CLAVE), any());
        pedir("/inversiones/devengos", "{\"fecha\":\"hoy\"}", "OPERACIONES", "INVERSIONES_PROCESAR")
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("CU-122 · pedir el reintento exige INVERSIONES_PROCESAR, la clave y un limite del contrato: 202")
    void reintento() throws Exception {
        String ruta = "/inversiones/instrucciones/reintento";
        when(aMano.pedirReintento(eq(50), any(), any(), any()))
                .thenReturn(corrida("REINTENTAR_INSTRUCCIONES", "50", "PEDIDA"));

        pedir(ruta, "{\"limite\":50,\"motivo\":\"El reloj no corrio\"}", "OPERACIONES", "INVERSIONES_PROCESAR")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.operacion").value("REINTENTAR_INSTRUCCIONES"));
        verify(aMano).pedirReintento(eq(50), eq("El reloj no corrio"), eq(CLAVE), any());

        pedir(ruta, "{}", "PARTICIPANTE", "BILLETERA_OPERAR").andExpect(status().isForbidden());
        pedir(ruta, "{\"limite\":0,\"motivo\":\"El reloj no corrio\"}", "OPERACIONES", "INVERSIONES_PROCESAR")
                .andExpect(status().isBadRequest());
        mvc.perform(post(ruta)
                        .with(Sesiones.como("OPERACIONES", "INVERSIONES_PROCESAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "CU-123 · aprobar una corrida: 200 con el permiso; quien la pidio recibe 422 AP-CU123-05; los demas, 403")
    void aprobar() throws Exception {
        String ruta = "/inversiones/corridas/" + POSICION + "/aprobacion";
        when(aMano.aprobar(eq(POSICION), any()))
                .thenReturn(corrida("DEVENGAR", "2026-10-12", "OK"))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(123, 5), "La tiene que aprobar otra persona."));

        pedir(ruta, "", "OPERACIONES", "INVERSIONES_PROCESAR")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("OK"));
        pedir(ruta, "", "OPERACIONES", "INVERSIONES_PROCESAR")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU123-05"));
        pedir(ruta, "", "OPERACIONES", "INVERSIONES_SINCRONIZAR").andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("CU-123 · una clave repetida con otro contenido sale como 422 con su codigo del contrato")
    void claveConOtroContenido() throws Exception {
        when(aMano.pedirDevengo(any(), any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(123, 3), "clave usada con otro contenido"));

        mvc.perform(post("/inversiones/devengos")
                        .with(Sesiones.como("OPERACIONES", "INVERSIONES_PROCESAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fecha\":\"2026-10-12\",\"motivo\":\"El reloj no corrio\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU123-03"));
    }

    @Test
    @DisplayName("CU-123 · pedir a mano sin decir por que es 400 y no deja nada pedido")
    void sinMotivo() throws Exception {
        pedir("/inversiones/devengos", "{\"fecha\":\"2026-10-12\"}", "OPERACIONES", "INVERSIONES_PROCESAR")
                .andExpect(status().isBadRequest());
        pedir("/inversiones/instrucciones/reintento", "{\"limite\":50}", "OPERACIONES", "INVERSIONES_PROCESAR")
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(aMano);
    }

    @Test
    @DisplayName("CU-123 · rechazar exige INVERSIONES_PROCESAR y un motivo")
    void rechazar() throws Exception {
        String ruta = "/inversiones/corridas/" + POSICION + "/rechazo";
        when(aMano.rechazar(eq(POSICION), any(), any())).thenReturn(corrida("DEVENGAR", "2026-10-12", "RECHAZADA"));

        pedir(ruta, "{\"motivo\":\"No corresponde ese dia\"}", "OPERACIONES", "INVERSIONES_PROCESAR")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"));
        pedir(ruta, "{\"motivo\":\"no\"}", "OPERACIONES", "INVERSIONES_PROCESAR")
                .andExpect(status().isBadRequest());
        pedir(ruta, "{\"motivo\":\"No corresponde ese dia\"}", "OPERACIONES", "INVERSIONES_SINCRONIZAR")
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("CU-123 · lo que espera lo ve quien lo puede aprobar, con su alcance y por que no puede decidirlo")
    void loQueEspera() throws Exception {
        String ruta = "/inversiones/corridas/pendientes";
        var cuando = OffsetDateTime.of(2026, 10, 12, 4, 30, 0, 0, ZoneOffset.UTC);
        var fila = new VistaCorrida(
                POSICION,
                "DEVENGAR",
                CLAVE,
                "API",
                "PEDIDA",
                Map.of(),
                null,
                cuando,
                null,
                "2026-10-12",
                Sesiones.USUARIO);
        when(aMano.pendientes(any(), any(), org.mockito.ArgumentMatchers.anyInt(), any()))
                .thenReturn(List.of(new bo.aportaya.inversiones.aplicacion.CorridasDeDosPersonas.Pendiente(
                        fila, "El reloj no corrio", 7)));

        mvc.perform(get(ruta).with(Sesiones.como("OPERACIONES", "INVERSIONES_PROCESAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].alcance").value(7))
                .andExpect(jsonPath("$.items[0].fecha").value("2026-10-12"))
                .andExpect(jsonPath("$.items[0].impedimento").value("LA_PEDISTE"))
                .andExpect(jsonPath("$.proximoDespuesDeId").doesNotExist());
        mvc.perform(get(ruta)
                        .param("despuesDeId", POSICION.toString())
                        .with(Sesiones.como("OPERACIONES", "INVERSIONES_PROCESAR")))
                .andExpect(status().isBadRequest());
        mvc.perform(get(ruta).with(Sesiones.como("OPERACIONES", "INVERSIONES_SINCRONIZAR")))
                .andExpect(status().isForbidden());
    }
}
