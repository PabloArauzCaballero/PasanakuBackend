export function guardiaDeEvidencia(
  metodo: string,
  ruta: string,
  cuerpo: unknown,
): { estado: number; cuerpo: Record<string, string> } | null
