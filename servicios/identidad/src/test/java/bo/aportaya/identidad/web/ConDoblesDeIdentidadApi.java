package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Los dobles que {@link IdentidadController} necesita para levantar y que una prueba de verificaciones
 * no ejercita: todo {@code /identidad/*} es una sola {@code IdentidadApi}, asi que el controlador carga
 * tambien el contacto en grupo y las rutas de CU-134 ({@link RutasDeParticipantes}).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.AvisarASuperusuarios.class,
            ConsultarContactoEnGrupo.class,
            CU134ConsultarParticipante.class,
            CU134GestionarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ExportarPadron.class,
            CU134LiberarEntrega.class,
            bo.aportaya.identidad.aplicacion.CU134ExplicarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ResolverApelacion.class,
            bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales.class,
            bo.aportaya.identidad.aplicacion.CU134AvisarMedida.class,
            bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales.class,
            bo.aportaya.identidad.aplicacion.ComprobarPermisoVigente.class
        })
@interface ConDoblesDeIdentidadApi {}
