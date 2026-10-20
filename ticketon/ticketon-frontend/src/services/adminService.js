import { request } from '../api/axiosInstance';
export const getAdminSummary = () => request('/admin/summary');
