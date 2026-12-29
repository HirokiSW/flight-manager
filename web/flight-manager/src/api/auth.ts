import { request } from './client';
import type {
  LoginRequest,
  LoginResponse,
  MeResponse,
  RegisterRequest,
  RegisterResponse,
} from './types';

export function registerAccount(body: RegisterRequest): Promise<RegisterResponse> {
  return request<RegisterResponse>('/api/auth/register', {
    method: 'POST',
    body,
    auth: false,
  });
}

export function loginRequest(body: LoginRequest): Promise<LoginResponse> {
  return request<LoginResponse>('/api/auth/login', {
    method: 'POST',
    body,
    auth: false,
  });
}

export function getMe(): Promise<MeResponse> {
  return request<MeResponse>('/api/auth/me');
}
