import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { extractApiError } from '../../../core/utils/error-message.util';
import { User } from '../../../models/user.model';
import { UserApiService } from '../../../services/user-api.service';

type RoleFilter = 'ALL' | 'ADMIN' | 'USER';

@Component({
  selector: 'app-user-directory',
  imports: [FormsModule],
  templateUrl: './user-directory.component.html',
  styleUrl: './user-directory.component.css',
})
export class UserDirectoryComponent implements OnInit {
  private readonly userApi = inject(UserApiService);

  readonly users = signal<User[]>([]);
  readonly loading = signal(true);
  readonly errorMessage = signal('');
  readonly searchInput = signal('');
  readonly roleFilter = signal<RoleFilter>('ALL');

  readonly filteredUsers = computed(() => {
    const role = this.roleFilter();
    const query = this.searchInput().trim().toLowerCase();
    return this.users().filter((u) => {
      const userRole = (u.role || 'USER').toUpperCase();
      const matchesRole =
        role === 'ALL' || (role === 'ADMIN' ? userRole.includes('ADMIN') : !userRole.includes('ADMIN'));
      if (!matchesRole) {
        return false;
      }
      if (!query) {
        return true;
      }
      return (
        u.userName.toLowerCase().includes(query) ||
        u.email.toLowerCase().includes(query) ||
        String(u.id || '').includes(query)
      );
    });
  });

  ngOnInit(): void {
    this.loadAllUsers();
  }

  loadAllUsers(): void {
    this.loading.set(true);
    this.errorMessage.set('');
    this.searchInput.set('');
    this.roleFilter.set('ALL');

    this.userApi.getAllUsers().subscribe({
      next: (list) => {
        this.users.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }

  findUser(): void {
    const query = this.searchInput().trim();
    if (!query) {
      this.loadAllUsers();
      return;
    }

    this.loading.set(true);
    this.errorMessage.set('');

    this.userApi.findUser(query).subscribe({
      next: (found) => {
        this.loading.set(false);
        this.users.set(found ? [found] : []);
      },
      error: (err) => {
        this.loading.set(false);
        this.users.set([]);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }

  setRoleFilter(role: RoleFilter): void {
    this.roleFilter.set(role);
  }
}
