import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

export const PERSON_NAME_PATTERN = /^[A-Za-z][A-Za-z .'-]*$/;
export const USERNAME_PATTERN = /^[A-Za-z0-9._-]{3,30}$/;
export const PHONE_PATTERN = /^[6-9]\d{9}$/;
export const TIME_24H_PATTERN = /^([01]\d|2[0-3]):[0-5]\d$/;
export const ID_LAST4_PATTERN = /^[A-Za-z0-9]{4}$/;

export function personNameValidator(minLength = 2, maxLength = 50): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '').trim().replace(/\s+/g, ' ');
    if (!raw) {
      return null;
    }
    if (raw.length < minLength) {
      return { minlength: { requiredLength: minLength, actualLength: raw.length } };
    }
    if (raw.length > maxLength) {
      return { maxlength: { requiredLength: maxLength, actualLength: raw.length } };
    }
    if (!PERSON_NAME_PATTERN.test(raw)) {
      return { invalidPersonName: true };
    }
    return null;
  };
}

export function adultDobValidator(minAge = 18, maxAge = 120): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const val = String(control.value ?? '').trim();
    if (!val) {
      return null;
    }
    const parsed = new Date(`${val}T00:00:00`);
    if (Number.isNaN(parsed.getTime())) {
      return { invalidDob: true };
    }
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    if (parsed >= today) {
      return { futureDob: true };
    }

    let age = today.getFullYear() - parsed.getFullYear();
    const monthDiff = today.getMonth() - parsed.getMonth();
    if (monthDiff < 0 || (monthDiff === 0 && today.getDate() < parsed.getDate())) {
      age--;
    }

    if (age < minAge) {
      return { underage: { minAge, actualAge: age } };
    }
    if (age > maxAge) {
      return { invalidDob: true };
    }
    return null;
  };
}

export function optionalPlaceValidator(minLength = 2, maxLength = 50): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '').trim().replace(/\s+/g, ' ');
    if (!raw) {
      return null;
    }
    if (raw.length < minLength || raw.length > maxLength || !PERSON_NAME_PATTERN.test(raw)) {
      return { invalidPlace: true };
    }
    return null;
  };
}

export function optionalIdLast4Validator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const raw = String(control.value ?? '').trim();
    if (!raw) {
      return null;
    }
    return ID_LAST4_PATTERN.test(raw) ? null : { invalidIdLast4: true };
  };
}

export function passwordsMatchValidator(passwordKey: string, confirmKey: string): ValidatorFn {
  return (group: AbstractControl): ValidationErrors | null => {
    const pw = String(group.get(passwordKey)?.value ?? '');
    const confirm = String(group.get(confirmKey)?.value ?? '');
    if (pw && confirm && pw !== confirm) {
      return { passwordMismatch: true };
    }
    return null;
  };
}

export function differentStationsValidator(sourceKey: string, destKey: string): ValidatorFn {
  return (group: AbstractControl): ValidationErrors | null => {
    const src = String(group.get(sourceKey)?.value ?? '').trim().toLowerCase();
    const dst = String(group.get(destKey)?.value ?? '').trim().toLowerCase();
    if (src && dst && src === dst) {
      return { sameStation: true };
    }
    return null;
  };
}

export function formatLocalDate(date: Date): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function offsetLocalDate(daysDelta: number): string {
  const d = new Date();
  d.setDate(d.getDate() + daysDelta);
  return formatLocalDate(d);
}
