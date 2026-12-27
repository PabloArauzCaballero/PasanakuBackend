package bo.aportaya.publicidad.enlaces.dominio;

import java.util.List;
import java.util.UUID;

/** Lo que ve el publico de una pagina, y de cual es para contarlo. */
public record PaginaPublicada(UUID paginaId, List<Bloque> bloques) {}
