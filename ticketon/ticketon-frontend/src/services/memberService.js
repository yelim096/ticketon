import { request } from '../api/axiosInstance';
export const getMember = () => request('/members/me');
