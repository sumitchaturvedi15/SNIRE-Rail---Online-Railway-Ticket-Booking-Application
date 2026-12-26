import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { catchError, of } from 'rxjs';
import { ToastService } from '../../../core/services/toast.service';
import { extractApiError } from '../../../core/utils/error-message.util';
import {
  PHONE_PATTERN,
  adultDobValidator,
  formatLocalDate,
  optionalIdLast4Validator,
  optionalPlaceValidator,
  personNameValidator,
} from '../../../core/utils/validators.util';
import { SavedPassenger, User } from '../../../models/user.model';
import { AuthApiService } from '../../../services/auth-api.service';
import { UserApiService } from '../../../services/user-api.service';

@Component({
  selector: 'app-user-profile',
  imports: [DatePipe, ReactiveFormsModule],
  templateUrl: './user-profile.component.html',
  styleUrl: './user-profile.component.css',
})
export class UserProfileComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly toast = inject(ToastService);
  readonly auth = inject(AuthApiService);
  private readonly userApi = inject(UserApiService);

  readonly profile = signal<User | null>(null);
  readonly savedPassengers = signal<SavedPassenger[]>([]);
  readonly loading = signal(true);
  readonly editingProfile = signal(false);
  readonly savingProfile = signal(false);
  readonly savingPassenger = signal(false);
  readonly errorMessage = signal('');

  readonly maxAdultDob = this.computeOffsetDate(-18);
  readonly minAdultDob = this.computeOffsetDate(-120);

  readonly profileForm = this.fb.nonNullable.group({
    firstName: ['', [Validators.required, personNameValidator(2, 40)]],
    lastName: ['', [Validators.required, personNameValidator(1, 40)]],
    dob: ['', [Validators.required, adultDobValidator(18, 120)]],
    gender: ['M', [Validators.required]],
    phoneNumber: ['', [Validators.required, Validators.pattern(PHONE_PATTERN)]],
    email: ['', [Validators.required, Validators.email]],
    city: ['', [optionalPlaceValidator(2, 50)]],
    state: ['', [optionalPlaceValidator(2, 50)]],
  });

  readonly masterForm = this.fb.nonNullable.group({
    passengerName: ['', [Validators.required, personNameValidator(2, 50)]],
    age: [28, [Validators.required, Validators.min(1), Validators.max(120)]],
    gender: ['M', [Validators.required]],
    berthPreference: ['LOWER'],
    idType: ['AADHAAR'],
    idLast4: ['', [optionalIdLast4Validator()]],
  });

  readonly fullName = computed(() => {
    const p = this.profile();
    const full = [p?.firstName, p?.lastName].filter(Boolean).join(' ').trim();
    return full || p?.userName || this.auth.username();
  });

  readonly initials = computed(() => {
    const p = this.profile();
    if (p?.firstName && p?.lastName) {
      return `${p.firstName[0]}${p.lastName[0]}`.toUpperCase();
    }
    const name = p?.userName || this.auth.username() || 'U';
    return name.slice(0, 2).toUpperCase();
  });

  ngOnInit(): void {
    this.loadProfile();
    this.loadMasterList();
  }

  loadProfile(): void {
    this.loading.set(true);
    this.errorMessage.set('');

    this.userApi.getProfile().subscribe({
      next: (user) => {
        this.profile.set(user);
        this.patchProfileForm(user);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }

  toggleEditProfile(): void {
    const next = !this.editingProfile();
    this.editingProfile.set(next);
    if (next && this.profile()) {
      this.patchProfileForm(this.profile()!);
    }
  }

  saveProfile(): void {
    if (this.profileForm.invalid || this.savingProfile()) {
      this.profileForm.markAllAsTouched();
      return;
    }

    const v = this.profileForm.getRawValue();
    this.savingProfile.set(true);

    this.userApi
      .updateProfile({
        firstName: v.firstName.trim().replace(/\s+/g, ' '),
        lastName: v.lastName.trim().replace(/\s+/g, ' '),
        dob: v.dob,
        gender: v.gender,
        phoneNumber: v.phoneNumber.trim(),
        email: v.email.trim(),
        city: v.city.trim().replace(/\s+/g, ' ') || undefined,
        state: v.state.trim().replace(/\s+/g, ' ') || undefined,
      })
      .subscribe({
        next: (updated) => {
          this.savingProfile.set(false);
          this.profile.set(updated);
          this.editingProfile.set(false);
          this.toast.success('Profile Updated', 'Your personal details have been saved.');
        },
        error: (err) => {
          this.savingProfile.set(false);
          this.toast.error('Update Failed', extractApiError(err).message);
        },
      });
  }

  loadMasterList(): void {
    this.userApi
      .getSavedPassengers()
      .pipe(catchError(() => of([] as SavedPassenger[])))
      .subscribe((list) => this.savedPassengers.set(list));
  }

  addMasterPassenger(): void {
    if (this.masterForm.invalid || this.savingPassenger()) {
      this.masterForm.markAllAsTouched();
      return;
    }

    const v = this.masterForm.getRawValue();
    this.savingPassenger.set(true);
    this.userApi
      .addSavedPassenger({
        passengerName: v.passengerName.trim().replace(/\s+/g, ' '),
        age: Number(v.age),
        gender: v.gender,
        berthPreference: v.berthPreference,
        idType: v.idType,
        idLast4: v.idLast4.trim(),
      })
      .subscribe({
        next: (saved) => {
          this.savingPassenger.set(false);
          this.savedPassengers.update((list) => [...list, saved]);
          this.masterForm.reset({
            passengerName: '',
            age: 28,
            gender: 'M',
            berthPreference: 'LOWER',
            idType: 'AADHAAR',
            idLast4: '',
          });
          this.toast.success('Passenger Saved', `${saved.passengerName} added to saved travelers.`);
        },
        error: (err) => {
          this.savingPassenger.set(false);
          this.toast.error('Could Not Save', extractApiError(err).message);
        },
      });
  }

  deleteMasterPassenger(sp: SavedPassenger): void {
    if (!sp.id) return;
    this.userApi.deleteSavedPassenger(sp.id).subscribe({
      next: () => {
        this.savedPassengers.update((list) => list.filter((p) => p.id !== sp.id));
        this.toast.info('Removed', `${sp.passengerName} removed.`);
      },
      error: (err) => this.toast.error('Delete Failed', extractApiError(err).message),
    });
  }

  genderLabel(g?: string): string {
    switch ((g || '').toUpperCase()) {
      case 'M':
        return 'Male';
      case 'F':
        return 'Female';
      case 'O':
        return 'Other';
      default:
        return '—';
    }
  }

  signOut(): void {
    this.auth.logout(true);
  }

  private patchProfileForm(u: User): void {
    this.profileForm.patchValue({
      firstName: u.firstName || '',
      lastName: u.lastName || '',
      dob: u.dob || '',
      gender: u.gender || 'M',
      phoneNumber: u.phoneNumber || '',
      email: u.email || '',
      city: u.city || '',
      state: u.state || '',
    });
  }

  private computeOffsetDate(yearsDelta: number): string {
    const d = new Date();
    d.setFullYear(d.getFullYear() + yearsDelta);
    return formatLocalDate(d);
  }
}
