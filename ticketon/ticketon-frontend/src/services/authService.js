import { request } from '../api/axiosInstance';
export const login = (payload) => request('/auth/login', { method: 'POST', body: JSON.stringify(payload) });
