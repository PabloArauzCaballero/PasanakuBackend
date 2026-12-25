package bo.aportaya.publicidad.dominio.anuncios;

import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import java.util.UUID;

/** Un publico con el nombre que lee la persona. */
public record PublicoElegible(PublicoDeAnuncio publico, UUID segmentoId, String nombre) {}
