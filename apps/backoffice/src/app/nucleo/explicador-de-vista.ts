import { Injectable, inject, signal } from '@angular/core'
import { NavigationEnd, Router } from '@angular/router'
import { takeUntilDestroyed } from '@angular/core/rxjs-interop'
import { filter } from 'rxjs'

/**
 * La nota que cada pantalla fija sobre sí misma; se borra al navegar. Está en la primera carga: no importa los textos de las
 * explicaciones, que los resuelve quien los muestra ({@link ExplicadorDeVistaComponent}, la guía de procedimientos).
 */
@Injectable({ providedIn: 'root' })
export class ExplicadorDeVista {
  private readonly router = inject(Router)

  /** Nota manual fijada por una pantalla específica (opcional/retrocompatible). */
  readonly texto = signal<string | null>(null)

  constructor() {
    this.router.events
      .pipe(
        filter((e) => e instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => {
        this.texto.set(null)
      })
  }

  /** Fija una nota manual complementaria para la vista activa. */
  fijar(texto: string): void {
    this.texto.set(texto)
  }
}
