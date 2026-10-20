import { request } from '../api/axiosInstance';
export const getTickets = () => request('/tickets');
