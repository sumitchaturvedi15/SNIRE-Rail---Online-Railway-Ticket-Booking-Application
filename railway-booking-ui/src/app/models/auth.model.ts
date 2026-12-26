export interface LoginRequest {
  userNameEmail: string;
  password: string;
}

export type UserRole = 'USER' | 'ADMIN';

export interface AuthSession {
  token: string;
  username: string;
  role: UserRole;
  expiresAt: number | null;
}
