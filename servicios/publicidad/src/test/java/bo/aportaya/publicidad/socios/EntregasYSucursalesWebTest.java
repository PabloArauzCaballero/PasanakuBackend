package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU162ReclamoDeEntrega;
import bo.aportaya.publicidad.aplicacion.ImagenesDeLaTienda;
import bo.aportaya.publicidad.aplicacion.ImagenesDeLaTienda.Imagen;
import bo.aportaya.publicidad.dominio.HorarioDeAtencion;
import bo.aportaya.publicidad.dominio.Sucursal;
import bo.aportaya.publicidad.socios.aplicacion.CU168Sucursales;
import bo.aportaya.publicidad.socios.aplicacion.EntregasDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.FotosDelProducto;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.FotoDelProducto;
import bo.aportaya.publicidad.socios.dominio.VentaDelSocio;
import bo.aportaya.publicidad.web.SociosController;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-167, CU-168 y CU-147 6 · el contrato HTTP del portal (3.0.0) y su matriz negativa. Casos de uso DOBLES. */
@PruebaWeb(SociosController.class)
class EntregasYSucursalesWebTest {

    private static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000a1");
    private static final UUID ID = UUID.fromString("5a000000-0000-4000-8000-0000000000a2");
    private static final UUID FOTO = UUID.fromString("5a000000-0000-4000-8000-0000000000a3");
    private static final String CLAVE = "5a000000-0000-4000-8000-0000000000a4";
    private static final String RAIZ = "/socios/" + SOCIO;
    private static final String ENTREGA = RAIZ + "/ventas/" + ID + "/entrega";
    private static final String FOTOS = RAIZ + "/productos/" + ID + "/fotos";
    private static final String DATOS =
            "\"nombre\":\"Centro\",\"direccion\":\"Calle de prueba 1\",\"ciudad\":\"La Paz\",\"latitud\":\"-16.4955\",\"longitud\":\"-68.1336\",\"horario\":[{\"dia\":1,\"abre\":\"08:30\",\"cierra\":\"12:30\"}]";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EntregasDelSocio entregas;

    @MockitoBean
    private CU168Sucursales cu168;

    @MockitoBean
    private CU162ReclamoDeEntrega reclamos;

    @MockitoBean
    private FotosDelProducto fotos;

    @MockitoBean
    private ImagenesDeLaTienda imagenes;

    private static RequestPostProcessor portal() {
        return Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO");
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName(
            "entrega: 200 con la venta PAGADA; incorrecto 422 con los intentos que quedan; ATENCION 403; ajena 404")
    void entrega() throws Exception {
        var venta = new VentaDelSocio(
                ID,
                FOTO,
                "Taza",
                new BigDecimal("100.00"),
                "BOB",
                "PAGADA",
                OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC),
                null,
                null,
                null,
                null);
        when(entregas.confirmar(eq(SOCIO), eq(ID), eq("1234 5678"), eq(CLAVE), any()))
                .thenReturn(venta)
                .thenThrow(new ErrorDeNegocio(CodigoError.de(167, 2), "No coincide.", Map.of("intentosRestantes", 4)))
                .thenThrow(ErrorDeSocio.rolInsuficiente("AP-CU167-06"))
                .thenThrow(ErrorDeSocio.noEncontrado());
        String cuerpo = "{\"codigo\":\"1234 5678\"}";
        mvc.perform(json(post(ENTREGA), cuerpo).with(portal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PAGADA"))
                .andExpect(jsonPath("$.comprador").value("Cliente de AportaYa"));
        mvc.perform(json(post(ENTREGA), cuerpo).with(portal()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU167-02"))
                .andExpect(jsonPath("$.detalle.intentosRestantes").value(4));
        mvc.perform(json(post(ENTREGA), cuerpo).with(portal()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU167-06"));
        mvc.perform(json(post(ENTREGA), cuerpo).with(portal())).andExpect(status().isNotFound());
        for (String malo : List.of("{}", "{\"codigo\":\"1\"}", "{\"codigo\":\"12345678\",\"otro\":1}")) {
            mvc.perform(json(post(ENTREGA), malo).with(portal())).andExpect(status().isBadRequest());
        }
        mvc.perform(post(ENTREGA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo)
                        .with(portal()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("reclamo de entrega: 200; venta ajena 404; sin sesión 401; participante y operador 403")
    void reclamoDeEntrega() throws Exception {
        var abierto = new CU162ReclamoDeEntrega.Abierto(
                FOTO, ID, OffsetDateTime.of(2026, 12, 30, 23, 59, 59, 0, ZoneOffset.UTC));
        when(reclamos.reclamar(eq(SOCIO), eq(ID), any(), any()))
                .thenReturn(abierto)
                .thenThrow(ErrorDeSocio.noEncontrado());
        String cuerpo = "{\"motivo\":\"Entregado y sin código.\"}";
        mvc.perform(json(post("/socios/" + SOCIO + "/ventas/" + ID + "/reclamo-de-entrega"), cuerpo)
                        .with(portal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reclamoId").value(FOTO.toString()));
        mvc.perform(json(post("/socios/" + SOCIO + "/ventas/" + ID + "/reclamo-de-entrega"), cuerpo)
                        .with(portal()))
                .andExpect(status().isNotFound());
        mvc.perform(json(post("/socios/" + SOCIO + "/ventas/" + ID + "/reclamo-de-entrega"), cuerpo))
                .andExpect(status().isUnauthorized());
        mvc.perform(json(post("/socios/" + SOCIO + "/ventas/" + ID + "/reclamo-de-entrega"), cuerpo)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/socios/" + SOCIO + "/ventas/" + ID + "/reclamo-de-entrega"), "{\"motivo\":\"corto\"}")
                        .with(portal()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("sucursales: 201 al crear, 200 al editar; coordenadas u horas fuera de formato 400")
    void sucursales() throws Exception {
        var s = new Sucursal(
                ID,
                SOCIO,
                "Centro",
                "Calle de prueba 1",
                "La Paz",
                null,
                new BigDecimal("-16.495500"),
                new BigDecimal("-68.133600"),
                new HorarioDeAtencion(List.of(new HorarioDeAtencion.Tramo(1, "08:30", "12:30"))),
                true);
        when(cu168.crear(eq(SOCIO), any(), eq(CLAVE), any())).thenReturn(s);
        when(cu168.editar(eq(SOCIO), eq(ID), any(), eq(false), any())).thenReturn(s);
        when(cu168.delPortal(eq(SOCIO), any())).thenReturn(List.of(s));
        String ruta = RAIZ + "/sucursales";
        mvc.perform(json(post(ruta), "{" + DATOS + "}").with(portal()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.latitud").value("-16.495500"))
                .andExpect(jsonPath("$.estado").value("ACTIVA"))
                .andExpect(jsonPath("$.horario[0].abre").value("08:30"));
        mvc.perform(json(put(ruta + "/" + ID), "{" + DATOS + ",\"estado\":\"INACTIVA\"}")
                        .with(portal()))
                .andExpect(status().isOk());
        mvc.perform(get(ruta).with(portal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].sucursalId").value(ID.toString()));
        for (String malo : List.of(
                DATOS.replace("-16.4955", "-91"),
                DATOS.replace("-68.1336", "181"),
                DATOS.replace("08:30", "8:30"),
                DATOS.replace("\"dia\":1", "\"dia\":8"),
                DATOS + ",\"socioId\":\"" + ID + "\"")) {
            mvc.perform(json(post(ruta), "{" + malo + "}").with(portal())).andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("fotos: listar, sumar, ordenar, quitar y ver; el archivo no se guarda en cachés")
    void lasFotos() throws Exception {
        var foto = new FotoDelProducto(FOTO, false, "socios/x/productos/y", "De costado", "PENDIENTE", null);
        when(fotos.listar(eq(SOCIO), eq(ID), any(), anyBoolean())).thenReturn(List.of(foto));
        when(fotos.agregar(eq(SOCIO), eq(ID), any(), eq("De costado"), eq(CLAVE), any(), anyBoolean()))
                .thenReturn(List.of(foto));
        when(fotos.ordenar(eq(SOCIO), eq(ID), eq(List.of(FOTO)), any(), anyBoolean()))
                .thenReturn(List.of(foto));
        when(fotos.objeto(eq(SOCIO), eq(ID), eq(FOTO), any(), anyBoolean())).thenReturn("socios/x/productos/y");
        when(imagenes.leer("socios/x/productos/y")).thenReturn(Optional.of(new Imagen(new byte[] {1}, "image/png")));
        mvc.perform(get(FOTOS).with(portal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].estadoModeracion").value("EN_REVISION"))
                .andExpect(jsonPath("$.items[0].objeto").doesNotExist());
        mvc.perform(multipart(FOTOS)
                        .file(new MockMultipartFile("archivo", "a.png", "image/png", new byte[] {1}))
                        .param("textoAlternativo", " De costado ")
                        .header("Idempotency-Key", CLAVE)
                        .with(portal()))
                .andExpect(status().isCreated());
        mvc.perform(json(put(FOTOS + "/orden"), "{\"fotos\":[\"" + FOTO + "\"]}")
                        .with(portal()))
                .andExpect(status().isOk());
        mvc.perform(delete(FOTOS + "/" + FOTO).with(portal())).andExpect(status().isNoContent());
        mvc.perform(get(FOTOS + "/" + FOTO + "/contenido").with(portal()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    @DisplayName("matriz negativa: sin sesión 401, participante 403; el operador no entrega ni toca sucursales")
    void negativos() throws Exception {
        String editar = "{" + DATOS + ",\"estado\":\"ACTIVA\"}";
        List<Supplier<AbstractMockHttpServletRequestBuilder<?>>> soloPortal = List.of(
                () -> json(post("/socios/" + SOCIO + "/ventas/" + ID + "/entrega"), "{\"codigo\":\"12345678\"}"),
                () -> get("/socios/" + SOCIO + "/sucursales"),
                () -> json(post("/socios/" + SOCIO + "/sucursales"), "{" + DATOS + "}"),
                () -> json(put("/socios/" + SOCIO + "/sucursales/" + ID), editar));
        List<Supplier<AbstractMockHttpServletRequestBuilder<?>>> deFotos = List.of(
                () -> get("/socios/" + SOCIO + "/productos/" + ID + "/fotos"),
                () -> multipart("/socios/" + SOCIO + "/productos/" + ID + "/fotos")
                        .file(new MockMultipartFile("archivo", "a.png", "image/png", new byte[] {1}))
                        .header("Idempotency-Key", CLAVE),
                () -> json(
                        put("/socios/" + SOCIO + "/productos/" + ID + "/fotos/orden"),
                        "{\"fotos\":[\"" + FOTO + "\"]}"),
                () -> delete("/socios/" + SOCIO + "/productos/" + ID + "/fotos/" + FOTO),
                () -> get("/socios/" + SOCIO + "/productos/" + ID + "/fotos/" + FOTO + "/contenido"));
        for (var rutas : List.of(soloPortal, deFotos)) {
            for (var ruta : rutas) {
                mvc.perform(ruta.get()).andExpect(status().isUnauthorized());
                mvc.perform(ruta.get().with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                        .andExpect(status().isForbidden());
            }
        }
        for (var ruta : soloPortal) {
            mvc.perform(ruta.get().with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(entregas, cu168, fotos, imagenes);
    }
}
