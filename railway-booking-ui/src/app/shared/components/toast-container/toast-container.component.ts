import { Component, inject } from '@angular/core';
import { ToastService } from '../../../core/services/toast.service';

@Component({
  selector: 'app-toast-container',
  template: `
    <div class="toast-stack no-print" aria-live="polite">
      @for (toast of toastService.toasts(); track toast.id) {
        <div class="toast-item" [class]="'toast-item toast-' + toast.type">
          <div class="toast-body">
            <strong>{{ toast.title }}</strong>
            <p>{{ toast.message }}</p>
          </div>
          <button
            type="button"
            class="toast-close"
            (click)="toastService.dismiss(toast.id)"
            aria-label="Dismiss notification"
          >
            &times;
          </button>
        </div>
      }
    </div>
  `,
  styles: [
    `
      .toast-stack {
        position: fixed;
        top: 72px;
        right: 20px;
        z-index: 2000;
        display: flex;
        flex-direction: column;
        gap: 10px;
        max-width: 360px;
        width: calc(100vw - 40px);
      }

      .toast-item {
        display: flex;
        align-items: flex-start;
        justify-content: space-between;
        gap: 12px;
        padding: 12px 14px;
        border-radius: 10px;
        background: var(--bg-surface-solid);
        border: 1px solid var(--border-subtle);
        box-shadow: var(--shadow-md);
        border-left: 4px solid var(--rail-blue);
        animation: slideIn 0.18s ease;
      }

      .toast-success {
        border-left-color: var(--rail-emerald);
      }
      .toast-error {
        border-left-color: var(--rail-rose);
      }
      .toast-warning {
        border-left-color: var(--rail-amber);
      }
      .toast-info {
        border-left-color: var(--rail-blue);
      }

      .toast-body strong {
        display: block;
        font-size: 0.86rem;
        color: var(--text-primary);
        margin-bottom: 2px;
      }

      .toast-body p {
        margin: 0;
        font-size: 0.81rem;
        color: var(--text-secondary);
        line-height: 1.4;
      }

      .toast-close {
        background: transparent;
        border: none;
        color: var(--text-muted);
        font-size: 1.15rem;
        line-height: 1;
        cursor: pointer;
        padding: 0 2px;
      }

      @keyframes slideIn {
        from {
          opacity: 0;
          transform: translateX(18px);
        }
        to {
          opacity: 1;
          transform: translateX(0);
        }
      }
    `,
  ],
})
export class ToastContainerComponent {
  readonly toastService = inject(ToastService);
}
