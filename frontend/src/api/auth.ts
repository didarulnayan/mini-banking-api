import { request } from './client';
import type { AuthResponse, LoginRequest, RegisterRequest, User } from './types';

export const authApi = {
  login: (body: LoginRequest) => request<AuthResponse>('/auth/login', { method: 'POST', body }),
  register: (body: RegisterRequest) => request<User>('/auth/register', { method: 'POST', body }),
  me: () => request<User>('/users/me'),
};
