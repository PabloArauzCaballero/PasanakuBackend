package bo.aportaya.publicidad.enlaces.dominio;

/** Una fila del listado de paginas: sin sus versiones, solo si hay una esperando. */
public record FilaDePagina(PaginaDeEnlaces pagina, boolean porAprobar) {}
