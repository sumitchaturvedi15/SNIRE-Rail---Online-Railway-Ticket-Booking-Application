export interface User {
  id?: number;
  userName: string;
  email: string;
  role: string;
  firstName?: string;
  lastName?: string;
  dob?: string;
  gender?: 'M' | 'F' | 'O' | string;
  phoneNumber?: string;
  city?: string;
  state?: string;
  createdAt?: string;
  password?: string;
}

export interface RegisterUserRequest {
  userName: string;
  email: string;
  password: string;
  firstName: string;
  lastName: string;
  dob: string;
  gender: 'M' | 'F' | 'O' | string;
  phoneNumber: string;
  city?: string;
  state?: string;
  role?: string;
}

export interface ProfileUpdateRequest {
  firstName: string;
  lastName: string;
  dob: string;
  gender: 'M' | 'F' | 'O' | string;
  phoneNumber: string;
  city?: string;
  state?: string;
  email?: string;
}

export interface SavedPassenger {
  id?: number;
  ownerUsername?: string;
  passengerName: string;
  age: number;
  gender: 'M' | 'F' | 'O' | string;
  berthPreference?: string;
  idType?: string;
  idLast4?: string;
}
