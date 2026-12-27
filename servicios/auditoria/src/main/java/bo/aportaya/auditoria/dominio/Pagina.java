package bo.aportaya.auditoria.dominio;

import java.util.List;

/** Una pagina de un listado, con cuantos hay en total. */
public record Pagina<T>(List<T> items, int total) {}
