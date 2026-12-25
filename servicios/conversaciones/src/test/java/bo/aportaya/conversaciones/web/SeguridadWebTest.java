package bo.aportaya.conversaciones.web;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SabanaDeSeguridadWeb;

/**
 * Todas las rutas de conversaciones, barridas de una vez (ADR-043).
 *
 * <p>Sin controladores declarados: el corte carga todos los del servicio, y una ruta nueva de cualquier lote de la
 * Ola 3 entra a la sabana el dia que se escribe. Cuando un lote agregue casos de uso, los dobla aca con
 * {@code @MockitoBean}: lo que se prueba es la guardia (401/403 antes de llegar al caso de uso).
 */
@PruebaWeb
class SeguridadWebTest extends SabanaDeSeguridadWeb {}
