import { request } from '../api/axiosInstance';
export const createPayment = (payload) => request('/payments', { method: 'POST', body: JSON.stringify(payload) });
