import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { UserRole } from '../../core/models/aegis.models';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss',
})
export class LoginComponent {
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);

  readonly mode = signal<'login' | 'register'>('login');
  readonly loading = signal(false);
  readonly errorMessage = signal<string | null>(null);

  fullName = '';
  email = '';
  password = '';
  role: UserRole = 'COMMANDER';

  setMode(next: 'login' | 'register'): void {
    this.mode.set(next);
    this.errorMessage.set(null);
  }

  onSubmit(): void {
    this.errorMessage.set(null);
    this.loading.set(true);

    const request$ =
      this.mode() === 'login'
        ? this.authService.login({ email: this.email.trim(), password: this.password })
        : this.authService.register({
            fullName: this.fullName.trim(),
            email: this.email.trim(),
            password: this.password,
            role: this.role,
          });

    request$.subscribe({
      next: () => {
        this.loading.set(false);
        this.router.navigateByUrl('/dashboard');
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(
          err?.error?.error || 'Errore di connessione al Gateway (verifica che sia attivo su porta 8080)'
        );
      },
    });
  }
}