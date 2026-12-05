package bo.aportaya.conversaciones.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/**
 * El esqueleto de la orquestadora de la Ola 3 (H3.S0.M6), operaciones del lote L1: cada una existe, exige su
 * permiso y, con sesion valida, responde 501 sin efecto. Las del lote L2 viven en EsqueletoDeTiempoRealWebTest. Cada lote reemplaza las filas de sus operaciones por las
 * pruebas de su caso de uso a medida que las implementa; ninguna fila se borra sin su reemplazo (regla 80.5.5).
 */
@PruebaWeb(ConversacionesController.class)
class EsqueletoWebTest {

    private static final String C = "/conversaciones/" + UUID.randomUUID();
    private static final String M = C + "/mensajes/" + UUID.randomUUID();
    private static final String S = "/conversaciones/socios/" + UUID.randomUUID();
    private static final String JSON_VACIO = "{}";

    @Autowired
    private MockMvc mvc;

    record Operacion(String id, HttpMethod metodo, String ruta, String cuerpo, String permiso) {
        @Override
        public String toString() {
            return id;
        }
    }

    /** Las que el lote L1 ya implemento: su prueba vive en el WebTest de su area (regla 80.5.5, sin borrar filas). */
    static final java.util.Set<String> IMPLEMENTADAS = java.util.Set.of(
            "iniciarConversacion",
            "listarMisConversaciones",
            "verConversacion",
            "enviarMensaje",
            "listarMensajes",
            "verAdjunto",
            "reaccionarAMensaje",
            "quitarReaccion",
            "listarBandejaDelSocio",
            "listarCarpetasDelSocio",
            "crearCarpeta",
            "editarCarpeta",
            "borrarCarpeta",
            "moverConversacionACarpeta",
            "bloquearConversacion",
            "desbloquearConversacion",
            "cambiarPreferenciasDeConversacion",
            "verPreferenciasDeChat",
            "cambiarPreferenciasDeChat",
            "borrarMensaje");

    static List<Operacion> pendientes() {
        return operaciones().stream()
                .filter(o -> !IMPLEMENTADAS.contains(o.id()))
                .toList();
    }

    static List<Operacion> operaciones() {
        String p = "PARTICIPANTE";
        String mod = "CONVERSACIONES_MODERAR";
        String idCliente = UUID.randomUUID().toString();
        return List.of(
                new Operacion(
                        "iniciarConversacion",
                        HttpMethod.POST,
                        "/conversaciones",
                        "{\"socioId\":\"" + UUID.randomUUID() + "\"}",
                        p),
                new Operacion("listarMisConversaciones", HttpMethod.GET, "/conversaciones", null, p),
                new Operacion("verConversacion", HttpMethod.GET, C, null, p),
                new Operacion(
                        "enviarMensaje",
                        HttpMethod.POST,
                        C + "/mensajes",
                        "{\"idCliente\":\"" + idCliente + "\",\"tipo\":\"TEXTO\",\"texto\":\"hola\"}",
                        p),
                new Operacion("listarMensajes", HttpMethod.GET, C + "/mensajes", null, p),
                new Operacion("verAdjunto", HttpMethod.GET, C + "/adjuntos/" + UUID.randomUUID(), null, p),
                new Operacion("reaccionarAMensaje", HttpMethod.PUT, M + "/reaccion", "{\"reaccion\":\"ME_GUSTA\"}", p),
                new Operacion("quitarReaccion", HttpMethod.DELETE, M + "/reaccion", null, p),
                new Operacion("borrarMensaje", HttpMethod.POST, M + "/borrado", "{\"alcance\":\"PARA_MI\"}", p),
                new Operacion("denunciarMensaje", HttpMethod.POST, M + "/denuncia", "{\"motivo\":\"SPAM\"}", p),
                new Operacion("moverConversacionACarpeta", HttpMethod.PUT, C + "/carpeta", JSON_VACIO, p),
                new Operacion("bloquearConversacion", HttpMethod.PUT, C + "/bloqueo", null, p),
                new Operacion("desbloquearConversacion", HttpMethod.DELETE, C + "/bloqueo", null, p),
                new Operacion(
                        "cambiarPreferenciasDeConversacion",
                        HttpMethod.PUT,
                        C + "/preferencias",
                        "{\"silencio\":\"OCHO_HORAS\"}",
                        p),
                new Operacion("verPreferenciasDeChat", HttpMethod.GET, "/conversaciones/preferencias", null, p),
                new Operacion(
                        "cambiarPreferenciasDeChat",
                        HttpMethod.PUT,
                        "/conversaciones/preferencias",
                        "{\"vistoDesactivadoGlobal\":true}",
                        p),
                new Operacion("listarBandejaDelSocio", HttpMethod.GET, S + "/bandeja", null, p),
                new Operacion("listarCarpetasDelSocio", HttpMethod.GET, S + "/carpetas", null, p),
                new Operacion(
                        "crearCarpeta", HttpMethod.POST, S + "/carpetas", "{\"nombre\":\"Pedidos\",\"orden\":0}", p),
                new Operacion(
                        "editarCarpeta", HttpMethod.PATCH, S + "/carpetas/" + UUID.randomUUID(), "{\"orden\":1}", p),
                new Operacion("borrarCarpeta", HttpMethod.DELETE, S + "/carpetas/" + UUID.randomUUID(), null, p),
                new Operacion("listarDenunciasDeMensajes", HttpMethod.GET, "/conversaciones/denuncias", null, mod),
                new Operacion(
                        "resolverDenunciaDeMensaje",
                        HttpMethod.POST,
                        "/conversaciones/denuncias/" + UUID.randomUUID() + "/resolucion",
                        "{\"decision\":\"IMPROCEDENTE\",\"motivo\":\"sin agravio\"}",
                        mod));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pendientes")
    @DisplayName("501: con su permiso, cada operacion del contrato 0.1.0 existe y todavia no tiene efecto")
    void cadaOperacionRespondeNoImplementada(Operacion op) throws Exception {
        var pedido = request(op.metodo(), op.ruta()).with(Sesiones.como(op.permiso(), op.permiso()));
        if (op.cuerpo() != null) {
            pedido.contentType(MediaType.APPLICATION_JSON).content(op.cuerpo());
        }
        mvc.perform(pedido).andExpect(status().isNotImplemented());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("operaciones")
    @DisplayName("401: sin sesion ninguna operacion llega a la ruta")
    void sinSesionNoHayRuta(Operacion op) throws Exception {
        var pedido = request(op.metodo(), op.ruta());
        if (op.cuerpo() != null) {
            pedido.contentType(MediaType.APPLICATION_JSON).content(op.cuerpo());
        }
        mvc.perform(pedido).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("401: subirAdjunto sin sesion no llega a la ruta")
    void subirAdjuntoSinSesion() throws Exception {
        var archivo = new MockMultipartFile("archivo", "foto.jpg", "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8});
        mvc.perform(multipart(C + "/adjuntos").file(archivo)).andExpect(status().isUnauthorized());
    }
}
