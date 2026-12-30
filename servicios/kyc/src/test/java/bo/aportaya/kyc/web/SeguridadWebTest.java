package bo.aportaya.kyc.web;

import bo.aportaya.kyc.aplicacion.BorradoresDelAlta;
import bo.aportaya.kyc.aplicacion.CU02RevisarExpediente;
import bo.aportaya.kyc.aplicacion.ControlDeHuellas;
import bo.aportaya.kyc.aplicacion.DocumentosDelAlta;
import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SabanaDeSeguridadWeb;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Todas las rutas de kyc, barridas de una vez.
 *
 * <p>Sin controladores declarados: el corte carga <b>todos</b> los del servicio, y por
 * eso un controlador nuevo entra a la sabana el dia que se escribe, sin que nadie tenga
 * que acordarse de agregarlo aca. Es la unica forma de que una matriz de seguridad no
 * envejezca.
 *
 * <p>Los casos de uso van doblados porque lo que se prueba es la guardia, no el caso:
 * la peticion tiene que morir en el {@code 401} o el {@code 403} <b>antes</b> de
 * llegar a ellos, y un doble que nunca se llama es la prueba de que asi fue.
 *
 * <p>H4.S3.M4: nace con las rutas que se mudaron de identidad (el portal de riesgo y el expediente) y las internas
 * {@code /kyc/...}.
 */
@ConDoblesDeUsuariosApi
@PruebaWeb(
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
@MockitoBean(
        types = {
            CU02RevisarExpediente.class,
            ControlDeHuellas.class,
            DocumentosDelAlta.class,
            BorradoresDelAlta.class,
            LecturasDelExpediente.class,
            bo.aportaya.kyc.aplicacion.CompararDocumento.class,
            bo.aportaya.kyc.aplicacion.CompararDocumentosDeListas.class
        })
class SeguridadWebTest extends SabanaDeSeguridadWeb {}
