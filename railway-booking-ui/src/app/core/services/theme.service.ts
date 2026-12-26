import { Injectable, computed, effect, signal } from '@angular/core';

export type ThemeMode = 'light' | 'dark';

const THEME_STORAGE_KEY = 'snire_theme';

@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly themeState = signal<ThemeMode>(this.restoreTheme());

  readonly theme = this.themeState.asReadonly();
  readonly isDark = computed(() => this.themeState() === 'dark');

  constructor() {
    this.applyThemeToDom(this.themeState());
    effect(() => {
      const mode = this.themeState();
      this.applyThemeToDom(mode);
      try {
        localStorage.setItem(THEME_STORAGE_KEY, mode);
      } catch {
        // Ignore storage restrictions
      }
    });
  }

  private applyThemeToDom(mode: ThemeMode): void {
    if (typeof document === 'undefined') return;
    document.documentElement.setAttribute('data-theme', mode);
    document.documentElement.style.colorScheme = mode;
    if (document.body) {
      document.body.setAttribute('data-theme', mode);
    }
  }

  toggleTheme(): void {
    this.themeState.update((current) => (current === 'dark' ? 'light' : 'dark'));
  }

  setTheme(mode: ThemeMode): void {
    this.themeState.set(mode);
  }

  private restoreTheme(): ThemeMode {
    try {
      const saved = localStorage.getItem(THEME_STORAGE_KEY);
      if (saved === 'dark' || saved === 'light') {
        return saved;
      }
    } catch {
      // Ignore storage restrictions
    }
    return 'light';
  }
}
