import { request } from '../api/axiosInstance';
export const getPerformances = () => request('/performances');
